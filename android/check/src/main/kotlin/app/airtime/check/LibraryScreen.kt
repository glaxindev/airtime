package app.airtime.check

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.airtime.design.Airtime
import app.airtime.model.ItemType
import java.util.Locale

@Composable
fun LibraryScreen(check: LibraryCheck, wide: Boolean, free: Boolean, onImport: (Sample) -> Unit, onPlay: (Int) -> Unit) {
    val first = remember { FocusRequester() }
    FocusOnOpen(first)
    Column(
        Modifier.fillMaxSize().padding(horizontal = if (wide) 48.dp else 16.dp).padding(top = if (wide) 27.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.library), style = Airtime.type.title)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Sample.entries.filter { it != Sample.Free || free }.forEach { s ->
                FocusRow(onClick = { onImport(s) }, modifier = if (s == Sample.Small) Modifier.focusRequester(first) else Modifier, selected = check.sample == s, round = true) {
                    Text(stringResource(s.label), style = Airtime.type.small.copy(color = if (check.sample == s) Airtime.colors.onBrand else Airtime.colors.text))
                }
            }
        }
        Text(status(check), style = Airtime.type.small)
        if (check.items.isEmpty() && check.query.isEmpty()) return@Column
        SearchField(check)
        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LazyColumn(Modifier.width(280.dp).fillMaxHeight(), contentPadding = PaddingValues(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(check.categories, key = { it.id }) { Category(check, it.id, it.name, Modifier.fillMaxWidth()) }
                }
                Items(check, onPlay)
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(check.categories, key = { it.id }) { Category(check, it.id, it.name, Modifier) }
            }
            Items(check, onPlay)
        }
    }
}

@Composable
private fun status(check: LibraryCheck): String {
    val done = check.done
    fun seconds(ms: Long) = String.format(Locale.getDefault(), "%.1f", ms / 1000.0)
    check.searchMs?.let { return stringResource(R.string.search_done, check.items.size, it) }
    return when {
        check.problem != null -> stringResource(R.string.import_failed, check.problem!!)
        done != null -> stringResource(R.string.import_done, done.items, seconds(done.totalMs), seconds(done.firstMs), done.skipped)
        check.sample != null -> stringResource(R.string.importing, check.saved)
        else -> stringResource(R.string.library_hint)
    }
}

@Composable
private fun Category(check: LibraryCheck, id: String, name: String, modifier: Modifier) {
    val selected = check.chosen == id && check.query.isEmpty()
    FocusRow(onClick = { check.choose(id) }, modifier = modifier, selected = selected) {
        Text(name, style = Airtime.type.body.copy(color = if (selected) Airtime.colors.onBrand else Airtime.colors.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Items(check: LibraryCheck, onPlay: (Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 27.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(check.items, key = { _, it -> it.rowId }) { index, item ->
            if (index == check.items.size - 20) LaunchedEffect(check.items.size) { check.more() }
            FocusRow(onClick = { onPlay(index) }, modifier = Modifier.fillMaxWidth()) {
                if (item.type == ItemType.Live && item.number != null) Text(item.number.toString(), Modifier.width(52.dp), style = Airtime.type.small)
                Text(item.name, style = Airtime.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SearchField(check: LibraryCheck) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        check.query, check::search,
        Modifier.fillMaxWidth().leaveWithArrows().onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(3.dp, Airtime.colors.focus, shape) else Modifier)
            .background(Airtime.colors.raised, shape).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        singleLine = true, textStyle = Airtime.type.body, cursorBrush = SolidColor(Airtime.colors.brandText),
        decorationBox = { field -> if (check.query.isEmpty()) Text(stringResource(R.string.search), style = Airtime.type.body.copy(color = Airtime.colors.textMuted)); field() },
    )
}
