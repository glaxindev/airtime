package app.airtime.model

import java.io.Reader
import java.security.MessageDigest

/** One playlist entry. [season] and [episode] are set for episodes, whose [name] is then the name of the series. */
data class M3uEntry(
    val type: ItemType, val id: String, val name: String, val group: String?, val url: String, val number: Int?, val logo: String?, val epgId: String?,
    val userAgent: String?, val referrer: String?, val season: Int?, val episode: Int?,
)

data class M3uResult(val entries: Int, val skipped: Int)

private const val MAX_LINE = 64 * 1024
private val ATTRIBUTE = Regex("""([\w-]+)=(?:"([^"]*)"|'([^']*)'|([^\s,"']+))""")
private val EPISODE = Regex("""^(.*?)[\s._-]*\bS(\d{1,3})[\s._-]*E(\d{1,4})\b""", RegexOption.IGNORE_CASE)
private val PROVIDER_ID = Regex("""^[^/]+/(?:(?:live|movie|series)/[^/]+/[^/]+/(\d+)(?:\.\w+)?|[^/]+/[^/]+/(\d+)(?:\.ts)?)(?:\?.*)?$""")
private val PLAYABLE = setOf("http", "https", "rtsp")
private val FILM_TYPES = setOf("mp4", "mkv", "avi", "mov", "m4v", "webm", "wmv", "flv")

/** Reads a playlist line by line. The text is not trusted: sizes are limited and only known kinds of link are kept. */
fun readM3u(input: Reader, maxEntries: Int = 500_000, onEntry: (M3uEntry) -> Unit): M3uResult {
    var entries = 0
    var skipped = 0
    var info: String? = null
    var group: String? = null
    var agent: String? = null
    var referrer: String? = null

    fun reset() { info = null; group = null; agent = null; referrer = null }

    lines(input) { raw ->
        val line = raw.trim().trimStart('\uFEFF')
        when {
            line.isEmpty() -> Unit
            line.startsWith("#EXT-X-", true) -> if (line.startsWith("#EXT-X-TARGETDURATION", true) || line.startsWith("#EXT-X-STREAM-INF", true)) throw SourceException(Problem.NotThisKind)
            line.startsWith("#EXTINF:", true) -> { reset(); info = line.substring(8) }
            line.startsWith("#EXTGRP:", true) -> group = line.substring(8).trim()
            line.startsWith("#EXTVLCOPT:", true) -> {
                val value = line.substringAfter('=', "").trim()
                when (line.substring(11).substringBefore('=').trim().lowercase()) { "http-user-agent" -> agent = value; "http-referrer", "http-referer" -> referrer = value }
            }
            line.startsWith("#") -> Unit
            else -> {
                val entry = entry(info, line, group, agent, referrer)
                reset()
                if (entry == null) skipped++ else {
                    if (++entries > maxEntries) throw SourceException(Problem.TooLarge)
                    onEntry(entry)
                }
            }
        }
    }
    return M3uResult(entries, skipped)
}

private fun entry(info: String?, line: String, extGroup: String?, extAgent: String?, extReferrer: String?): M3uEntry? {
    val url = line.substringBefore('|')
    val options = line.substringAfter('|', "").split('&').filter { '=' in it }.associate { it.substringBefore('=').lowercase() to decode(it.substringAfter('=')) }
    val scheme = url.substringBefore("://", "").lowercase()
    if (scheme !in PLAYABLE || url.any { it.isWhitespace() || it.isISOControl() }) return null
    val host = url.substringAfter("://").takeWhile { it !in "/?#:" }.lowercase()
    if (host.isEmpty() || host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com")) return null

    val attributes = HashMap<String, String>()
    var label = ""
    if (info != null) {
        val comma = nameStart(info)
        label = if (comma < 0) "" else info.substring(comma + 1)
        for (m in ATTRIBUTE.findAll(if (comma < 0) info else info.substring(0, comma))) attributes[m.groupValues[1].lowercase()] = (m.groupValues[2] + m.groupValues[3] + m.groupValues[4]).trim()
    }
    fun attribute(vararg names: String) = names.firstNotNullOfOrNull { attributes[it]?.ifEmpty { null } }

    val path = url.substringAfter("://").substringBefore('?').substringBefore('#')
    val file = if ('/' in path) path.substringAfterLast('/') else ""
    val ext = file.substringAfterLast('.', "").lowercase()
    val name = tidy(label).ifEmpty { tidy(attribute("tvg-name").orEmpty()) }.ifEmpty { tidy(decode(file).substringBeforeLast('.')) }.ifEmpty { host }
    val provider = PROVIDER_ID.find(url.substringAfter("://"))?.let { it.groupValues[1] + it.groupValues[2] }
    val episode = if (ext in FILM_TYPES || "/series/" in url) EPISODE.find(name) else null
    val type = when {
        episode != null -> ItemType.Series
        ext in FILM_TYPES || "/movie/" in url -> ItemType.Movie
        else -> ItemType.Live
    }
    return M3uEntry(
        type, provider ?: hash(url), episode?.groupValues?.get(1)?.trim()?.ifEmpty { null } ?: name, attribute("group-title")?.let(::tidy) ?: extGroup?.let(::tidy)?.ifEmpty { null }, url,
        attribute("tvg-chno", "channel-number")?.toIntOrNull(), webLink(attribute("tvg-logo", "logo")), attribute("tvg-id"),
        options["user-agent"] ?: extAgent?.ifEmpty { null } ?: attribute("user-agent", "http-user-agent"),
        options["referer"] ?: options["referrer"] ?: extReferrer?.ifEmpty { null } ?: attribute("referrer", "http-referrer", "http-referer"),
        episode?.groupValues?.get(2)?.toInt(), episode?.groupValues?.get(3)?.toInt(),
    )
}

/** The name starts at the first comma that is not inside a quoted attribute value. */
private fun nameStart(info: String): Int {
    var quote = '\u0000'
    for (i in info.indices) {
        val c = info[i]
        if (quote != '\u0000') { if (c == quote) quote = '\u0000' } else if ((c == '"' || c == '\'') && i > 0 && info[i - 1] == '=') quote = c else if (c == ',') return i
    }
    return if (quote != '\u0000') info.lastIndexOf(',') else -1
}

/** A stable id for a link that has none. */
fun hash(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

/** Accepts every kind of line ending. Lines that are far too long are cut, so one bad line cannot fill the memory. */
private inline fun lines(input: Reader, onLine: (String) -> Unit) {
    val buffer = CharArray(32 * 1024)
    val line = StringBuilder()
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        for (i in 0 until count) {
            val c = buffer[i]
            if (c == '\n' || c == '\r') { if (line.isNotEmpty()) { onLine(line.toString()); line.clear() } } else if (line.length < MAX_LINE) line.append(c)
        }
    }
    if (line.isNotEmpty()) onLine(line.toString())
}
