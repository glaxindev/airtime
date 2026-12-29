package app.airtime.tv.screens

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.focusGroup
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import app.airtime.database.CategoryRow
import app.airtime.database.ItemRow
import app.airtime.design.Item
import app.airtime.design.Radius
import app.airtime.design.Text
import app.airtime.design.Type
import app.airtime.design.glass
import app.airtime.library.Group
import app.airtime.library.ItemList
import app.airtime.library.ItemPages
import app.airtime.model.ItemType
import app.airtime.tv.R

class GroupItem(val group: Group, val name: String, val count: Int?)

@Composable
fun groupItems(type: ItemType, categories: List<CategoryRow>, favourites: Int, total: Int, new: Int): List<GroupItem> = buildList {
    add(GroupItem(Group.Favourites, stringResource(R.string.favourites), favourites))
    add(GroupItem(Group.Recent, stringResource(R.string.recent), null))
    add(GroupItem(Group.All, stringResource(when (type) { ItemType.Live -> R.string.all_channels; ItemType.Movie -> R.string.all_movies; ItemType.Series -> R.string.all_series }), total))
    if (new > 0) add(GroupItem(Group.New, stringResource(R.string.new_channels), new))
    categories.forEach { add(GroupItem(Group.Category(it.id), it.name, it.items)) }
}

/** Keeps one more line in view above and below the focused one, so the user sees what comes next. */
class LookAhead(private val margin: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
        offset < margin -> offset - margin
        offset + size > containerSize - margin -> offset + size - containerSize + margin
        else -> 0f
    }
}

/**
 * Lets focus into a list that is still being replaced. The list on screen may belong to the category before, so focus waits on the
 * category until the right one is there, and then goes in.
 */
class Doorway {
    var waiting by mutableStateOf(false)
    /** The chosen category has nothing to focus. The category list then takes the focus meant for its items, or the page could not be entered. */
    var empty by mutableStateOf(false)

    @Composable
    fun Empty() = DisposableEffect(Unit) { empty = true; onDispose { empty = false } }
}


/** Requesters for the lines now on screen, so focus can be sent to one of them. */
class Lines {
    val all = HashMap<Int, FocusRequester>()
    fun focus(index: Int): Boolean {
        val target = all[index] ?: all.minByOrNull { kotlin.math.abs(it.key - index) }?.value ?: return false
        return try { target.requestFocus() } catch (_: IllegalStateException) { false }
    }
}

@Composable
fun Lines.line(index: Int): FocusRequester {
    val requester = remember { FocusRequester() }
    DisposableEffect(index) { all[index] = requester; onDispose { if (all[index] === requester) all.remove(index) } }
    return requester
}

/** The category list. Moving through it changes the page at once. */
@Composable
fun Categories(items: List<GroupItem>, selected: Group, onSelect: (Group) -> Unit, onEnter: () -> Unit, onHold: (GroupItem) -> Unit, modifier: Modifier = Modifier) {
    val lines = remember { Lines() }
    val at = items.indexOfFirst { it.group == selected }.coerceAtLeast(0)
    val state = rememberLazyListState(maxOf(0, at - 4))
    CompositionLocalProvider(LocalBringIntoViewSpec provides with(LocalDensity.current) { remember { LookAhead(54.dp.toPx()) } }) {
        LazyColumn(
            modifier.glass(Radius.panel).onPreviewKeyEvent { if (it.key == Key.DirectionRight) { if (it.type == KeyEventType.KeyDown) onEnter(); true } else false }.focusProperties { this.onEnter = { lines.focus(at) } }.focusGroup(), state,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        ) {
            itemsIndexed(items, { _, g -> g.group.save() }) { i, g ->
                Item(onEnter, selected = g.group == selected, onFocus = { onSelect(g.group) }, onHold = { onHold(g) }, requester = lines.line(i)) {
                    Text(g.name, Modifier.weight(1f), Type.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), maxLines = 1)
                    g.count?.let { Text("$it", style = Type.digits, dim = true) }
                }
            }
        }
    }
}

/** Still being read from the database, so it is not known yet whether the list is empty. */
val LazyPagingItems<*>.arriving get() = itemCount == 0 && loadState.refresh is LoadState.Loading

/** Loads the visible part of a list. When the library changes, it is read again and the place is kept. */
@Composable
fun pagesOf(list: () -> ItemList, group: Group, stamp: Int, start: Int): LazyPagingItems<ItemRow> {
    val holder = remember(group) { object { var pages: ItemPages? = null; var seen = stamp } }
    LaunchedEffect(stamp) { if (holder.seen != stamp) { holder.seen = stamp; holder.pages?.invalidate() } }
    return remember(group) {
        Pager(PagingConfig(40, 40, true, 80, 400, 200), initialKey = maxOf(0, start - 20)) { ItemPages(list()).also { holder.pages = it } }.flow
    }.collectAsLazyPagingItems()
}
