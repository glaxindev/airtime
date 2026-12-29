package app.airtime.tv.screens

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airtime.database.CategoryRow
import app.airtime.database.ItemRow
import app.airtime.database.ProgressRow
import app.airtime.design.Button
import app.airtime.design.LocalFocusMemory
import app.airtime.design.Placeholder
import app.airtime.design.PosterCard
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Text
import app.airtime.design.Type
import app.airtime.library.Group
import app.airtime.model.ItemType
import app.airtime.tv.AppModel
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.SourceModel
import app.airtime.tv.missing
import kotlinx.coroutines.delay

/** Every movie or series, by category. The same pattern as Live, with posters. */
@Composable
fun BrowseScreen(app: AppModel, source: SourceModel, type: ItemType, start: Group) {
    val shelf = source.shelf(type)
    val categories by remember { source.categories(type) }.collectAsStateWithLifecycle(emptyList<CategoryRow>())
    val favourites by source.favourites.collectAsStateWithLifecycle()
    val total by produceState(shelf.items, shelf.stamp) { value = source.list(type, Group.All).count() }
    val groups = groupItems(type, categories, favourites.count { it.key.type == type }, total, 0).filter { it.group != Group.Recent }
    val progress by remember { app.db.user().progress(source.id) }.collectAsStateWithLifecycle(emptyList())
    var pointed by remember { mutableStateOf(start) }
    var group by remember { mutableStateOf(start) }
    LaunchedEffect(pointed) { if (pointed != group) { delay(110); group = pointed } }
    val door = remember { Doorway() }
    val grid = LocalFocusMemory.current.first
    val top = LocalTop.current
    // The list arrives a moment after the screen, so focus waits for it, unless the user has moved already.
    val presses = remember { app.presses }
    var landed by remember { mutableStateOf(false) }
    var seen by remember { mutableStateOf<ItemRow?>(null) }
    LaunchedEffect(top) { if (top) { app.backdrop.deep = true; seen?.let { app.picture = it.logo to it.name } } }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.offset(48.dp, 24.dp), Arrangement.spacedBy(12.dp)) {
            Text(groups.firstOrNull { it.group == group }?.name ?: "", style = Type.title, maxLines = 1)
        }
        Categories(groups, pointed, { pointed = it; door.waiting = false }, { group = pointed; door.waiting = true }, { app.groupMenu(source, type, it) }, Modifier.offset(48.dp, 84.dp).size(164.dp, 429.dp).then(if (door.empty) Modifier.focusRequester(grid) else Modifier))
        Box(Modifier.offset(212.dp, 70.dp).size(732.dp, 470.dp)) {
            key(group) { Posters(app, source, type, group, progress, grid, { if (door.waiting || !landed && app.presses == presses) it().also { ok -> if (ok) { landed = true; door.waiting = false } } else true }, door) { seen = it; app.picture = it.logo to it.name } }
        }
    }
}

@Composable
private fun Posters(app: AppModel, source: SourceModel, type: ItemType, group: Group, progress: List<ProgressRow>, grid: FocusRequester, land: (() -> Boolean) -> Boolean, door: Doorway, onSeen: (ItemRow) -> Unit) {
    val shelf = source.shelf(type)
    val pages = pagesOf({ source.list(type, group) }, group, shelf.stamp, 0)
    val state = rememberLazyGridState()
    val lines = remember { Lines() }
    var at by remember { mutableIntStateOf(0) }
    val done = remember(progress) { progress.filter { it.key.type == type }.groupBy { it.key.providerId } }
    LaunchedEffect(pages.itemCount > 0, door.waiting) {
        if (pages.itemCount > 0) repeat(600) { if (land { lines.focus(at) }) return@LaunchedEffect; withFrameNanos { } }
        else if (door.waiting) repeat(600) { if (!pages.arriving && land { try { grid.requestFocus() } catch (_: IllegalStateException) { false } }) return@LaunchedEffect; withFrameNanos { } }
    }
    if (pages.itemCount == 0) {
        val problem = shelf.problem
        when {
            shelf.waiting || shelf.loading -> Column(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(42.dp)) { repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { repeat(5) { Placeholder(Modifier.size(120.dp, 168.dp)) } } } }
            pages.arriving -> {}
            else -> Column(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(6.dp)) {
                Text(stringResource(if (problem != null && group != Group.Favourites) R.string.cannot_load else if (group == Group.Favourites) R.string.no_favourites else R.string.nothing_here), style = Type.row)
                Text(stringResource(if (problem != null && group != Group.Favourites) problemText(problem) else if (group == Group.Favourites) R.string.no_favourites_text else R.string.nothing_here_text), dim = true)
                if (group != Group.Favourites) Button(stringResource(R.string.try_again), { source.refresh(type) }, Modifier.padding(top = 10.dp), Pic.ic_refresh_cw, requester = grid) else door.Empty()
            }
        }
        return
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides with(LocalDensity.current) { remember { LookAhead(46.dp.toPx()) } }) {
        LazyVerticalGrid(
            GridCells.Fixed(5), Modifier.fillMaxSize().focusRequester(grid).focusProperties { onEnter = { lines.focus(at) } }.focusGroup(), state,
            contentPadding = PaddingValues(start = 16.dp, end = 32.dp, top = 14.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // A line keeps its place while its item arrives. With the item as its key it would be replaced then, and focus lost with it.
            items(pages.itemCount, { it }) { i ->
                val item = pages[i]
                if (item == null) Placeholder(Modifier.size(120.dp, 168.dp)) else {
                    val mine = done[item.providerId]
                    val open = mine?.maxByOrNull { it.updated }?.takeIf { !it.watched }
                    PosterCard(
                        item.name, item.logo, open?.let { it.seconds / it.length.coerceAtLeast(1).toFloat() }, watched = type == ItemType.Movie && mine?.all { it.watched } == true,
                        { app.openItem(source, item) }, missing = item.missing(), onHold = { app.itemMenu(source, item, { app.context.getString(it) }) }, onFocus = { at = i; onSeen(item) }, requester = lines.line(i),
                    )
                }
            }
        }
    }
}
