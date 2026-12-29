package app.airtime.network

import app.airtime.model.Account
import app.airtime.model.Category
import app.airtime.model.Details
import app.airtime.model.Item
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.Problem
import app.airtime.model.Programme
import app.airtime.model.Series
import app.airtime.model.SourceException
import app.airtime.model.playerApi
import app.airtime.model.readAccount
import app.airtime.model.readCategory
import app.airtime.model.readDetails
import app.airtime.model.readEpisodes
import app.airtime.model.readLive
import app.airtime.model.readMovie
import app.airtime.model.readProgrammes
import app.airtime.model.readRecords
import app.airtime.model.readSeries
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.InputStream

private const val MAX_ANSWER = 8 * 1024 * 1024

class XtreamClient(private val http: Http, private val server: String, private val login: Login) {
    /** Signs in. An expired, banned or disabled account is returned, so the app can say which. */
    suspend fun account(now: Long = System.currentTimeMillis() / 1000): Account = readAccount(one(null), now)

    suspend fun categories(type: ItemType): List<Category> {
        val action = when (type) { ItemType.Live -> "get_live_categories"; ItemType.Movie -> "get_vod_categories"; ItemType.Series -> "get_series_categories" }
        return http.get(url(action)) { input ->
            buildList { readRecords(input.reader()) { o -> readCategory(o)?.let(::add) } }.distinctBy { it.id }
        }
    }

    /** Calls [onItem] while the list downloads. Returns how many records could not be read. */
    suspend fun items(type: ItemType, categoryId: String? = null, onItem: (Item) -> Unit): Int {
        val (action, read) = when (type) {
            ItemType.Live -> "get_live_streams" to ::readLive
            ItemType.Movie -> "get_vod_streams" to ::readMovie
            ItemType.Series -> "get_series" to ::readSeries
        }
        val address = if (categoryId == null) url(action) else url(action, "category_id" to categoryId)
        return http.get(address) { input ->
            var unusable = 0
            val broken = readRecords(input.reader()) { o -> val item = read(o); if (item == null) unusable++ else onItem(item) }
            broken + unusable
        }
    }

    suspend fun series(id: String): Series = one("get_series_info", "series_id" to id).let { Series(readDetails(it), readEpisodes(id, it)) }
    suspend fun movie(id: String): Details = readDetails(one("get_vod_info", "vod_id" to id))
    suspend fun nowAndNext(channelId: String, limit: Int = 4): List<Programme> = readProgrammes(one("get_short_epg", "stream_id" to channelId, "limit" to limit.toString()))

    private fun url(action: String?, vararg extra: Pair<String, String>) = playerApi(server, login, action, *extra)

    private suspend fun one(action: String?, vararg extra: Pair<String, String>): JsonObject = http.get(url(action, *extra)) { input ->
        try {
            Json.parseToJsonElement(input.limitedText()) as? JsonObject
        } catch (_: kotlinx.serialization.SerializationException) {
            null
        } ?: throw SourceException(Problem.NotThisKind)
    }

    private fun InputStream.limitedText(): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toString("UTF-8")
            out.write(buffer, 0, n)
            if (out.size() > MAX_ANSWER) throw SourceException(Problem.TooLarge)
        }
    }
}
