package app.airtime.tv.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airtime.database.ItemRow
import app.airtime.design.AppBar
import app.airtime.design.ArtCard
import app.airtime.design.Badge
import app.airtime.design.Button
import app.airtime.design.ChannelArt
import app.airtime.design.ChannelCard
import app.airtime.design.EaseOut
import app.airtime.design.EmptyState
import app.airtime.design.LiveDot
import app.airtime.design.LocalCalm
import app.airtime.design.LocalFocusMemory
import app.airtime.design.NavTab
import app.airtime.design.Placeholder
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Text
import app.airtime.design.TitleCard
import app.airtime.design.fade
import app.airtime.design.Type
import app.airtime.library.FixedList
import app.airtime.library.Group
import app.airtime.model.Details
import app.airtime.model.ItemType
import app.airtime.model.SourceException
import app.airtime.tv.AppModel
import app.airtime.tv.HomeContent
import app.airtime.tv.HomeItem
import app.airtime.tv.HomeRow
import app.airtime.tv.LocalClock
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.RowKind
import app.airtime.tv.Screen
import app.airtime.tv.SourceModel
import app.airtime.tv.Tab
import app.airtime.tv.Watch
import app.airtime.tv.missing
import app.airtime.tv.part
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MainScreen(app: AppModel, source: SourceModel) {
    LaunchedEffect(source) { source.need(ItemType.Live) }
    val tabs = Tab.entries.filter { !(it == Tab.Movies && source.shelf(ItemType.Movie).empty) && !(it == Tab.Series && source.shelf(ItemType.Series).empty) }
    val names = tabs.map { NavTab(stringResource(it.title), if (it == Tab.Search) Pic.ic_search else null) }
    // The bar follows the remote at once. The page follows when it rests, so passing over a tab stays cheap.
    var pointed by remember { mutableStateOf(source.tab) }
    LaunchedEffect(pointed) { if (pointed != source.tab) { delay(130); source.tab = pointed } }
    // One for each page, so focus never enters the page that is about to go.
    val page = remember(source.tab) { FocusRequester() }
    /** Whether the page holds focus. Asking for focus is not enough while its list is still empty. */
    var inside by remember(source.tab) { mutableStateOf(false) }
    fun enter(): Boolean = try { page.requestFocus(); inside } catch (_: IllegalStateException) { false }
    // Down was pressed before the page of this tab was there, so focus goes in as soon as it is.
    var entering by remember { mutableStateOf(false) }
    LaunchedEffect(entering, source.tab) {
        if (!entering) return@LaunchedEffect
        val presses = app.presses
        repeat(1800) { withFrameNanos { }; if (app.presses != presses || enter()) { entering = false; return@LaunchedEffect } }
        entering = false
    }
    val calm = LocalCalm.current
    Box(Modifier.fillMaxSize()) {
        key(source.tab) {
            val shown = remember { Animatable(0f) }
            LaunchedEffect(Unit) { shown.animateTo(1f, tween(if (calm) 100 else 350, easing = EaseOut)) }
            Box(
                Modifier.fillMaxSize().fade { shown.value }.graphicsLayer { if (!calm) translationY = (1f - shown.value) * 10.dp.toPx() }
                    .onFocusChanged { inside = it.hasFocus }
                    .focusProperties { onEnter = { if (requestedFocusDirection == FocusDirection.Down && !inside) page.requestFocus() } }.focusGroup(),
            ) {
                when (source.tab) {
                    Tab.Home -> { val home by source.home.collectAsStateWithLifecycle(); RowsPage(app, source, home, null, page) }
                    Tab.Movies -> TitlesPage(app, source, ItemType.Movie, page)
                    Tab.Series -> TitlesPage(app, source, ItemType.Series, page)
                    Tab.Live -> LivePage(app, source, page)
                    Tab.Search -> SearchPage(app, source, page)
                }
            }
        }
        AppBar(
            names, tabs.indexOf(pointed).coerceAtLeast(0), { pointed = tabs[it] }, stringResource(R.string.sources), stringResource(R.string.settings),
            app::openSources, { app.open(Screen.Settings) }, Modifier.padding(start = 48.dp, end = 48.dp, top = 23.dp), onDown = { if (pointed != source.tab) { source.tab = pointed; entering = true } else if (!enter()) entering = true },
            first = LocalFocusMemory.current.first,
        )
    }
}

