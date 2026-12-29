package app.airtime.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Reads the login answer. Throws [SourceException] when the account cannot be used. */
fun readAccount(root: JsonObject, now: Long): Account {
    val user = root.obj("user_info") ?: throw SourceException(Problem.NotThisKind)
    if (user.text("auth") == "0" || user.text("auth") == "false") throw SourceException(Problem.WrongLogin)
    val server = root.obj("server_info")
    val expires = user.long("exp_date")?.takeIf { it > 0 }
    val status = when (user.text("status")?.lowercase()) {
        "banned" -> AccountStatus.Banned
        "disabled" -> AccountStatus.Disabled
        "expired" -> AccountStatus.Expired
        else -> if (expires != null && expires < now) AccountStatus.Expired else AccountStatus.Active
    }
    return Account(
        status, expires, user.int("active_cons"), user.int("max_connections"),
        (user["allowed_output_formats"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() },
        server?.int("https_port"), server?.text("timezone"),
    )
}

fun readCategory(o: JsonObject): Category? {
    val id = o.id("category_id") ?: return null
    return Category(id, o.text("category_name") ?: "Other")
}

/** Items without a category, or in one that is not listed, go here. */
const val NO_CATEGORY = ""

fun readLive(o: JsonObject): Item? {
    val id = o.id("stream_id") ?: return null
    return Item(
        ItemType.Live, id, o.name() ?: return null, o.id("category_id") ?: NO_CATEGORY, o.int("num"), webLink(o.text("stream_icon")), o.text("epg_channel_id"),
        added = o.long("added"), adult = o.text("is_adult") == "1",
    )
}

fun readMovie(o: JsonObject): Item? {
    val id = o.id("stream_id") ?: return null
    return Item(
        ItemType.Movie, id, o.name() ?: return null, o.id("category_id") ?: NO_CATEGORY, o.int("num"), webLink(o.text("stream_icon")),
        ext = o.text("container_extension") ?: "mp4", added = o.long("added"), rating = o.decimal("rating"), adult = o.text("is_adult") == "1",
    )
}

fun readSeries(o: JsonObject): Item? {
    val id = o.id("series_id") ?: return null
    return Item(
        ItemType.Series, id, o.name() ?: return null, o.id("category_id") ?: NO_CATEGORY, o.int("num"), webLink(o.text("cover")),
        added = o.long("last_modified"), rating = o.decimal("rating"),
    )
}

/** Seasons arrive as an object keyed by number, or as a list of lists. */
fun readEpisodes(seriesId: String, root: JsonObject): List<Episode> {
    val seasons = when (val e = root["episodes"]) {
        is JsonObject -> e.values.toList()
        is JsonArray -> if (e.firstOrNull() is JsonObject) listOf(e) else e.toList()
        else -> emptyList()
    }
    return seasons.flatMapIndexed { index, list ->
        list.records().mapIndexedNotNull { i, o ->
            val info = o.obj("info")
            val number = o.int("episode_num") ?: (i + 1)
            Episode(
                seriesId, o.id("id") ?: return@mapIndexedNotNull null, o.int("season") ?: (index + 1), number, o.text("title") ?: "Episode $number",
                o.text("container_extension") ?: "mp4", plot = info?.text("plot"), seconds = info?.int("duration_secs"),
            )
        }
    }.sortedWith(compareBy({ it.season }, { it.number }))
}

fun readDetails(root: JsonObject): Details {
    val i = root.obj("info")
    // A list, a list of one, or a plain link, depending on the panel.
    val backdrop = when (val b = i?.get("backdrop_path")) { is JsonArray -> (b.firstOrNull() as? JsonPrimitive)?.contentOrNull; is JsonPrimitive -> b.contentOrNull; else -> null }
    return Details(
        i?.text("plot", "description"), i?.text("genre"), i?.text("releasedate", "releaseDate", "release_date"), i?.int("duration_secs"), i?.decimal("rating"), i?.text("cast", "actors"),
        webLink(backdrop),
    )
}

fun readProgrammes(root: JsonObject): List<Programme> = root["epg_listings"].records().mapNotNull { o ->
    val start = o.long("start_timestamp") ?: return@mapNotNull null
    val end = o.long("stop_timestamp", "end_timestamp") ?: return@mapNotNull null
    Programme(decodeTitle(o.text("title") ?: ""), decodeTitle(o.text("description") ?: ""), start, end).takeIf { it.title.isNotBlank() && end > start }
}.sortedBy { it.start }

private const val MAX_NAME = 300
private val SPACES = Regex("""[\s\p{Cntrl}]+""")

internal fun tidy(name: String) = name.replace(SPACES, " ").trim().take(MAX_NAME)
private fun JsonObject.name() = text("name", "title")?.let(::tidy)?.ifEmpty { null }

/** Artwork may only come from the web. */
internal fun webLink(url: String?) = url?.takeIf { it.length < 2048 && (it.startsWith("http://", true) || it.startsWith("https://", true)) }
