package app.airtime.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

class XtreamTest {
    private fun json(text: String) = Json.parseToJsonElement(text) as JsonObject
    /** The list the mock server sends to the account "messy". */
    private val messy = File(System.getProperty("fixtures"), "messy-live.json").readText()

    @Test fun oneBrokenRecordDoesNotLoseTheRest() {
        val items = mutableListOf<Item>()
        readRecords(messy.reader()) { o -> readLive(o)?.let { items += it } }
        assertEquals(listOf("10001", "10002", "10004", "10006", "10007", "10008"), items.map { it.id })
        assertEquals(listOf("Harbor News", "12345", "Lantern {Kids} \"Live\"", "Missing end", "Copper Cinema", "Café Música"), items.map { it.name })
        assertEquals("1", items[0].categoryId)
        assertEquals(NO_CATEGORY, items[1].categoryId)
    }

    @Test fun recordsArriveWhateverTheReadSize() {
        val slow = object : java.io.Reader() {
            val from = messy.reader()
            override fun read(b: CharArray, o: Int, n: Int) = from.read(b, o, 1)
            override fun close() = Unit
        }
        val ids = mutableListOf<String>()
        readRecords(slow) { o -> readLive(o)?.let { ids += it.id } }
        assertEquals(6, ids.size)
    }

    @Test fun listsKeyedByNumberAndEmptyAnswers() {
        fun count(text: String): Int { var n = 0; readRecords(text.reader()) { n++ }; return n }
        assertEquals(2, count("""{"0":{"a":1},"1":{"a":{"b":[1,{"c":2}]}}}"""))
        assertEquals(0, count("[]")); assertEquals(0, count("{}")); assertEquals(0, count("null")); assertEquals(0, count("")); assertEquals(0, count("[[{\"a\":1}]]"))
    }

    @Test fun aRunawayRecordDoesNotStopTheList() {
        val list = """[{"stream_id":1,"name":"open,""" + "x".repeat(300_000) + """},""" + (2..500).joinToString(",") { """{"stream_id":$it,"name":"Channel $it"}""" } + "]"
        var n = 0
        readRecords(list.reader()) { if (readLive(it) != null) n++ }
        assertEquals(499, n)
    }

    @Test fun accounts() {
        fun account(user: String) = readAccount(json("""{"user_info":$user,"server_info":[]}"""), 1000)
        assertEquals(AccountStatus.Active, account("""{"auth":"1","status":"Active","exp_date":null,"max_connections":"2","active_cons":2}""").status)
        assertEquals(true, account("""{"auth":1,"max_connections":"2","active_cons":2}""").limitReached)
        assertEquals(AccountStatus.Expired, account("""{"auth":1,"status":"Active","exp_date":"999"}""").status)
        assertEquals(AccountStatus.Banned, account("""{"auth":1,"status":"Banned"}""").status)
        assertEquals(AccountStatus.Disabled, account("""{"auth":1,"status":"disabled"}""").status)
        assertNull(account("""{"auth":1,"exp_date":"0"}""").expires)
        assertEquals(Problem.WrongLogin, assertThrows(SourceException::class.java) { account("""{"auth":0}""") }.problem)
        assertEquals(Problem.NotThisKind, assertThrows(SourceException::class.java) { readAccount(json("{}"), 0) }.problem)
    }

    @Test fun episodesAsObjectOrList() {
        val one = """[{"id":"5","episode_num":"2","title":"B","season":1,"info":[]},{"id":4,"episode_num":1,"title":"A","season":"1","info":{"duration_secs":"60"}}]"""
        for (text in listOf("""{"episodes":{"1":$one}}""", """{"episodes":[$one]}""", """{"episodes":$one}""")) {
            val list = readEpisodes("9", json(text))
            assertEquals(text, listOf("4", "5"), list.map { it.id })
            assertEquals(60, list[0].seconds)
        }
        assertEquals(0, readEpisodes("9", json("""{"episodes":[]}""")).size)
        assertNull(readDetails(json("""{"info":[]}""")).plot)
    }

    @Test fun retriesTwiceThenSwitchesFormatThenStops() {
        assertEquals(Attempt(0, 1000), nextAttempt(0, 1, 2, true))
        assertEquals(Attempt(0, 2500), nextAttempt(0, 2, 2, true))
        assertEquals(Attempt(1, 0), nextAttempt(0, 3, 2, true))
        assertNull(nextAttempt(1, 1, 2, true))
        assertEquals(Attempt(1, 0), nextAttempt(0, 1, 2, false))
        assertNull(nextAttempt(0, 3, 1, true))
        assertEquals(listOf("m3u8", "ts"), liveFormats(listOf("ts", "m3u8", "rtmp"), "m3u8"))
        assertEquals(listOf("ts"), liveFormats(listOf("ts"), "m3u8"))
        assertEquals(listOf("ts", "m3u8"), liveFormats(emptyList(), null))
    }

    @Test fun playlistsKeepNoLogin() {
        val login = Login("ana+b", "p&w")
        val hidden = hideLogin("http://h/live/ana%2Bb/p%26w/1.ts", login)
        assertEquals("http://h/live/{user}/{pass}/1.ts", hidden)
        assertEquals("http://h/live/ana%2Bb/p%26w/1.ts", fillLogin(hidden, login))
        assertEquals("Login(***)", login.toString())
    }

    @Test fun aStreamIsNotAPlaylist() {
        assertEquals(Problem.NotThisKind, assertThrows(SourceException::class.java) { readM3u("#EXTM3U\n#EXT-X-TARGETDURATION:6\n".reader()) {} }.problem)
        assertEquals(Problem.TooLarge, assertThrows(SourceException::class.java) { readM3u("http://a.example/1\n".repeat(5).reader(), 3) {} }.problem)
    }
}
