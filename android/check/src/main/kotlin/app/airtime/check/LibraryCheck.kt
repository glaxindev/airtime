package app.airtime.check

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.airtime.database.AirtimeDatabase
import app.airtime.database.CategoryRow
import app.airtime.database.ItemRow
import app.airtime.library.FREE_CHANNELS
import app.airtime.library.LibraryRepository
import app.airtime.library.Playable
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.SourceException
import app.airtime.model.SourceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class Sample(val label: Int, val user: String?) { Small(R.string.import_small, "small"), Large(R.string.import_large, "large"), Free(R.string.import_free, null) }

private const val PAGE = 200

/** Imports a sample source into the real database and shows what arrives, with timings. */
class LibraryCheck(context: Context, private val scope: CoroutineScope) {
    private val db = AirtimeDatabase.open(context, "check.db")
    private val repo = LibraryRepository(db)
    private var watching: Job? = null
    private var searching: Job? = null
    private var sourceId = 0L
    private var category = ""

    var sample by mutableStateOf<Sample?>(null); private set
    var saved by mutableStateOf(0); private set
    var done by mutableStateOf<Result?>(null); private set
    var problem by mutableStateOf<String?>(null); private set
    var categories by mutableStateOf<List<CategoryRow>>(emptyList()); private set
    var chosen by mutableStateOf<String?>(null); private set
    var query by mutableStateOf(""); private set
    var searchMs by mutableStateOf<Long?>(null); private set
    val items = mutableStateListOf<ItemRow>()

    data class Result(val items: Int, val skipped: Int, val totalMs: Long, val firstMs: Long)

    fun load(next: Sample, server: String) {
        if (sample != null && done == null && problem == null) return
        sample = next; saved = 0; done = null; problem = null; categories = emptyList(); chosen = null; items.clear(); query = ""; searchMs = null
        watching?.cancel()
        scope.launch {
            try {
                if (sourceId != 0L) repo.remove(sourceId)
                repo.importer.cleanUp()
                val start = SystemClock.elapsedRealtime()
                var first = 0L
                sourceId = if (next.user == null) repo.addPlaylist("Free", FREE_CHANNELS, SourceKind.Free) else repo.addXtream("Test", server, Login(next.user, "demo"))
                watch()
                var count = 0
                var skipped = 0
                for (type in if (next.user == null) listOf(ItemType.Live) else ItemType.entries) {
                    val before = count
                    val result = repo.refresh(sourceId, type) { n ->
                        if (first == 0L && n > 0) first = SystemClock.elapsedRealtime() - start
                        saved = before + n
                    }
                    count += result.items; skipped += result.skipped
                }
                done = Result(count, skipped, SystemClock.elapsedRealtime() - start, first)
            } catch (e: SourceException) {
                problem = e.problem.name
            }
        }
    }

    private fun watch() {
        watching = scope.launch {
            db.library().categories(sourceId, ItemType.Live).collectLatest { list ->
                categories = list
                if (query.isEmpty() && list.isNotEmpty() && (chosen == null || items.size < PAGE)) choose(chosen ?: list[0].id)
            }
        }
    }

    fun choose(id: String) {
        query = ""; searchMs = null; chosen = id; category = id
        scope.launch {
            val rows = db.library().inCategory(sourceId, ItemType.Live, id, PAGE, 0)
            if (category == id && query.isEmpty()) { items.clear(); items.addAll(rows) }
        }
    }

    /** The next page, when the end of the list comes into view. */
    fun more() {
        if (query.isNotEmpty() || items.size < PAGE || items.size % PAGE != 0) return
        val id = category
        val from = items.size
        scope.launch {
            val rows = db.library().inCategory(sourceId, ItemType.Live, id, PAGE, from)
            if (category == id && items.size == from) items.addAll(rows)
        }
    }

    fun search(text: String) {
        query = text
        searching?.cancel()
        if (text.isBlank()) return choose(category)
        searching = scope.launch {
            val start = SystemClock.elapsedRealtime()
            val rows = repo.search(sourceId, text)
            searchMs = SystemClock.elapsedRealtime() - start
            items.clear(); items.addAll(rows)
        }
    }

    suspend fun open(item: ItemRow): Playable? = try {
        if (item.type == ItemType.Series) repo.series(sourceId, item).episodes.firstOrNull()?.let { repo.playable(sourceId, it) } else repo.playable(sourceId, item)
    } catch (_: SourceException) {
        null
    }

    suspend fun now(item: ItemRow): String? = if (item.type == ItemType.Live) repo.nowAndNext(sourceId, item.providerId).firstOrNull()?.title else null

    fun close() = db.close()
}
