package app.airtime.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.Reader

private const val MAX_RECORD = 256 * 1024
private val NEXT_RECORD = Regex(""",\s*(?=\{\s*")""")

/**
 * Reads a huge list one record at a time, without holding the list in memory. A record that cannot be read is
 * skipped and counted; the rest still arrive. Works for `[{...},{...}]` and for `{"0":{...},"1":{...}}`.
 */
fun readRecords(input: Reader, onRecord: (JsonObject) -> Unit): Int {
    val buffer = CharArray(32 * 1024)
    val record = StringBuilder()
    var depth = 0
    var inString = false
    var escaped = false
    var skipped = 0
    // After a runaway record, skip to the next "},{".
    var lost = false
    var last = ' '
    var beforeLast = ' '

    fun parse(text: String): JsonObject? = try { Json.parseToJsonElement(text) as? JsonObject } catch (_: Exception) { null }
    fun finish() {
        val text = record.toString()
        record.clear()
        val whole = parse(text)
        if (whole != null) return onRecord(whole)
        // A missing quote or bracket swallows the records after it. Separate them again.
        val parts = text.split(NEXT_RECORD)
        for (part in parts) {
            val one = parse(part) ?: parse(part.substringBeforeLast('}') + "}") ?: parse("${part.trimEnd().trimEnd(',', ']')}}")
            if (one != null) onRecord(one) else skipped++
        }
    }

    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        for (i in 0 until count) {
            val c = buffer[i]
            if (lost) {
                if (c == '{' && last == ',' && beforeLast == '}') lost = false else {
                    if (!c.isWhitespace()) { beforeLast = last; last = c }
                    continue
                }
            }
            if (depth >= 2) record.append(c)
            if (inString) {
                if (escaped) escaped = false else if (c == '\\') escaped = true else if (c == '"') inString = false
            } else when (c) {
                '"' -> inString = true
                '{', '[' -> { if (++depth == 2) { record.clear(); record.append(c) } }
                '}', ']' -> { depth--; if (depth == 1) { if (record.startsWith("{")) finish() else record.clear() } }
            }
            if (record.length > MAX_RECORD) { finish(); depth = 1; inString = false; escaped = false; lost = true }
        }
    }
    if (record.startsWith("{")) finish()
    return skipped
}

/** Providers mix up text and numbers, so every read accepts both. */
fun JsonObject.text(vararg keys: String): String? = keys.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null } }
fun JsonObject.long(vararg keys: String): Long? = keys.firstNotNullOfOrNull { k -> text(k)?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.takeIf { d -> d.isFinite() }?.toLong() } }
fun JsonObject.int(vararg keys: String): Int? = long(*keys)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
fun JsonObject.decimal(vararg keys: String): Double? = keys.firstNotNullOfOrNull { text(it)?.toDoubleOrNull()?.takeIf { d -> d.isFinite() } }

/** An id as text, so 10007 and 10007.0 and "10007" are the same. */
fun JsonObject.id(vararg keys: String): String? = text(*keys)?.removeSuffix(".0")
fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

/** Lists arrive as arrays, or as objects keyed by number. */
fun JsonElement?.records(): List<JsonObject> = when (this) {
    is JsonArray -> filterIsInstance<JsonObject>()
    is JsonObject -> values.filterIsInstance<JsonObject>()
    else -> emptyList()
}
