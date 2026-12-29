package app.airtime.library

import app.airtime.database.AirtimeDatabase
import app.airtime.database.CategoryRow
import app.airtime.database.EpisodeRow
import app.airtime.database.ItemRow
import app.airtime.database.LibraryRow
import app.airtime.model.Category
import app.airtime.model.Episode
import app.airtime.model.Item
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.Problem
import app.airtime.model.SourceException
import app.airtime.model.cleanName
import app.airtime.model.hash
import app.airtime.model.hideLogin
import app.airtime.model.readM3u
import app.airtime.network.XtreamClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

private const val BATCH = 500

data class ImportCount(val items: Int, val skipped: Int)

/**
 * Fills a new version of a library while it downloads, then swaps it in. If anything fails, the old library stays as it was.
 */
class Importer(private val db: AirtimeDatabase, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = db.imports()

    /** Removes what an interrupted import left behind. Call once at start. */
    suspend fun cleanUp() = dao.unfinished().forEach { dao.clean(it) }

    suspend fun xtream(sourceId: Long, type: ItemType, client: XtreamClient, onProgress: (Int) -> Unit = {}): ImportCount {
        val categories = client.categories(type)
        return try {
            version(sourceId, type, categories, onProgress) { add -> client.items(type, null, add) }
        } catch (e: SourceException) {
            // Some servers fail on the full list but can send one category at a time.
            if (categories.isEmpty() || e.problem !in PARTIAL) throw e
            version(sourceId, type, categories, onProgress) { add -> categories.sumOf { client.items(type, it.id, add) } }
        }
    }

    /** One playlist fills up to three libraries. With [liveOnly] everything is a channel, also when its address ends like a film. [open] is called on a background thread. */
    suspend fun m3u(sourceId: Long, login: Login?, onProgress: (Int) -> Unit = {}, liveOnly: Boolean = false, download: suspend (read: (InputStream) -> Unit) -> Unit): Map<ItemType, ImportCount> {
        val writers = ItemType.entries.associateWith { Writer(sourceId, it) }
        return writing(writers.values.toList(), onProgress) { send ->
            var skipped = 0
            val shows = HashSet<String>()
            val groups = HashSet<Pair<ItemType, String>>()
            download { input ->
                skipped = readM3u(input.reader()) { entry ->
                    val e = if (liveOnly) entry.copy(type = ItemType.Live) else entry
                    val category = e.group ?: ""
                    if (groups.add(e.type to category)) send(Row(e.type, category = Category(category, category.ifEmpty { "Other" })))
                    val url = hideLogin(e.url, login)
                    if (e.type == ItemType.Series && e.episode != null) {
                        val show = hash(cleanName(e.name))
                        if (shows.add(show)) send(Row(e.type, item = Item(ItemType.Series, show, e.name, category, logo = e.logo)))
                        send(Row(e.type, episode = Episode(show, e.id, e.season!!, e.episode!!, "Episode ${e.episode}", url = url)))
                    } else {
                        send(Row(e.type, item = Item(e.type, e.id, e.name, category, e.number, e.logo, e.epgId, url = url, userAgent = e.userAgent, referrer = e.referrer)))
                    }
                }.skipped
            }
            skipped
        }.also { counts -> if (counts.values.all { it.items == 0 }) throw SourceException(Problem.Empty) }
    }

    private suspend fun version(sourceId: Long, type: ItemType, categories: List<Category>, onProgress: (Int) -> Unit, download: suspend (add: (Item) -> Unit) -> Int): ImportCount {
        val writer = Writer(sourceId, type)
        return writing(listOf(writer), onProgress) { send ->
            categories.forEach { send(Row(type, category = it)) }
            val known = categories.mapTo(HashSet()) { it.id }
            download { item ->
                if (known.add(item.categoryId)) send(Row(type, category = Category(item.categoryId, "Other")))
                send(Row(type, item = item))
            }
        }.getValue(type)
    }

    private class Row(val type: ItemType, val category: Category? = null, val item: Item? = null, val episode: Episode? = null)

    /** Reads and saves at the same time. The channel is small, so a slow device slows the download instead of filling its memory. */
    private suspend fun writing(writers: List<Writer>, onProgress: (Int) -> Unit, produce: suspend (send: (Row) -> Unit) -> Int): Map<ItemType, ImportCount> {
        val byType = writers.associateBy { it.type }
        try {
            writers.forEach { it.start() }
            var skipped = 0
            coroutineScope {
                val rows = Channel<List<Row>>(4)
                launch {
                    var batch = ArrayList<Row>(BATCH)
                    // The first rows go out quickly so the screen fills.
                    var size = 60
                    skipped = produce { row ->
                        batch.add(row)
                        if (batch.size >= size) {
                            rows.trySendBlocking(batch).getOrThrow()
                            batch = ArrayList(BATCH)
                            size = BATCH
                        }
                    }
                    rows.send(batch)
                    rows.close()
                }
                for (batch in rows) {
                    for ((type, part) in batch.groupBy { it.type }) byType.getValue(type).save(part)
                    onProgress(writers.sumOf { it.count })
                }
            }
            val old = db.write { writers.flatMap { dao.finish(it.library, it.count, skipped, now()) } }
            withContext(NonCancellable) { old.forEach { dao.clean(it) } }
            return writers.associate { it.type to ImportCount(it.count, skipped) }
        } catch (e: Throwable) {
            withContext(NonCancellable) { writers.forEach { it.discard() } }
            throw if (e is CancellationException && e.cause is SourceException) e.cause!! else e
        }
    }

    private inner class Writer(val sourceId: Long, val type: ItemType) {
        lateinit var library: LibraryRow
        var count = 0
        private var categories = 0

        suspend fun start() {
            val row = LibraryRow(sourceId = sourceId, type = type)
            library = row.copy(id = dao.start(row))
        }

        suspend fun save(rows: List<Row>) = withContext(Dispatchers.Default) {
            val newCategories = rows.mapNotNull { it.category }.map { CategoryRow(library.id, it, categories++) }
            val items = rows.mapNotNull { it.item }.map { ItemRow(library.id, count++, it, cleanName(it.name)) }
            val episodes = rows.mapNotNull { it.episode }.map { EpisodeRow(library.id, it) }
            db.write {
                if (newCategories.isNotEmpty()) dao.addCategories(newCategories)
                if (items.isNotEmpty()) dao.addItems(items)
                if (episodes.isNotEmpty()) dao.addEpisodes(episodes)
            }
        }

        suspend fun discard() { if (::library.isInitialized) dao.clean(library.id) }
    }

    private companion object {
        val PARTIAL = setOf(Problem.ServerError, Problem.TimedOut, Problem.Unreachable, Problem.NotThisKind, Problem.TooLarge)
    }
}