private val Tab.title get() = when (this) { Tab.Home -> R.string.home; Tab.Live -> R.string.live; Tab.Movies -> R.string.movies; Tab.Series -> R.string.series; Tab.Search -> R.string.search }

@Composable
private fun TitlesPage(app: AppModel, source: SourceModel, type: ItemType, page: FocusRequester) {
    LaunchedEffect(type) { delay(300); source.need(type) }
    val content by source.page(type).collectAsStateWithLifecycle()
    RowsPage(app, source, content, type, page)
}

/** Keeps the focused card in the fourth place, so the row moves under a steady focus. */
private class SteadyFocus(private val place: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - place
}

private const val FIRST_ROW = 346
private const val ROW = 168
private const val ACTIVE = 118

/** The page's own picture, for when its large item has none. */
private fun pageOf(type: ItemType?) = when (type) { ItemType.Movie -> "Movies"; ItemType.Series -> "Series"; else -> "Home" }

/** Home, Movies and Series: one large item, then calm rows. [type] is null on Home. */
@Composable
private fun RowsPage(app: AppModel, source: SourceModel, content: HomeContent?, type: ItemType?, page: FocusRequester) {
    val shelf = source.shelf(type ?: ItemType.Live)
    if (content == null || content.hero == null) return Waiting(app, source, type, shelf.problem != null, page)
    /** -1 is the large item. */
    var active by remember { mutableIntStateOf(-1) }
    val hero = content.hero
    val details by produceState<Details?>(null, hero.providerId) { value = source.detailsOf(hero) }
    val top = LocalTop.current
    LaunchedEffect(top, active, details, hero) {
        if (!top) return@LaunchedEffect
        app.backdrop.deep = active >= 0
        if (active < 0) app.picture = details?.backdrop to pageOf(type) // A poster or logo is too narrow for a whole page.
    }
    // The first visit starts on the Play button. Later visits keep their place.
    LaunchedEffect(Unit) { if (type == null && !source.landed) { source.landed = true; if (app.presses == source.presses) repeat(90) { withFrameNanos { }; if (try { page.requestFocus() } catch (_: IllegalStateException) { false }) return@LaunchedEffect } } }
    val calm = LocalCalm.current
    val move = if (calm) snap<Float>() else tween(550, easing = EaseOut)
    val density = LocalDensity.current
    val shift by animateFloatAsState(if (active < 0) 0f else (FIRST_ROW + active * ROW - ACTIVE) * density.density, move, label = "rows")
    val open by animateFloatAsState(if (active < 0) 1f else 0f, if (calm) snap() else tween(350), label = "hero")
    // Rows slide under the large item, so what is above or below is told by order and not by place on the screen.
    val rows = remember(content.rows.size) { List(content.rows.size) { FocusRequester() } }
    val steady = remember(density) { SteadyFocus(with(density) { 588.dp.toPx() }) }

    Hero(
        app, source, hero, details, type, page,
        Modifier.offset(48.dp, 84.dp).height(250.dp).fade { open }.graphicsLayer { translationY = -(1f - open) * 26.dp.toPx() }.onFocusChanged { if (it.hasFocus) active = -1 }
            .focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Down) rows.firstOrNull()?.requestFocus() ?: cancelFocusChange() } }.focusGroup(),
    )
    CompositionLocalProvider(LocalBringIntoViewSpec provides steady) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = -shift }) {
            content.rows.forEachIndexed { i, row ->
                key(row.kind) {
                    val seen by animateFloatAsState(if (active < 0) { if (i == 0) 1f else .78f } else if (i < active) 0f else if (i == active) 1f else .78f, if (calm) snap() else tween(400), label = "row")
                    // Rows far below are not built until they come near.
                    val leave = Modifier.focusProperties {
                        onExit = {
                            if (requestedFocusDirection == FocusDirection.Up) (if (i == 0) page else rows[i - 1]).requestFocus()
                            if (requestedFocusDirection == FocusDirection.Down) rows.getOrNull(i + 1)?.requestFocus() ?: cancelFocusChange()
                        }
                    }
                    if (i <= active + 2 || active < 0 && i < 2) ShelfRow(app, source, row, type, i == active, { active = i }, rows[i], Modifier.offset(y = (FIRST_ROW + i * ROW).dp).fade { seen }.then(leave).focusGroup())
                }
            }
        }
    }
}

