package app.airtime.library

import android.Manifest
import android.os.Build
import android.os.Debug
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.airtime.database.AirtimeDatabase
import app.airtime.database.CategoryChoiceRow
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.Problem
import app.airtime.model.SavedKey
import app.airtime.model.SourceException
import app.airtime.network.Http
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

/** Runs on a device against the mock provider: node shared/test-streams/server.mjs 8090 on this computer. */
@RunWith(AndroidJUnit4::class)
class LibraryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val server = InstrumentationRegistry.getArguments().getString("server") ?: "http://10.0.2.2:8090"
    private lateinit var db: AirtimeDatabase
    private lateinit var repo: LibraryRepository
    private val dao get() = db.library()

    @Before fun open() {
        // Android 17 blocks servers on the local network without this. Requests then time out.
        if (Build.VERSION.SDK_INT >= 37) InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_LOCAL_NETWORK)
        context.deleteDatabase(NAME)
        db = AirtimeDatabase.open(context, NAME)
        repo = LibraryRepository(db, Http(backoffMs = longArrayOf(500, 1000)), SecretBox("test-logins"))
    }

    @After fun close() { db.close(); context.deleteDatabase(NAME) }

    private suspend fun source(user: String, password: String = "demo") = repo.addXtream(user, server, Login(user, password))
    private fun problem(block: suspend () -> Unit): Problem = runBlocking {
        try { block(); throw AssertionError("No problem reported") } catch (e: SourceException) { e.problem }
    }

    @Test fun importsAllThreeKinds() = runBlocking {
        val id = source("small")
        assertEquals(300, repo.refresh(id, ItemType.Live).items)
        assertEquals(150, repo.refresh(id, ItemType.Movie).items)
        assertEquals(50, repo.refresh(id, ItemType.Series).items)
        val categories = dao.categories(id, ItemType.Live).first()
        assertEquals(10, categories.size)
        assertTrue(categories.none { it.adult })
        assertEquals(30, categories[0].items)
        assertEquals("Harbor One 1 4K", dao.inCategory(id, ItemType.Live, categories[0].id, 10, 0)[0].name)
        db.user().chooseCategory(CategoryChoiceRow(id, ItemType.Live, "900", hidden = false))
        db.user().chooseCategory(CategoryChoiceRow(id, ItemType.Live, "3", pinned = true))
        val changed = dao.categories(id, ItemType.Live).first()
        assertEquals("3", changed[0].id)
        assertTrue(changed.any { it.adult })
    }

    @Test fun loginsAreEncryptedAndLinksAreNotStored() = runBlocking {
        val id = source("ana+test@exämple", "p&ss/wörd?#%")
        val row = db.sources().get(id)!!
        assertTrue("wörd" !in String(row.secret!!))
        repo.refresh(id, ItemType.Live)
        val item = dao.byId(id, ItemType.Live, "10001")!!
        assertNull(item.url)
        assertEquals(listOf("m3u8", "ts"), repo.playable(id, item, "m3u8").urls.map { it.substringAfterLast('.') })
        assertNull(SecretBox("another-key").open(row.secret!!))
    }

    @Test fun saysWhatIsWrong() {
        assertEquals(Problem.WrongLogin, problem { source("small", "wrong") })
        assertEquals(Problem.Expired, problem { source("expired") })
        assertEquals(Problem.Banned, problem { source("banned") })
        assertEquals(Problem.Disabled, problem { source("disabled") })
        assertEquals(Problem.Refused, problem { source("forbidden") })
        assertEquals(Problem.NotThisKind, problem { source("broken") })
        runBlocking { assertEquals(1, db.sources().get(source("full"))!!.activeConnections) }
    }

    @Test fun survivesDifficultServers() = runBlocking {
        val messy = source("messy")
        val count = repo.refresh(messy, ItemType.Live)
        assertEquals(6, count.items)
        assertTrue("${count.skipped}", count.skipped >= 1)
        assertEquals(1, repo.refresh(messy, ItemType.Movie).items)
        assertEquals(0, repo.refresh(messy, ItemType.Series).items)
        assertEquals(300, repo.refresh(source("nofull"), ItemType.Live).items)
        assertEquals(300, repo.refresh(source("redirect"), ItemType.Live).items)
        assertEquals(300, repo.refresh(source("strict"), ItemType.Live).items)
        assertEquals(300, repo.refresh(source("slow"), ItemType.Live).items)
    }

    @Test fun aFailedRefreshKeepsTheOldLibrary() = runBlocking {
        val id = source("small")
        repo.refresh(id, ItemType.Live)
        val before = dao.current(id, ItemType.Live).first()
        val problem = problem {
            repo.importer.m3u(id, null) { read -> read("#EXTM3U\n#EXTINF:-1,New\nhttp://a.example/1.ts\n".byteInputStream()); throw SourceException(Problem.TimedOut) }
        }
        assertEquals(Problem.TimedOut, problem)
        assertEquals(before, dao.current(id, ItemType.Live).first())
        assertEquals(30, dao.inCategory(id, ItemType.Live, "1", 100, 0).size)
        assertTrue(db.imports().unfinished().isEmpty())
        repo.refresh(id, ItemType.Live)
        assertEquals(1, db.imports().ofSource(id).size)
        assertEquals(300, db.query("SELECT COUNT(*) FROM item", null).use { it.moveToFirst(); it.getInt(0) })
        assertEquals("10001", repo.find(id, ItemType.Live, SavedKey("999", "harbor one 1"))?.providerId)
        assertEquals("10001", repo.find(id, ItemType.Live, SavedKey("10001", "gone"))?.providerId)
        assertNull(repo.find(id, ItemType.Live, SavedKey("999", "gone")))
        repo.remove(id)
        assertEquals(0, db.query("SELECT COUNT(*) FROM item", null).use { it.moveToFirst(); it.getInt(0) })
    }

    @Test fun aPlaylistHidesItsLogin() = runBlocking {
        val id = repo.addPlaylist("List", "$server/get.php?username=small&password=demo&type=m3u_plus")
        repo.refresh(id, ItemType.Live)
        val item = dao.byId(id, ItemType.Live, "10001")!!
        assertEquals("$server/live/{user}/{pass}/10001.ts", item.url)
        assertEquals("$server/live/small/demo/10001.ts", repo.playable(id, item).urls.single())
        assertNotNull(dao.byId(id, ItemType.Movie, "500001"))
    }

    @Test fun freeChannelsAreAllLive() = runBlocking {
        val id = source("small")
        val list = "#EXTM3U\n#EXTINF:-1,Quay\nhttp://a.example/loop.mp4\n"
        assertEquals(1, repo.importer.m3u(id, null) { read -> read(list.byteInputStream()) }.getValue(ItemType.Movie).items)
        val counts = repo.importer.m3u(id, null, liveOnly = true) { read -> read(list.byteInputStream()) }
        assertEquals(1 to 0, counts.getValue(ItemType.Live).items to counts.getValue(ItemType.Movie).items)
    }

    @Test fun fiftyThousandItems() = runBlocking {
        val id = source("large")
        var firstMs = 0L
        var slowestRead = 0L
        val start = System.nanoTime()
        fun passed() = (System.nanoTime() - start) / 1_000_000
        val import = async {
            ItemType.entries.sumOf { type -> repo.refresh(id, type).items }
        }
        // Someone browsing while it imports.
        while (!import.isCompleted) {
            var found = 0
            val ms = measureTimeMillis { found = dao.inCategory(id, ItemType.Live, "1", 50, 0).size }
            if (firstMs == 0L && found > 0) firstMs = passed()
            slowestRead = maxOf(slowestRead, ms)
            delay(50)
        }
        assertEquals(50_000, import.await())
        val total = passed()
        val queries = listOf("harbor", "the", "t", "news 12", "long bridge", "cop", "nothing here")
        queries.forEach { repo.search(id, it) }
        val searches = queries.associateWith { q -> List(5) { measureTimeMillis { repo.search(id, q) } }.sorted()[2] }
        val memory = Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss / 1024
        val report = "first=$firstMs total=$total slowestRead=$slowestRead search=$searches memoryMb=$memory"
        Log.i("AirtimeMeasure", report)
        assertTrue(report, firstMs in 1..5_000)
        assertTrue(report, total < 60_000)
        assertTrue(report, searches.values.max() < 200)
        assertTrue(repo.search(id, "harbor news").isNotEmpty())
        assertTrue(repo.search(id, "HARBOR  Néws").isNotEmpty())
    }

    /** The real public list, once. Skipped when there is no internet, because it tests someone else's server. */
    @Test fun freeChannels() = runBlocking {
        val id = repo.addPlaylist("Free channels", FREE_CHANNELS, app.airtime.model.SourceKind.Free)
        val count = try { repo.refresh(id, ItemType.Live) } catch (e: SourceException) { org.junit.Assume.assumeNoException(e); return@runBlocking }
        Log.i("AirtimeMeasure", "free=${count.items} skipped=${count.skipped} categories=${dao.categories(id, ItemType.Live).first().size}")
        assertTrue(count.items > 100)
    }

    private companion object { const val NAME = "test.db" }
}
