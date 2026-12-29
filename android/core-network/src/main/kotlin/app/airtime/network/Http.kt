package app.airtime.network

import app.airtime.model.Problem
import app.airtime.model.SourceException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.GZIPInputStream
import javax.net.ssl.SSLException

/**
 * Downloads for one source. At most two requests run at a time, and it backs off when the server is busy.
 * Failures become a [Problem], because network messages can contain the address, and so the login.
 */
class Http(
    base: OkHttpClient = OkHttpClient(),
    private val userAgent: String = "Airtime",
    private val backoffMs: LongArray = longArrayOf(1_000, 3_000),
) {
    private val client = base.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val permits = Semaphore(2)

    /** [read] runs on a background thread while the answer is still arriving. */
    suspend fun <T> get(url: String, read: (InputStream) -> T): T = permits.withPermit {
        var attempt = 0
        while (true) {
            val wait: Long
            try {
                return@withPermit cancellable { call -> runInterruptible(Dispatchers.IO) { once(url, read, call) } }
            } catch (e: Busy) {
                if (attempt >= backoffMs.size) throw SourceException(e.problem)
                wait = maxOf(backoffMs[attempt], e.retryAfterMs)
            }
            attempt++
            delay(wait)
        }
        @Suppress("UNREACHABLE_CODE") error("")
    }

    /** Leaving a screen closes the connection at once, even while a slow server says nothing. */
    private suspend fun <T> cancellable(block: suspend (AtomicReference<Call?>) -> T): T = coroutineScope {
        val call = AtomicReference<Call?>()
        val watch = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { call.get()?.cancel() } }
        try {
            block(call)
        } catch (e: Exception) {
            ensureActive()
            throw e
        } finally {
            watch.cancel()
        }
    }

    private fun <T> once(url: String, read: (InputStream) -> T, running: AtomicReference<Call?>): T {
        val request = try {
            Request.Builder().url(url).header("User-Agent", userAgent).build()
        } catch (_: IllegalArgumentException) {
            throw SourceException(Problem.Unreachable)
        }
        try {
            client.newCall(request).also(running::set).execute().use { response ->
                when (response.code) {
                    in 200..299 -> Unit
                    401, 403 -> throw SourceException(Problem.Refused)
                    404, 410 -> throw SourceException(Problem.NotFound)
                    429, 503 -> throw Busy(if (response.code == 429) Problem.TooManyRequests else Problem.ServerError, (response.header("Retry-After")?.toLongOrNull() ?: 0).coerceIn(0, 30) * 1000)
                    else -> throw SourceException(Problem.ServerError)
                }
                return read(unzipped(response.body.byteStream()))
            }
        } catch (e: SourceException) {
            throw e
        } catch (e: Busy) {
            throw e
        } catch (e: IOException) {
            throw SourceException(
                when (e) {
                    is UnknownHostException, is ConnectException -> Problem.Unreachable
                    is SocketTimeoutException -> Problem.TimedOut
                    is SSLException -> Problem.BadCertificate
                    else -> Problem.Unreachable
                },
            )
        }
    }

    private class Busy(val problem: Problem, val retryAfterMs: Long) : RuntimeException()
}

/** Playlists are sometimes gzip files, whatever the server calls them. */
fun unzipped(input: InputStream): InputStream {
    val stream = input.buffered(64 * 1024)
    stream.mark(2)
    val gzip = stream.read() == 0x1f && stream.read() == 0x8b
    stream.reset()
    return if (gzip) GZIPInputStream(stream, 64 * 1024) else stream
}
