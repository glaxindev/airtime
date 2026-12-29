package app.airtime.model

import java.text.Normalizer
import kotlin.io.encoding.Base64

private val COUNTRY = Regex("""^\s*(?:\|[A-Z]{2,3}\||[A-Z]{2,3}\s*[:|])\s*""")
private val MARKS = Regex("""\p{M}+""")
private val SEPARATORS = Regex("""[^\p{L}\p{N}]+""")
private val QUALITY = setOf(
    "sd", "hd", "fhd", "uhd", "4k", "8k", "hevc", "h264", "h265", "x264", "x265", "576p", "720p", "1080p", "1080i", "2160p", "50fps", "60fps", "raw", "vip", "backup",
)

/** The name without quality, country and accents. Used for search and to find a favourite again after its id changes. */
fun cleanName(name: String): String {
    val plain = Normalizer.normalize(name.replace(COUNTRY, ""), Normalizer.Form.NFKD).replace(MARKS, "").lowercase().replace("+", " plus ")
    val words = plain.split(SEPARATORS).filter { it.isNotEmpty() && it !in QUALITY }
    return words.joinToString(" ").ifEmpty { name.trim().lowercase() }
}

private val ADULT = Regex(
    """(?:^|[^\p{L}\p{N}])(?:xxx|adults?(?!\s*swim)|18\s?\+|\+\s?18|porn\p{L}*|erotic\p{L}*|nsfw)(?=$|[^\p{L}\p{N}])""",
    RegexOption.IGNORE_CASE,
)

fun isAdult(name: String) = ADULT.containsMatchIn(name)

private val BASE64 = Regex("""^[A-Za-z0-9+/]+={0,2}$""")

/** Some servers send programme titles as Base64, others as plain text, and none say which. */
fun decodeTitle(text: String): String {
    if (text.isEmpty() || text.length % 4 != 0 || !BASE64.matches(text)) return text
    val decoded = try {
        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(text))).toString()
    } catch (_: Exception) {
        return text
    }
    return if (decoded.any { it.isISOControl() && it !in "\r\n\t" }) text else decoded
}
