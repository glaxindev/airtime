package app.airtime.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import app.airtime.database.CategoryChoiceRow
import app.airtime.database.FavouriteRow
import app.airtime.database.ItemRow
import app.airtime.database.ProgressRow
import app.airtime.library.Group
import app.airtime.library.Started
import app.airtime.model.Details
import app.airtime.model.ItemType
import app.airtime.model.Problem
import app.airtime.model.Programme
import app.airtime.model.SourceException
import app.airtime.model.SourceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

private const val FRESH_MS = 12 * 60 * 60 * 1000L

/** One kind of item in the open source, and how its loading goes. */
@Stable
class Shelf(val type: ItemType) {
    var loading by mutableStateOf(false)
    /** Items saved so far. */
    var count by mutableIntStateOf(0)
    var problem by mutableStateOf<Problem?>(null)
    /** Null until the database answers. */
    var ready by mutableStateOf<Boolean?>(null)
    var items by mutableIntStateOf(0)
    var finished: Long? = null
    /** Changes when lists must be read again. */
    var stamp by mutableIntStateOf(0)
    val empty get() = ready == true && items == 0
    val waiting get() = ready != true && problem == null && count == 0
}

enum class RowKind { Favourites, Continue, OnNow, Recent, Categories }
class HomeItem(val item: ItemRow, val part: Float? = null, val progress: ProgressRow? = null)
class HomeRow(val kind: RowKind, val items: List<HomeItem>, val categories: List<app.airtime.database.CategoryRow> = emptyList())
class HomeContent(val hero: ItemRow?, val rows: List<HomeRow>)