@Composable
private fun Hero(app: AppModel, source: SourceModel, item: ItemRow, details: Details?, type: ItemType?, first: FocusRequester, modifier: Modifier) {
    val favourites by source.favourites.collectAsStateWithLifecycle()
    val favourite = source.isFavourite(item, favourites)
    val programmes = source.programmes(item)
    val now = programmes.firstOrNull()
    // It stands on its buttons, so they keep their place however long the title is.
    Column(modifier.width(440.dp), Arrangement.Bottom) {
        key(item.providerId) {
            Rise(0) { Text(now?.title ?: item.name, Modifier.width(420.dp), if ((now?.title ?: item.name).length > 24) Type.hero.copy(fontSize = Type.player.fontSize * 1.1f, lineHeight = Type.player.lineHeight * 1.1f) else Type.hero, maxLines = 2) }
            Rise(1) {
                Row(Modifier.padding(vertical = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                    if (item.type == ItemType.Live) {
                        LiveDot()
                        Text(if (now == null) stringResource(R.string.live) else item.name + ", " + stringResource(R.string.from_to, clock(now.start), clock(now.end)), style = Type.caption)
                    } else {
                        val kind = stringResource(if (item.type == ItemType.Movie) R.string.movie else R.string.series)
                        Text(listOfNotNull(details?.genre?.substringBefore(',')?.trim() ?: kind, details?.released?.take(4)?.takeIf { it.all(Char::isDigit) && it.length == 4 }, details?.seconds?.takeIf { it >= 60 }?.let { length(it) }).joinToString(", "), style = Type.caption)
                        (details?.rating ?: item.rating)?.takeIf { it > 0 }?.let { Badge("%.1f".format(it)) }
                    }
                }
            }
            Rise(2) { Box(Modifier.height(38.dp).width(350.dp)) { (now?.description?.ifBlank { null } ?: details?.plot)?.let { Text(it, maxLines = 2) } } }
        }
        Row(Modifier.padding(top = 17.dp), Arrangement.spacedBy(14.dp)) {
            Button(stringResource(R.string.play), { app.openItem(source, item, playNow = true) }, icon = Pic.ic_play, requester = first)
            Button(stringResource(if (favourite) R.string.in_favourites else R.string.favourite), { source.toggleFavourite(item) }, icon = if (favourite) Pic.ic_check else Pic.ic_plus)
            if (type != null) Button(stringResource(if (type == ItemType.Movie) R.string.all_movies else R.string.all_series), { app.open(Screen.Browse(type, Group.All)) }, icon = Pic.ic_list)
        }
    }
}

@Composable
fun length(seconds: Int): String = (seconds / 60).let { m -> if (m >= 60) stringResource(R.string.hours_minutes, m / 60, m % 60) else stringResource(R.string.minutes, m) }

/** New text rises into place, line after line. */
@Composable
fun Rise(order: Int, content: @Composable () -> Unit) {
    val calm = LocalCalm.current
    val shown = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(550, order * 50, EaseOut)) }
    Box(Modifier.fade { shown.value }.graphicsLayer { translationY = (1f - shown.value) * 12.dp.toPx() }) { content() }
}

