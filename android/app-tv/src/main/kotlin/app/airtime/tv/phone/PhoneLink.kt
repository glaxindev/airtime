package app.airtime.tv.phone

import app.airtime.model.int
import app.airtime.model.text
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray

/**
 * A small web server that lives while the setup screen is open. It serves one page, and one address where the page talks to the TV.
 * The code works for one phone, and must be used within five minutes.
 */
class PhoneLink(
    private val page: String, val code: String = Channel.newCode(), private val clock: () -> Long = { System.nanoTime() / 1_000_000 }, private val answer: suspend (Message) -> Message,
) {
    private val channel = Channel(code)
    private val made = clock()
    private val turn = Mutex()
    private var phone: String? = null
    private var claimed = 0L
    private var last = 0
    private var server: EmbeddedServer<*, *>? = null
    /** A phone has used the code. */
    val connected get() = phone != null
    val over get() = if (phone == null) clock() - made > UNUSED_MS else clock() - claimed > USED_MS

    /** Returns the port. A fixed one is easier to type, so that is tried first. */
    suspend fun start(): Int = withContext(Dispatchers.IO) { try { listen(PORT) } catch (_: Exception) { listen(0) } }

    private suspend fun listen(port: Int): Int {
        val made = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            routing {
                get("/") {
                    call.guard()
                    call.response.header("Content-Security-Policy", "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; img-src data:; connect-src 'self'; form-action 'none'; frame-ancestors 'none'; base-uri 'none'")
                    call.respondText(page, ContentType.Text.Html)
                }
                post("/m/{token}") {
                    call.guard()
                    if (call.parameters["token"] != channel.token || over) return@post call.respondText("", status = HttpStatusCode.Gone)
                    val body = call.receiveChannel().readRemaining(LIMIT + 1L).readByteArray()
                    if (body.size > LIMIT) return@post call.respondText("", status = HttpStatusCode.PayloadTooLarge)
                    val reply = handle(body) ?: return@post call.respondText("", status = HttpStatusCode.Gone)
                    call.respondBytes(reply, ContentType.Application.OctetStream)
                }
            }
        }
        made.start(wait = false)
        return try { made.engine.resolvedConnectors().first().port.also { server = made } } catch (e: Exception) { made.stop(0, 0); throw e }
    }

    private fun ApplicationCall.guard() {
        response.header(HttpHeaders.CacheControl, "no-store")
        response.header("X-Content-Type-Options", "nosniff")
        response.header("Referrer-Policy", "no-referrer")
    }

    /** Null for anything that is not the next message of the one phone that belongs here. */
    internal suspend fun handle(body: ByteArray): ByteArray? = turn.withLock {
        val message = try { channel.open("phone", body) } catch (_: Exception) { return null }
        val number = message.data.int("n") ?: return null
        val from = message.data.text("id") ?: return null
        if (phone == null) { phone = from; claimed = clock() }
        // A message that was recorded and sent again has an old number.
        if (from != phone || number <= last) return null
        last = number
        channel.seal("tv:$number", answer(message))
    }

    fun stop() { server?.let { s -> server = null; Thread { s.stop(200, 500) }.start() } }

    companion object {
        const val PORT = 8123
        const val LIMIT = 21_000_000
        const val UNUSED_MS = 5 * 60_000L
        /** Time to type a login once the phone is connected. */
        const val USED_MS = 15 * 60_000L
    }
}
