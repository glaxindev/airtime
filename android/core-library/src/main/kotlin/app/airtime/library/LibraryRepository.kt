package app.airtime.library

import androidx.room.withTransaction
import app.airtime.database.AirtimeDatabase
import app.airtime.database.ItemRow
import app.airtime.database.SourceRow
import app.airtime.model.Account
import app.airtime.model.AccountStatus
import app.airtime.model.Episode
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.Problem
import app.airtime.model.Programme
import app.airtime.model.SavedKey
import app.airtime.model.SourceException
import app.airtime.model.SourceKind
import app.airtime.model.cleanName
import app.airtime.model.fillLogin
import app.airtime.model.findSaved
import app.airtime.model.liveFormats
import app.airtime.model.parseAddress
import app.airtime.model.xtreamLink
import app.airtime.network.Http
import app.airtime.network.XtreamClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import app.airtime.model.text

const val FREE_CHANNELS = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"

internal suspend fun <T> AirtimeDatabase.write(block: suspend () -> T): T = withTransaction { block() }

/** Links to try in order, with the headers some playlists need. */
data class Playable(val urls: List<String>, val userAgent: String?, val referrer: String?)

class LibraryRepository(val db: AirtimeDatabase, private val http: Http = Http(), private val secrets: SecretBox = SecretBox()) {
    val importer = Importer(db)

    /** Checks the login before saving anything. Expired and blocked accounts are refused with the reason. */
    suspend fun addXtream(name: String, server: String, login: Login): Long {
        val account = XtreamClient(http, server, login).account()
        when (account.status) {
            AccountStatus.Expired -> throw SourceException(Problem.Expired)
            AccountStatus.Banned -> throw SourceException(Problem.Banned)
            AccountStatus.Disabled -> throw SourceException(Problem.Disabled)
            AccountStatus.Active -> Unit
        }
        val secret = buildJsonObject { put("username", login.username); put("password", login.password) }
        return db.sources().add(SourceRow(kind = SourceKind.Xtream, name = name, address = server, secret = secrets.seal(secret.toString())).with(account))
    }

    suspend fun addPlaylist(name: String, link: String, kind: SourceKind = SourceKind.M3u): Long {
        val address = parseAddress(link) ?: throw SourceException(Problem.Unreachable)
        return db.sources().add(SourceRow(kind = kind, name = name, address = address.server, secret = secrets.seal(buildJsonObject { put("link", link.trim()) }.toString())))
    }

    suspend fun refresh(sourceId: Long, type: ItemType, onProgress: (Int) -> Unit = {}): ImportCount {
        val source = db.sources().get(sourceId) ?: throw SourceException(Problem.NotFound)
        try {
            val count = if (source.kind == SourceKind.Xtream) {
                importer.xtream(sourceId, type, client(source), onProgress)
            } else {
                val link = open(source).text("link")!!
                importer.m3u(sourceId, parseAddress(link)?.login, onProgress) { read -> http.get(link, read) }.getValue(type)
            }
            db.sources().refreshed(sourceId, System.currentTimeMillis())
            return count
        } catch (e: SourceException) {
            db.sources().setProblem(sourceId, e.problem.name)
            throw e
        }
    }

    suspend fun search(sourceId: Long, query: String, limit: Int = 60): List<ItemRow> {
        val words = cleanName(query).split(' ').filter { w -> w.isNotEmpty() && w.all { it.isLetterOrDigit() } }
        if (words.isEmpty()) return emptyList()
        // Names that start with the query come first, then shorter ones.
        val clean = words.joinToString(" ")
        val first = db.library().startingWith(sourceId, clean, clean + '\uFFFF', limit)
        if (first.size >= limit) return first
        val others = db.library().search(sourceId, words.joinToString(" ") { "$it*" }, limit * 3).sortedBy { it.cleanName.length }
        return (first + others).distinctBy { it.rowId }.take(limit)
    }

