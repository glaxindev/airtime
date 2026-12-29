package app.airtime.model

import java.net.URLDecoder

data class Address(val server: String, val login: Login? = null)

private val SCHEME = Regex("^([a-z][a-z0-9+.-]*):/*", RegexOption.IGNORE_CASE)
private val HOST = Regex("""^(\[[0-9a-f:.]+]|[^/?#:@\s]+)(?::(\d{1,5}))?$""", RegexOption.IGNORE_CASE)

/** Turns whatever was pasted into a server address, and finds a login inside a playlist link. Null if it is not one. */
fun parseAddress(input: String): Address? {
    var text = input.filterNot { it.isWhitespace() }.replace(Regex("^(https?)//", RegexOption.IGNORE_CASE), "$1://")
    var scheme = "http"
    while (true) {
        val match = SCHEME.find(text) ?: break
        // "example.com:8080" looks like a scheme too.
        val name = match.groupValues[1].lowercase()
        if (name != "http" && name != "https") {
            if (text.drop(name.length + 1).firstOrNull()?.isDigit() == true) break
            return null
        }
        scheme = name
        text = text.drop(match.value.length)
    }
    val authority = text.takeWhile { it !in "/?#" }.substringAfterLast('@')
    val (host, port) = HOST.find(authority)?.destructured ?: return null
    if (port.isNotEmpty() && port.toInt() !in 1..65535) return null
    val default = if (scheme == "https") "443" else "80"
    val server = "$scheme://${host.lowercase()}" + if (port.isEmpty() || port == default) "" else ":$port"
    val query = queryOf(text)
    val user = query["username"]
    val pass = query["password"]
    return Address(server, if (user.isNullOrEmpty() || pass.isNullOrEmpty()) null else Login(user, pass))
}

private fun queryOf(url: String): Map<String, String> =
    url.substringAfter('?', "").substringBefore('#').split('&').filter { '=' in it }
        .associate { it.substringBefore('=').lowercase() to decode(it.substringAfter('=')) }

internal fun decode(text: String): String = try { URLDecoder.decode(text, "UTF-8") } catch (_: IllegalArgumentException) { text }

/** Escapes everything except letters, digits and - . _ ~ so it is safe inside a path or a query. */
fun escape(text: String): String = buildString {
    for (b in text.toByteArray()) {
        val c = (b.toInt() and 0xFF).toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") append(c) else append('%').append("%02X".format(b.toInt() and 0xFF))
    }
}

fun playerApi(server: String, login: Login, action: String? = null, vararg extra: Pair<String, String>): String = buildString {
    append(server).append("/player_api.php?username=").append(escape(login.username)).append("&password=").append(escape(login.password))
    if (action != null) append("&action=").append(action)
    for ((key, value) in extra) append('&').append(key).append('=').append(escape(value))
}

/** [ext] is "ts" or "m3u8" for live, and the container for movies and episodes. */
fun xtreamLink(server: String, login: Login, type: ItemType, id: String, ext: String): String {
    val kind = when (type) { ItemType.Live -> "live"; ItemType.Movie -> "movie"; ItemType.Series -> "series" }
    return "$server/$kind/${escape(login.username)}/${escape(login.password)}/${escape(id)}.${escape(ext)}"
}

private val QUERY_SECRET = Regex("""([?&](?:username|password|user|pass|token|key|auth|sig|signature)=)[^&\s"']*""", RegexOption.IGNORE_CASE)
private val PATH_LOGIN = Regex("""(://[^/\s]+/(?:live/|movie/|series/|timeshift/)?)[^/\s?]+/[^/\s?]+(/\d+(?:\.\w+)?)""")
private val USER_INFO = Regex("""://[^/@\s]+@""")

/** Removes logins from text that may be logged, shown or shared. */
fun redact(text: String): String = text.replace(USER_INFO, "://***@").replace(QUERY_SECRET, "$1***").replace(PATH_LOGIN, "$1***/***$2")

/** Playlist links repeat the login in every line. Only the source keeps it, encrypted; the list stores markers. */
fun hideLogin(url: String, login: Login?): String =
    if (login == null) url else url.replace("/${escape(login.username)}/${escape(login.password)}/", "/{user}/{pass}/").replace("/${login.username}/${login.password}/", "/{user}/{pass}/")

fun fillLogin(url: String, login: Login?): String =
    if (login == null) url else url.replace("/{user}/{pass}/", "/${escape(login.username)}/${escape(login.password)}/")
