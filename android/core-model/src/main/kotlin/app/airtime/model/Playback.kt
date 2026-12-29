package app.airtime.model

/** One try at opening a stream. [waitMs] comes first. */
data class Attempt(val format: Int, val waitMs: Long)

val RETRY_WAITS_MS = longArrayOf(1_000, 2_500)

/**
 * What to do after a failure: try the same format twice more with short waits, then the next format once, then give up.
 * [retryable] is false when trying the same thing again cannot help, such as a refusal or an unknown format.
 */
fun nextAttempt(format: Int, triesSoFar: Int, formats: Int, retryable: Boolean): Attempt? = when {
    format == 0 && retryable && triesSoFar <= RETRY_WAITS_MS.size -> Attempt(0, RETRY_WAITS_MS[triesSoFar - 1])
    format + 1 < formats -> Attempt(format + 1, 0)
    else -> null
}

/** The formats to try for a live channel: the last one that worked, then the others the account allows. */
fun liveFormats(allowed: List<String>, lastWorking: String?): List<String> {
    val usable = listOf("ts", "m3u8").filter { allowed.isEmpty() || it in allowed }.ifEmpty { listOf("ts", "m3u8") }
    return usable.sortedByDescending { it == lastWorking }
}

enum class Cause { AccountExpired, ConnectionLimit, ChannelOffline, Region, NoInternet, FormatNotSupported, BrowserBlocked }

/** [certain] decides whether the help says "likely". */
data class Help(val cause: Cause, val certain: Boolean)

data class Failure(val online: Boolean = true, val http: Int? = null, val formatUnsupported: Boolean = false, val expired: Boolean = false, val limitReached: Boolean = false, val blocked: Boolean = false)

fun explain(f: Failure): Help = when {
    !f.online -> Help(Cause.NoInternet, true)
    f.expired -> Help(Cause.AccountExpired, true)
    f.formatUnsupported -> Help(Cause.FormatNotSupported, true)
    f.blocked -> Help(Cause.BrowserBlocked, false)
    f.http == 451 -> Help(Cause.Region, false)
    f.http == 429 || (f.limitReached && f.http in 400..499) -> Help(Cause.ConnectionLimit, false)
    f.http == 403 -> Help(Cause.Region, false)
    else -> Help(Cause.ChannelOffline, false)
}

/** A favourite or watch position, as saved. */
data class SavedKey(val id: String, val cleanName: String)

/**
 * Finds a saved item in a refreshed library. The id wins, unless it now belongs to a different name while the old name
 * still exists elsewhere, which happens when a provider renumbers its list.
 */
fun findSaved(saved: SavedKey, byId: (String) -> SavedKey?, byName: (String) -> SavedKey?): SavedKey? {
    val same = byId(saved.id)
    if (same != null && same.cleanName == saved.cleanName) return same
    return byName(saved.cleanName) ?: same
}