    suspend fun find(sourceId: Long, type: ItemType, saved: SavedKey): ItemRow? {
        var found: ItemRow? = null
        fun key(row: ItemRow?) = row?.let { found = it; SavedKey(it.providerId, it.cleanName) }
        val byId = db.library().byId(sourceId, type, saved.id)
        val byName = db.library().byName(sourceId, type, saved.cleanName)
        findSaved(saved, { key(byId) }, { key(byName) ?: null.also { found = byId } }) ?: return null
        return found
    }

    /** Built only when something plays, so links with logins are never stored. */
    suspend fun playable(sourceId: Long, item: ItemRow, lastFormat: String? = null): Playable {
        val source = db.sources().get(sourceId) ?: throw SourceException(Problem.NotFound)
        val secret = open(source)
        item.url?.let { return Playable(listOf(fillLogin(it, secret.text("link")?.let { l -> parseAddress(l)?.login })), item.userAgent, item.referrer) }
        val login = secret.login()!!
        val formats = if (item.type == ItemType.Live) liveFormats(source.formats.split(',').filter { it.isNotEmpty() }, lastFormat) else listOf(item.ext ?: "mp4")
        return Playable(formats.map { xtreamLink(source.address, login, item.type, item.providerId, it) }, null, null)
    }

    /** Asked for when a series opens. A playlist already has them. */
    suspend fun episodes(sourceId: Long, series: ItemRow): List<Episode> {
        val source = db.sources().get(sourceId) ?: throw SourceException(Problem.NotFound)
        if (source.kind == SourceKind.Xtream) return client(source).episodes(series.providerId)
        return db.library().episodes(sourceId, ItemType.Series, series.providerId).map {
            Episode(it.seriesId, it.providerId, it.season, it.number, it.name, it.ext, it.url, it.plot, it.seconds)
        }
    }

    suspend fun playable(sourceId: Long, episode: Episode): Playable {
        val source = db.sources().get(sourceId) ?: throw SourceException(Problem.NotFound)
        val secret = open(source)
        val link = episode.url?.let { fillLogin(it, secret.text("link")?.let { l -> parseAddress(l)?.login }) }
            ?: xtreamLink(source.address, secret.login()!!, ItemType.Series, episode.id, episode.ext ?: "mp4")
        return Playable(listOf(link), null, null)
    }

    private val guide = HashMap<Pair<Long, String>, Pair<Long, List<Programme>>>()

    /** What is on now and next. Kept until the current programme ends, or five minutes when there is no guide. */
    suspend fun nowAndNext(sourceId: Long, channelId: String): List<Programme> {
        val now = System.currentTimeMillis() / 1000
        synchronized(guide) { guide[sourceId to channelId]?.takeIf { it.first > now }?.let { return it.second } }
        val source = db.sources().get(sourceId)?.takeIf { it.kind == SourceKind.Xtream } ?: return emptyList()
        val list = try { client(source).nowAndNext(channelId).filter { it.end > now } } catch (_: SourceException) { emptyList() }
        synchronized(guide) { guide[sourceId to channelId] = (list.firstOrNull()?.end ?: (now + 300)) to list }
        return list
    }

    private fun client(source: SourceRow) = XtreamClient(http, source.address, open(source).login() ?: throw SourceException(Problem.WrongLogin))

    suspend fun remove(sourceId: Long) {
        val old = db.imports().ofSource(sourceId)
        db.write { db.sources().delete(sourceId); db.user().deleteAll(sourceId) }
        old.forEach { db.imports().clean(it) }
    }

    private fun open(source: SourceRow): JsonObject =
        source.secret?.let(secrets::open)?.let { Json.parseToJsonElement(it) as JsonObject } ?: throw SourceException(Problem.WrongLogin)

    private fun JsonObject.login(): Login? = Login((this["username"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return null, (this["password"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return null)

    private fun SourceRow.with(a: Account) = SourceRow(
        id, kind, name, address, secret, position, lastRefresh, problem, a.status, a.expires, a.max, a.active, a.formats.joinToString(","), lastCategory, lastChannel,
    )
}
