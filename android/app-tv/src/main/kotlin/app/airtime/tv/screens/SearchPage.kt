package app.airtime.tv.screens

import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.airtime.database.ItemRow
import app.airtime.design.ChannelCard
import app.airtime.design.Field
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Text
import app.airtime.design.TitleCard
import app.airtime.design.Type
import app.airtime.library.FixedList
import app.airtime.model.ItemType
import app.airtime.tv.AppModel
import app.airtime.tv.LocalClock
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.SourceModel
import app.airtime.tv.Watch
import app.airtime.tv.missing
import app.airtime.tv.part
import kotlinx.coroutines.delay

/** Searches channels, movies and series of the open source, while typing. */
@Composable
fun SearchPage(app: AppModel, source: SourceModel, page: FocusRequester) {
    var found by remember { mutableStateOf<List<ItemRow>?>(null) }
    val query = source.query
    val top = LocalTop.current
    LaunchedEffect(top) { if (top) { app.backdrop.deep = true; if (found.isNullOrEmpty()) app.picture = null to "Airtime" } }
    // Search covers everything, so the lists that were never opened are loaded now.
    LaunchedEffect(Unit) { delay(500); source.need(ItemType.Movie); source.need(ItemType.Series) }
    val stamps = ItemType.entries.sumOf { source.shelf(it).stamp }
    LaunchedEffect(query, stamps) { if (query.isBlank()) found = null else { delay(120); found = app.repo.search(source.id, query) } }
    val text = { id: Int -> app.context.getString(id) }
    val now = LocalClock.current

    Box(Modifier.fillMaxSize()) {
        Field(query, { source.query = it }, stringResource(R.string.search_hint), Modifier.offset(48.dp, 84.dp).width(560.dp), icon = Pic.ic_search, requester = page, action = ImeAction.Search)
        val list = found
        val loading = ItemType.entries.any { source.shelf(it).loading }
        Column(Modifier.offset(48.dp, 156.dp)) {
            when {
                list == null -> Text(stringResource(R.string.search_text), dim = true)
                list.isEmpty() -> { Text(stringResource(R.string.search_none, query), style = Type.row, maxLines = 1); Text(stringResource(if (loading) R.string.search_loading else R.string.search_none_text), Modifier.padding(top = 4.dp), dim = true) }
            }
        }
        if (list.isNullOrEmpty()) return@Box
        val rows = listOf(ItemType.Live to R.string.channels, ItemType.Movie to R.string.movies, ItemType.Series to R.string.series).map { (t, name) -> Triple(t, name, list.filter { it.type == t }) }.filter { it.third.isNotEmpty() }
        val density = LocalDensity.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides with(density) { remember { LookAhead(44.dp.toPx()) } }) {
            LazyColumn(Modifier.offset(y = 140.dp).fillMaxSize(), contentPadding = PaddingValues(top = 12.dp, bottom = 170.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(rows, { _, r -> r.first }) { _, (type, name, items) ->
                    Column {
                        Text(stringResource(name), Modifier.padding(start = 48.dp, bottom = 11.dp), Type.row)
                        LazyRow(Modifier.fillMaxWidth().focusRestorer(), contentPadding = PaddingValues(start = 48.dp, end = 48.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            itemsIndexed(items, { _, x -> x.providerId }) { i, item ->
                                val menu = { app.itemMenu(source, item, text) }
                                if (type == ItemType.Live) {
                                    val on = source.programmes(item).firstOrNull()
                                    ChannelCard(item.name, item.logo, on?.title, on?.part(now), { if (!item.missing()) app.play(Watch(source, item, FixedList(items), i, text(R.string.search))) }, onHold = menu, onFocus = { app.picture = null to item.name })
                                } else TitleCard(item.name, item.logo, null, { app.openItem(source, item) }, onHold = menu, onFocus = { app.picture = item.logo to item.name })
                            }
                        }
                    }
                }
            }
        }
    }
}