/** The open source. Everything it runs stops when another source opens. */
@Stable
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SourceModel(val app: AppModel, val id: Long) {
    val scope: CoroutineScope = app.viewModelScope + SupervisorJob(app.viewModelScope.coroutineContext[Job])
    private val repo = app.repo
    private val dao = app.db.library()
    private val user = app.db.user()

    val row = app.db.sources().all().map { all -> all.firstOrNull { it.id == id } }.stateIn(scope, SharingStarted.Eagerly, null)
    val shelves = ItemType.entries.associateWith { Shelf(it) }
    fun shelf(type: ItemType) = shelves.getValue(type)
    private val jobs = HashMap<ItemType, Job>()

    val favourites = user.favourites(id).stateIn(scope, SharingStarted.Eagerly, emptyList())
    val newChannels = user.newCount(id, ItemType.Live).stateIn(scope, SharingStarted.Eagerly, 0)
    fun categories(type: ItemType) = dao.categories(id, type)
    fun list(type: ItemType, group: Group) = repo.list(id, type, group)

    var tab by mutableStateOf(Tab.Home)
    /** Home has taken focus once. */
    var landed = false
    val presses = app.presses
    /** What was searched last, kept while the source is open. */
    var query by mutableStateOf("")
    /** What each list page was showing, kept while the source is open. */
    val lastGroup = HashMap<ItemType, Group>()
    var lastChannel: String? = null

    init {
        shelves.values.forEach { s ->
            scope.launch {
                dao.current(id, s.type).collect { l ->
                    s.finished = l?.finished?.takeIf { l.ready }
                    s.items = l?.items ?: 0
                    s.ready = l?.ready == true
                    s.stamp++
                }
            }
            scope.launch { app.db.invalidationTracker.createFlow("category_choice", "hidden_item", "new_item", emitInitialState = false).collect { s.stamp++ } }
        }
        scope.launch {
            val source = app.db.sources().get(id) ?: return@launch
            lastGroup[ItemType.Live] = Group.read(source.lastCategory) ?: Group.All
            lastChannel = source.lastChannel
        }
    }

    /** Loads a kind the first time it is opened, and again when it is half a day old. The old list stays in use meanwhile. */
    fun need(type: ItemType) {
        scope.launch {
            val l = dao.current(id, type).first()
            if (l?.ready != true || System.currentTimeMillis() - (l.finished ?: 0) > FRESH_MS) refresh(type)
        }
    }

    fun refresh(type: ItemType) {
        // One playlist holds all three kinds, so it is only downloaded once.
        val single = row.value?.kind.let { it == SourceKind.M3u || it == SourceKind.Free }
        val types = if (single) ItemType.entries else listOf(type)
        if (types.any { jobs[it]?.isActive == true }) return
        val mine = types.map(::shelf)
        val job = scope.launch {
            mine.forEach { it.loading = true; it.problem = null; it.count = 0 }
            try {
                repo.refresh(id, type) { n ->
                    // The first rows show at once, even in a very long list.
                    if (mine[0].count == 0) mine.forEach { it.stamp++ }
                    mine.forEach { it.count = n }
                }
            } catch (e: SourceException) {
                mine.forEach { it.problem = e.problem }
            } finally {
                mine.forEach { it.loading = false }
            }
        }
        types.forEach { jobs[it] = job }
        if (!single && type == ItemType.Live) scope.launch { try { repo.checkAccount(id) } catch (_: SourceException) { } }
    }

    fun isFavourite(item: ItemRow, all: List<FavouriteRow> = favourites.value) = all.any { it.key.type == item.type && (it.key.providerId == item.providerId || it.cleanName == item.cleanName) }
    fun toggleFavourite(item: ItemRow) { scope.launch { repo.setFavourite(id, item, !isFavourite(item)) } }
    /** Takes a channel out of the New tray and into the lists. */
    fun accept(item: ItemRow) { scope.launch { user.accept(id, item.type, item.providerId) } }
    fun acceptAll() { scope.launch { user.acceptAll(id) } }
    fun hide(item: ItemRow) { scope.launch { repo.hide(id, item) } }
    fun remember(group: Group, channel: ItemRow?) {
        lastGroup[ItemType.Live] = group
        channel?.let { lastChannel = it.providerId }
        scope.launch { app.db.sources().remember(id, group.save(), lastChannel) }
    }

    fun choose(type: ItemType, category: String, change: (CategoryChoiceRow) -> CategoryChoiceRow) = scope.launch {
        user.chooseCategory(change(user.choice(id, type, category) ?: CategoryChoiceRow(id, type, category)))
    }

    /** Saves the order the user made. */
    fun order(type: ItemType, ids: List<String>) = scope.launch { repo.orderCategories(id, type, ids) }

    // Home and the Movies and Series pages

    private val changes: Flow<Any> = app.db.invalidationTracker.createFlow("library", "favourite", "progress", "recent", "category_choice", "hidden_item", "new_item")

    val home = changes.debounce(80).mapLatest { homeContent() }.stateIn(scope, SharingStarted.WhileSubscribed(60_000), null)
    private val pages = listOf(ItemType.Movie, ItemType.Series).associateWith { type -> changes.debounce(80).mapLatest { titles(type) }.stateIn(scope, SharingStarted.WhileSubscribed(60_000), null) }
    fun page(type: ItemType) = pages.getValue(type)

    private suspend fun newest() = (dao.recentlyAdded(id, ItemType.Movie, 14) + dao.recentlyAdded(id, ItemType.Series, 14)).sortedByDescending { it.added }.take(14)
    private fun lead(items: List<ItemRow>) = items.firstOrNull { it.logo != null } ?: items.firstOrNull()

    private suspend fun homeContent(): HomeContent {
        val channels = repo.favourites(id, ItemType.Live)
        val started = repo.continueWatching(id)
        val fresh = newest()
        // Channels the user knows first, then the start of the list.
        val recent = repo.list(id, ItemType.Live, Group.Recent).slice(0, 6)
        val onNow = (recent + dao.everything(id, ItemType.Live, 14, 0)).distinctBy { it.providerId }.filter { c -> channels.none { it.providerId == c.providerId } }.take(12)
        // Movies and Series open with their newest title, so Home passes over those two and has a picture of its own.
        val taken = listOf(ItemType.Movie, ItemType.Series).mapNotNull { lead(dao.recentlyAdded(id, it, 20))?.logo }
        val hero = fresh.firstOrNull { it.logo != null && it.logo !in taken } ?: lead(fresh) ?: channels.firstOrNull { it.libraryId >= 0 } ?: onNow.firstOrNull()
        return HomeContent(hero, rows(
            HomeRow(RowKind.Favourites, channels.map { HomeItem(it) }), HomeRow(RowKind.Continue, started.map(::part)),
            HomeRow(RowKind.OnNow, onNow.map { HomeItem(it) }), HomeRow(RowKind.Recent, fresh.map { HomeItem(it) }),
        ))
    }

    private suspend fun titles(type: ItemType): HomeContent {
        val fresh = dao.recentlyAdded(id, type, 20).ifEmpty { dao.everything(id, type, 20, 0) }
        val started = repo.continueWatching(id).filter { it.item.type == type }
        return HomeContent(lead(fresh), rows(
            HomeRow(RowKind.Recent, fresh.map { HomeItem(it) }), HomeRow(RowKind.Continue, started.map(::part)),
            HomeRow(RowKind.Favourites, repo.favourites(id, type).map { HomeItem(it) }), HomeRow(RowKind.Categories, emptyList(), dao.categories(id, type).first().filter { it.items > 0 }),
        ))
    }

    private fun rows(vararg rows: HomeRow) = rows.filter { it.items.isNotEmpty() || it.categories.isNotEmpty() }
    private fun part(s: Started) = HomeItem(s.item, s.progress.seconds / s.progress.length.coerceAtLeast(1).toFloat(), s.progress)

    private val details = HashMap<String, Details>()
    /** Plot and artwork for a movie or series, asked for once. */
    suspend fun detailsOf(item: ItemRow): Details? = when {
        item.type == ItemType.Live || item.missing() -> null
        else -> details[item.type.name + item.providerId] ?: try {
            (if (item.type == ItemType.Movie) repo.movie(id, item) else if (row.first { it != null }!!.kind == SourceKind.Xtream) repo.series(id, item).details else null)?.also { details[item.type.name + item.providerId] = it }
        } catch (_: SourceException) { null }
    }

    /** Now and next for a channel on screen. Asks after a short rest, so fast scrolling asks for nothing. */
    @Composable
    fun programmes(item: ItemRow?): List<Programme> {
        if (item == null || item.type != ItemType.Live || item.missing()) return emptyList()
        var list by remember(item.providerId) { mutableStateOf(repo.knownNow(id, item.providerId)) }
        LaunchedEffect(item.providerId) {
            if (row.first { it != null }?.kind != SourceKind.Xtream) return@LaunchedEffect
            while (true) {
                if (repo.knownNow(id, item.providerId) == null) { delay(300); list = repo.nowAndNext(id, item.providerId) }
                val end = list?.firstOrNull()?.end ?: (System.currentTimeMillis() / 1000 + 300)
                delay(((end - System.currentTimeMillis() / 1000) * 1000 + 1500).coerceAtLeast(5_000))
            }
        }
        return list.orEmpty()
    }

    fun close() = scope.cancel()
}

fun ItemRow.missing() = libraryId < 0

fun Programme.part(now: Long = System.currentTimeMillis() / 1000) = ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f)
