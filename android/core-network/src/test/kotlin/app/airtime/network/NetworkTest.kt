package app.airtime.network

import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.Problem
import app.airtime.model.SourceException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class NetworkTest {
    private val server = MockWebServer()
    private val http = Http(backoffMs = longArrayOf(10, 20))
    private val base get() = server.url("/").toString().trimEnd('/')
    private val client get() = XtreamClient(http, base, Login("ana+test@exämple", "p&ss/wörd?#%"))

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private fun answer(code: Int, body: String = "", vararg headers: Pair<String, String>) =
        server.enqueue(MockResponse.Builder().code(code).body(body).apply { headers.forEach { addHeader(it.first, it.second) } }.build())
    private fun problem(block: suspend () -> Unit): Problem = runBlocking {
        try { block(); throw AssertionError("No problem reported") } catch (e: SourceException) { assertTrue("ana" !in e.toString()); e.problem }
    }

    @Test fun signsInWithSpecialCharacters() = runBlocking {
        answer(200, """{"user_info":{"auth":1,"status":"Active","max_connections":"1"}}""")
        assertEquals(1, client.account().max)
        val url = server.takeRequest().url
        assertEquals("ana+test@exämple", url.queryParameter("username"))
        assertEquals("p&ss/wörd?#%", url.queryParameter("password"))
    }

    @Test fun namesEveryProblem() {
        answer(401); assertEquals(Problem.Refused, problem { client.account() })
        answer(403); assertEquals(Problem.Refused, problem { client.account() })
        answer(404); assertEquals(Problem.NotFound, problem { client.account() })
        answer(500); assertEquals(Problem.ServerError, problem { client.account() })
        answer(200, "<html>"); assertEquals(Problem.NotThisKind, problem { client.account() })
        answer(200, "[]"); assertEquals(Problem.NotThisKind, problem { client.account() })
        answer(200, """{"user_info":{"auth":0}}"""); assertEquals(Problem.WrongLogin, problem { client.account() })
        assertEquals(Problem.Unreachable, problem { XtreamClient(http, "http://127.0.0.1:1", Login("a", "b")).account() })
        assertEquals(Problem.Unreachable, problem { XtreamClient(http, "http://nowhere.invalid", Login("a", "b")).account() })
    }

    @Test fun backsOffThenContinues() = runBlocking {
        answer(429, "", "Retry-After" to "0"); answer(503); answer(200, """[{"category_id":1,"category_name":"News"}]""")
        assertEquals("News", client.categories(ItemType.Live).single().name)
        repeat(3) { answer(429) }
        assertEquals(Problem.TooManyRequests, problem { client.categories(ItemType.Live) })
        assertEquals(6, server.requestCount)
    }

    @Test fun followsRedirects() = runBlocking {
        answer(302, "", "Location" to "/moved"); answer(200, "[]")
        assertEquals(0, client.items(ItemType.Live) {})
    }

    @Test fun neverMoreThanTwoAtOnce() = runBlocking {
        val open = AtomicInteger(); val most = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                most.accumulateAndGet(open.incrementAndGet(), ::maxOf); Thread.sleep(50); open.decrementAndGet()
                return MockResponse.Builder().body("[]").build()
            }
        }
        List(8) { async { client.items(ItemType.Live) {} } }.awaitAll()
        assertEquals(2, most.get())
    }

    @Test fun opensGzip() = runBlocking {
        val zipped = Buffer().also { b -> GzipSink(b).buffer().use { it.writeUtf8("#EXTM3U") } }
        server.enqueue(MockResponse.Builder().body(zipped).build())
        assertEquals("#EXTM3U", http.get("$base/list.m3u.gz") { it.reader().readText() })
    }

    @Test fun aHalfDownloadedListIsAProblem() {
        server.enqueue(MockResponse.Builder().body("""[{"stream_id":1,"name":"a"},{"stream_id":2""").setHeader("Content-Length", "9999").onResponseBody(mockwebserver3.SocketEffect.ShutdownConnection).build())
        assertEquals(Problem.Unreachable, problem { client.items(ItemType.Live) {} })
    }

    @Test fun stopsWhenCancelled() = runBlocking {
        server.enqueue(MockResponse.Builder().body("[]").headersDelay(20, TimeUnit.SECONDS).build())
        val job = async { client.items(ItemType.Live) {} }
        kotlinx.coroutines.delay(200)
        val start = System.nanoTime()
        job.cancel(); try { job.await() } catch (_: kotlinx.coroutines.CancellationException) {}
        assertTrue((System.nanoTime() - start) / 1_000_000 < 2_000)
    }
}
