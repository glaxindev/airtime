package app.airtime.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The same cases run against the web app, in web/src/core/shared-cases.test.ts. */
class SharedCasesTest {
    private val folder = File(System.getProperty("fixtures"))
    private val cases = Json.parseToJsonElement(File(folder, "cases.json").readText()).jsonObject

    private fun each(group: String, check: (JsonObject) -> Unit) = cases[group]!!.jsonArray.forEach { check(it.jsonObject) }
    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.flag(key: String) = this[key]?.jsonPrimitive?.boolean ?: false

    @Test fun addresses() = each("address") {
        val got = parseAddress(it.str("in")!!)
        assertEquals(it.str("in"), it.str("server"), got?.server)
        assertEquals(it.str("in"), it.str("username"), got?.login?.username)
        assertEquals(it.str("in"), it.str("password"), got?.login?.password)
    }

    @Test fun cleanNames() = each("cleanName") { assertEquals(it.str("out"), cleanName(it.str("in")!!)) }
    @Test fun adult() = each("adult") { assertEquals(it.str("in"), it.flag("out"), isAdult(it.str("in")!!)) }
    @Test fun titles() = each("title") { assertEquals(it.str("out"), decodeTitle(it.str("in")!!)) }
    @Test fun redaction() = each("redact") { assertEquals(it.str("out"), redact(it.str("in")!!)) }

    @Test fun links() = each("xtreamLink") {
        val type = ItemType.entries.first { t -> t.name.equals(it.str("type"), true) }
        assertEquals(it.str("out"), xtreamLink(it.str("server")!!, Login(it.str("username")!!, it.str("password")!!), type, it.str("id")!!, it.str("ext")!!))
    }

    @Test fun help() = each("help") {
        val got = explain(Failure(it["online"]?.jsonPrimitive?.boolean ?: true, it.str("http")?.toInt(), it.flag("format"), it.flag("expired"), it.flag("limitReached"), it.flag("blocked")))
        assertEquals(it.str("why"), it.str("cause"), got.cause.name)
        assertEquals(it.str("why"), it.flag("certain"), got.certain)
    }

    @Test fun favourites() = each("favourite") {
        fun key(a: JsonArray) = SavedKey(a[0].jsonPrimitive.content, a[1].jsonPrimitive.content)
        val items = it["items"]!!.jsonArray.map { i -> key(i.jsonArray) }
        val got = findSaved(key(it["saved"]!!.jsonArray), { id -> items.find { i -> i.id == id } }, { n -> items.find { i -> i.cleanName == n } })
        assertEquals(it.str("why"), it.str("out"), got?.id)
    }

    @Test fun oddPlaylist() {
        val want = Json.parseToJsonElement(File(folder, "oddities.json").readText()).jsonObject
        val text = File(folder, "oddities.m3u").readText().replace("\r\n", "\n")
        for ((name, variant) in mapOf("LF" to text, "CRLF" to text.replace("\n", "\r\n"), "CR" to text.replace("\n", "\r"), "BOM" to "\uFEFF$text", "no header" to text.substringAfter("\n"))) {
            val got = mutableListOf<M3uEntry>()
            val result = readM3u(variant.reader()) { got += it }
            assertEquals(name, want.str("skipped")!!.toInt(), result.skipped)
            assertEquals(name, want["items"]!!.jsonArray.size, got.size)
            want["items"]!!.jsonArray.map { it.jsonObject }.zip(got).forEach { (w, g) ->
                val fields = mapOf(
                    "type" to g.type.name.lowercase(), "name" to g.name, "group" to g.group, "number" to g.number, "epgId" to g.epgId, "logo" to g.logo, "url" to g.url,
                    "userAgent" to g.userAgent, "referrer" to g.referrer, "season" to g.season, "episode" to g.episode,
                )
                for ((key, value) in fields) assertEquals("$name, ${g.name}, $key", w.str(key), value?.toString())
                w.str("id")?.let { assertEquals(it, g.id) }
            }
        }
    }

    @Test fun backupMadeByTheOtherApp() {
        val backup = cases["backup"]!!.jsonObject
        val file = backup["file"] as? JsonObject ?: return
        assertEquals(backup.str("content"), Backup.open(file.toString(), backup.str("passphrase")!!))
    }

    @Test fun backupRoundTrip() {
        val sealed = Backup.seal("""{"a":"é"}""", "pässphrase", 1000)
        assertTrue("a" !in Json.parseToJsonElement(sealed).jsonObject.keys && "é" !in sealed)
        assertEquals("""{"a":"é"}""", Backup.open(sealed, "pässphrase"))
        assertTrue(assertThrows(BackupException::class.java) { Backup.open(sealed, "wrong") }.wrongPassphrase)
        assertTrue(!assertThrows(BackupException::class.java) { Backup.open("hello", "x") }.wrongPassphrase)
        assertTrue(Backup.deriveKey("pässphrase", ByteArray(16), 1000).contentEquals(Backup.deriveKeyByHand("pässphrase", ByteArray(16), 1000)))
    }
}
