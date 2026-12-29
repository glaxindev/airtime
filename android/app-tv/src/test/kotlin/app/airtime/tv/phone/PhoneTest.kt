package app.airtime.tv.phone

import app.airtime.model.obj
import app.airtime.model.text
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

class PhoneTest {
    private val v = Json.parseToJsonElement(File("../../shared/fixtures/phone.json").readText()) as JsonObject
    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun hello(n: Int, id: String = "a") = Message(buildJsonObject { put("kind", "hello"); put("n", n); put("id", id) })

    @Test fun `the page and the TV understand each other`() {
        val channel = Channel(v.text("code")!!)
        assertEquals(v.text("token"), channel.token)
        val sealed = bytes(v.text("sealed")!!)
        assertArrayEquals(sealed, channel.seal("phone", Message(v.obj("data")!!, v["file"]!!.let { Json.decodeFromString<String>(it.toString()) }.toByteArray()), bytes(v.text("nonce")!!)))
        val back = channel.open("phone", sealed)
        assertEquals("Café", back.data.text("name"))
        assertEquals("#EXTM3U\n", String(back.file))
        assertThrows(Exception::class.java) { channel.open("tv:1", sealed) }
    }

    @Test fun `a code belongs to one phone and messages cannot be repeated`() = runBlocking {
        val link = PhoneLink("") { Message(buildJsonObject { put("ok", true) }) }
        val phone = Channel(link.code)
        val first = phone.seal("phone", hello(1))
        val reply = link.handle(first)
        assertNotNull(reply)
        assertEquals("true", phone.open("tv:1", reply!!).data.text("ok"))
        assertNull("the same message again", link.handle(first))
        assertNull("another phone", link.handle(phone.seal("phone", hello(2, "b"))))
        assertNull("another code", link.handle(Channel(Channel.newCode()).seal("phone", hello(3))))
        assertNotNull(link.handle(phone.seal("phone", hello(2))))
        Unit
    }

    @Test fun `an unused code ends after five minutes`() {
        var now = 0L
        val link = PhoneLink("", clock = { now }) { it }
        now = 5 * 60_000L
        assertTrue(!link.over)
        now += 1
        assertTrue(link.over)
    }

    @Test fun `the server serves the page and refuses strangers`() = runBlocking {
        val link = PhoneLink("<p>page</p>") { it }
        val port = link.start()
        fun ask(path: String, body: ByteArray? = null) = (URI("http://127.0.0.1:$port$path").toURL().openConnection() as HttpURLConnection).apply { if (body != null) { doOutput = true; outputStream.use { it.write(body) } } }
        try {
            val page = ask("/")
            assertEquals("<p>page</p>", page.inputStream.reader().readText())
            assertTrue(page.getHeaderField("Content-Security-Policy").startsWith("default-src 'none'"))
            assertEquals("no-store", page.getHeaderField("Cache-Control"))
            assertEquals(410, ask("/m/0000", ByteArray(40)).responseCode)
            val token = Channel(link.code).token
            assertEquals(410, ask("/m/$token", ByteArray(40)).responseCode)
            assertEquals(200, ask("/m/$token", Channel(link.code).seal("phone", hello(1))).responseCode)
        } finally { link.stop() }
    }

    @Test fun `codes use clear characters`() = repeat(200) { assertTrue(Channel.newCode().matches(Regex("([0-9A-HJKMNP-TV-Z]{4}-){2}[0-9A-HJKMNP-TV-Z]{4}"))) }
}
