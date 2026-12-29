package app.airtime.tv

import app.airtime.model.text
import app.airtime.tv.phone.Channel
import app.airtime.tv.phone.Message
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URI

/** Stands in for the page on the phone, and speaks its language. */
class Phone(code: String) {
    private val channel = Channel(code)
    private var n = 0
    var last: String? = null
    fun send(kind: String, file: ByteArray = ByteArray(0), more: JsonObjectBuilder.() -> Unit = {}): Message {
        val number = ++n
        val c = URI("http://127.0.0.1:8123/m/${channel.token}").toURL().openConnection() as HttpURLConnection
        c.doOutput = true
        c.outputStream.use { it.write(channel.seal("phone", Message(buildJsonObject { put("kind", kind); put("n", number); put("id", "test"); more() }, file))) }
        return channel.open("tv:$number", c.inputStream.readBytes())
    }
    fun wait(): String? { repeat(80) { val d = send("status").data; val s = d.text("state"); last = d.text("text"); if (s != "waiting" && s != "working") return s; Thread.sleep(250) }; return "too slow" }
}