@Composable
private fun ShelfRow(app: AppModel, source: SourceModel, row: HomeRow, type: ItemType?, active: Boolean, onActive: () -> Unit, focus: FocusRequester, modifier: Modifier) {
    val text = { id: Int -> app.context.getString(id) }
    val now = LocalClock.current
    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(when (row.kind) {
                RowKind.Favourites -> if (type == null) R.string.favourite_channels else R.string.favourites
                RowKind.Continue -> R.string.continue_watching
                RowKind.OnNow -> R.string.on_now
                RowKind.Recent -> R.string.recently_added
                RowKind.Categories -> R.string.categories
            }), Modifier.padding(start = 48.dp, bottom = 11.dp).fade { if (active) 1f else .86f }, Type.row,
        )
        LazyRow(
            Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { if (it.hasFocus) onActive() }.focusRestorer(), contentPadding = PaddingValues(start = 48.dp, end = 48.dp, bottom = 30.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (row.categories.isNotEmpty()) items(row.categories, { it.id }) { c ->
                ArtCard({ app.open(Screen.Browse(type!!, Group.Category(c.id))) }, label = c.name, onFocus = { app.picture = null to c.name }) { ChannelArt(c.name, null, Modifier.fillMaxSize()) }
            }
            itemsIndexed(row.items, key = { _, h -> h.item.type.name + h.item.providerId }) { i, h ->
                val item = h.item
                val menu = { app.itemMenu(source, item, text) }
                if (item.type == ItemType.Live) {
                    val on = source.programmes(item).firstOrNull()
                    ChannelCard(item.name, item.logo, on?.title, on?.part(now), { if (!item.missing()) app.play(Watch(source, item, FixedList(row.items.map { it.item }), i, listName(row.kind, text))) }, missing = item.missing(), onHold = menu, onFocus = { app.picture = null to item.name })
                } else {
                    TitleCard(item.name, item.logo, h.part, { app.openItem(source, item, playNow = row.kind == RowKind.Continue, h) }, onHold = menu, onFocus = { app.picture = item.logo to item.name })
                }
            }
        }
    }
}

private fun listName(kind: RowKind, text: (Int) -> String) = text(if (kind == RowKind.Favourites) R.string.favourites else R.string.on_now)

/** Opens a title's page, or with [playNow] starts it where it was left. */
fun AppModel.openItem(source: SourceModel, item: ItemRow, playNow: Boolean = false, home: HomeItem? = null) {
    if (item.missing()) return
    if (item.type == ItemType.Live) return play(Watch(source, item, FixedList(listOf(item)), 0))
    if (!playNow) return open(Screen.Details(item))
    source.scope.launch {
        val done = home?.progress ?: db.user().latest(source.id, item.type, item.providerId)
        if (item.type == ItemType.Movie) return@launch play(Watch(source, item, startSeconds = done?.takeIf { !it.watched }?.seconds ?: 0))
        val episodes = try { repo.series(source.id, item).episodes } catch (_: SourceException) { emptyList() }
        val at = episodes.firstOrNull { it.id == done?.episodeId } ?: episodes.firstOrNull() ?: return@launch open(Screen.Details(item))
        play(Watch(source, item, episodes = episodes, firstEpisode = at, startSeconds = done?.takeIf { !it.watched && it.episodeId == at.id }?.seconds?.takeIf { it > 10 } ?: 0))
    }
}

/** The page before its content arrives: the same layout in quiet shapes, or the reason why nothing comes. */
@Composable
private fun Waiting(app: AppModel, source: SourceModel, type: ItemType?, failed: Boolean, page: FocusRequester) {
    val shelf = source.shelf(type ?: ItemType.Live)
    val problem = shelf.problem
    LaunchedEffect(Unit) { app.backdrop.deep = false; app.picture = null to pageOf(type) }
    Box(Modifier.fillMaxSize()) {
        when {
            failed && problem != null -> EmptyState(stringResource(R.string.cannot_load), stringResource(problemText(problem)), Modifier.align(Alignment.Center)) { Button(stringResource(R.string.try_again), { source.refresh(type ?: ItemType.Live) }, icon = Pic.ic_refresh_cw, requester = page) }
            shelf.empty && !shelf.loading -> EmptyState(stringResource(R.string.nothing_here), stringResource(R.string.nothing_here_text), Modifier.align(Alignment.Center)) { Button(stringResource(R.string.try_again), { source.refresh(type ?: ItemType.Live) }, icon = Pic.ic_refresh_cw, requester = page) }
            else -> {
                Placeholder(Modifier.offset(48.dp, 158.dp).size(330.dp, 44.dp), 10.dp)
                Placeholder(Modifier.offset(48.dp, 218.dp).size(180.dp, 14.dp), 7.dp)
                Placeholder(Modifier.offset(48.dp, 244.dp).size(300.dp, 14.dp), 7.dp)
                Row(Modifier.offset(48.dp, 379.dp), Arrangement.spacedBy(20.dp)) { repeat(6) { Placeholder(Modifier.size(160.dp, 90.dp)) } }
                if (shelf.count > 0) Text(stringResource(R.string.loaded, shelf.count), Modifier.offset(48.dp, 274.dp), Type.caption, dim = true)
            }
        }
    }
}
