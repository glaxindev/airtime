package app.airtime.model

enum class ItemType { Live, Movie, Series }

enum class SourceKind { Xtream, M3u, Free }

data class Login(val username: String, val password: String) {
    /** Never prints the login, so it cannot reach a log by accident. */
    override fun toString() = "Login(***)"
}

data class Category(val id: String, val name: String, val adult: Boolean = isAdult(name))

/** One channel, movie or series, as read from a provider. */
data class Item(
    val type: ItemType,
    val id: String,
    val name: String,
    val categoryId: String,
    val number: Int? = null,
    val logo: String? = null,
    val epgId: String? = null,
    /** File ending of a movie. */
    val ext: String? = null,
    /** Playlist sources only. Xtream links are built when needed. */
    val url: String? = null,
    val userAgent: String? = null,
    val referrer: String? = null,
    val added: Long? = null,
    val rating: Double? = null,
    val adult: Boolean = false,
)

data class Episode(
    val seriesId: String,
    val id: String,
    val season: Int,
    val number: Int,
    val name: String,
    val ext: String? = null,
    val url: String? = null,
    val plot: String? = null,
    val seconds: Int? = null,
)

data class Programme(val title: String, val description: String, val start: Long, val end: Long)

data class Details(val plot: String?, val genre: String?, val released: String?, val seconds: Int?, val rating: Double?, val cast: String?, val backdrop: String? = null)

data class Series(val details: Details, val episodes: List<Episode>)

enum class AccountStatus { Active, Expired, Banned, Disabled }

data class Account(
    val status: AccountStatus,
    /** Seconds since 1970. Null means it never expires. */
    val expires: Long?,
    val active: Int?,
    val max: Int?,
    val formats: List<String>,
    val httpsPort: Int?,
    val timezone: String?,
) {
    val limitReached get() = max != null && max > 0 && active != null && active >= max
}

/** Why a source could not be opened. The text shown to the user belongs to the app. */
enum class Problem {
    WrongLogin, Expired, Banned, Disabled, Refused, TooManyRequests, NotFound, ServerError, Unreachable, TimedOut, NoInternet,
    BadCertificate, NotThisKind, TooLarge, Empty,
}

class SourceException(val problem: Problem, cause: Throwable? = null) : java.io.IOException(problem.name, cause)
