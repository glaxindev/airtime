package app.airtime.tv.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airtime.database.SourceRow
import app.airtime.design.Icon
import app.airtime.design.IconButton
import app.airtime.design.Item
import app.airtime.design.LocalFocusMemory
import app.airtime.design.LocalInk
import app.airtime.design.PressState
import app.airtime.design.Pill
import app.airtime.design.R as DesignR
import app.airtime.design.R.drawable as Pic
import app.airtime.design.SourceTile
import app.airtime.design.Switch
import app.airtime.design.Text
import app.airtime.design.Tone
import app.airtime.design.Type
import app.airtime.model.Problem
import app.airtime.model.SourceKind
import app.airtime.tv.AppModel
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.Screen
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope

@Composable
fun SourcesScreen(app: AppModel) {
    val sources by app.sources.collectAsStateWithLifecycle()
    val choices by app.choices.collectAsStateWithLifecycle()
    val memory = LocalFocusMemory.current
    val top = LocalTop.current
    LaunchedEffect(top) { if (top) { app.backdrop.deep = false; app.picture = null to "Sources" } }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 23.dp), Arrangement.SpaceBetween) {
            Image(painterResource(Pic.airtime_mark), stringResource(DesignR.string.airtime), Modifier.size(39.5.dp, 36.dp))
            IconButton(Pic.ic_settings, stringResource(R.string.settings), { app.open(Screen.Settings) })
        }
        Column(Modifier.padding(top = 118.dp)) {
            Text(stringResource(R.string.sources), Modifier.padding(start = 48.dp), Type.hero)
            Text(stringResource(R.string.sources_text), Modifier.padding(start = 48.dp, top = 6.dp), dim = true)
            val list = sources ?: return@Column
            // Focus starts on the source that was used last.
            val start = list.indexOfFirst { it.id == choices?.lastSource }.coerceAtLeast(0)
            val ways = remember { app.ways() }
            val row = rememberLazyListState(maxOf(0, start - 1))
            LaunchedEffect(start) { if (!top) row.scrollToItem(maxOf(0, start - 1)) }
            LazyRow(state = row, modifier = Modifier.padding(top = 26.dp).fillMaxWidth().focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }.focusGroup(), contentPadding = PaddingValues(horizontal = 48.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                itemsIndexed(list, key = { _, s -> s.id }) { i, source ->
                    SourceCard(source, Modifier.animateItem(), if (i == start) memory.first else remember { FocusRequester() }, onHold = { app.sourceMenu(source) }) { app.launchSource(source.id) }
                }
                itemsIndexed(ways, key = { _, w -> w.name }) { i, w ->
                    AddCard(w, if (list.isEmpty() && i == 0) memory.first else remember { FocusRequester() }) { app.open(if (w == Way.Phone) Screen.Phone else Screen.AddSource(way = w)) }
                }
            }
        }
        Item(
            { app.viewModelScope.launch { app.settings.setAutoLaunch(choices?.autoLaunch != true) } }, Modifier.align(Alignment.BottomStart).padding(start = 36.dp, bottom = 32.dp).width(372.dp),
            role = androidx.compose.ui.semantics.Role.Switch, status = stringResource(if (choices?.autoLaunch == true) R.string.on else R.string.off),
        ) {
            Text(stringResource(R.string.auto_launch), Modifier.weight(1f))
            Switch(choices?.autoLaunch == true)
        }
        Text(stringResource(R.string.hold_hint), Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 43.dp), Type.caption, dim = true)
    }
}

@Composable
private fun SourceCard(source: SourceRow, modifier: Modifier, requester: FocusRequester, onHold: () -> Unit, onLaunch: () -> Unit) {
    val problem = source.problem?.let { p -> Problem.entries.firstOrNull { it.name == p } }
    SourceTile(onLaunch, modifier, onHold, requester) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(when (source.kind) { SourceKind.Xtream -> Pic.ic_tv; SourceKind.M3u -> Pic.ic_list; SourceKind.Free -> Pic.ic_inbox }, size = 15.dp)
            Text(stringResource(when (source.kind) { SourceKind.Xtream -> R.string.kind_xtream; SourceKind.M3u -> R.string.kind_playlist; SourceKind.Free -> R.string.kind_free }), style = Type.caption, dim = true, maxLines = 1)
        }
        Text(source.name, Modifier.padding(top = 5.dp, bottom = 4.dp), Type.title.copy(fontSize = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = androidx.compose.ui.unit.TextUnit(26f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 2)
        val lines = buildList {
            source.expires?.let { add(stringResource(R.string.expires, day(it))) } ?: if (source.kind == SourceKind.Xtream && source.status != null) add(stringResource(R.string.never_expires)) else Unit
            source.maxConnections?.takeIf { it > 0 }?.let { add(androidx.compose.ui.res.pluralStringResource(R.plurals.connections, it, it)) }
            if (source.kind == SourceKind.Free) add(stringResource(R.string.free_text))
        }
        lines.forEach { Text(it, style = Type.caption, dim = true, maxLines = 2) }
        Spacer(Modifier.weight(1f))
        if (problem != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Pic.ic_triangle_alert, Modifier.padding(top = 1.dp), 14.dp, if (LocalInk.current) null else Tone.warn)
            Text(stringResource(problemText(problem)), style = Type.caption, color = if (LocalInk.current) null else Tone.warn, maxLines = 2)
        } else if (source.address.startsWith("http:")) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Pic.ic_lock_open, size = 13.dp)
            Text(stringResource(R.string.not_encrypted), style = Type.caption, dim = true)
        }
        Row(Modifier.fillMaxWidth().padding(top = 9.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(source.lastRefresh?.let { stringResource(R.string.updated, ago(it)) } ?: stringResource(R.string.never_updated), Modifier.weight(1f), Type.small, dim = true, maxLines = 1)
            LaunchLabel()
        }
    }
}

@Composable
private fun LaunchLabel() = Pill(stringResource(R.string.launch), Pic.ic_play)

@Composable
private fun AddCard(way: Way, requester: FocusRequester, onClick: () -> Unit) = SourceTile(onClick, requester = requester, width = 201.dp) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Icon(way.icon, size = 26.dp); Icon(Pic.ic_plus, size = 16.dp) }
    Spacer(Modifier.weight(1f))
    Text(stringResource(way.title), style = Type.row)
    Text(stringResource(way.text), Modifier.padding(top = 3.dp), Type.caption, dim = true, maxLines = 3)
}

/** What can be done with a source, behind hold OK. */
fun AppModel.sourceMenu(source: SourceRow) {
    val text = { id: Int -> context.getString(id) }
    sheet(source.name) {
        SheetItem(text(R.string.launch), Pic.ic_play, first = true) { closeSheet(); launchSource(source.id) }
        if (source.kind != SourceKind.Free) SheetItem(text(R.string.edit), Pic.ic_pencil) { closeSheet(); open(Screen.AddSource(source)) }
        SheetItem(text(R.string.remove), Pic.ic_trash_2) {
            closeSheet()
            confirm(context.getString(R.string.remove_question, source.name), text(R.string.remove_text), text(R.string.remove), text(R.string.keep), Pic.ic_trash_2) { removeSource(source) }
        }
    }
}
