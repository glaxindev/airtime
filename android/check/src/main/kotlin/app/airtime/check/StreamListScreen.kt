package app.airtime.check

import app.airtime.design.Airtime
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun StreamListScreen(
    streams: List<Stream>,
    current: Int,
    server: String,
    version: String,
    wide: Boolean,
    onFocus: (Int) -> Unit,
    onPlay: (Int) -> Unit,
    onServer: (String) -> Unit,
    onDiagnostics: () -> Unit,
    onLibrary: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        ServerScreen(server, wide, onSave = { onServer(it); editing = false }, onCancel = { editing = false })
        return
    }
    // Rows are a heading or a stream index.
    val rows = remember(streams) {
        buildList<Any> { streams.forEachIndexed { i, s -> if (i == 0 || streams[i - 1].group != s.group) add(s.group); add(i) } }
    }
    val start = remember { rows.indexOf(current) }
    val list = rememberLazyListState((start - 3).coerceAtLeast(0))
    val initial = remember { FocusRequester() }
    FocusOnOpen(initial)

    if (wide) {
        Row(Modifier.fillMaxSize().padding(horizontal = 48.dp)) {
            LazyColumn(Modifier.width(420.dp).fillMaxHeight(), list, PaddingValues(vertical = 27.dp, horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                streamRows(rows, streams, rows[start], initial, onFocus, onPlay)
            }
            Spacer(Modifier.width(56.dp))
            Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 27.dp)) {
                Title()
                Spacer(Modifier.weight(1f))
                val stream = streams[current]
                Text(stream.name, style = Airtime.type.headline, maxLines = 2)
                Spacer(Modifier.height(10.dp))
                Text("${stream.video}, ${stream.audio}", style = Airtime.type.body.copy(color = Airtime.colors.brandText))
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.proof_hint), style = Airtime.type.small)
                Spacer(Modifier.weight(1.2f))
                Actions(server, version, onEdit = { editing = true }, onDiagnostics, onLibrary)
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), list, PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Title() }
            item { Column(Modifier.padding(vertical = 12.dp)) { Actions(server, version, onEdit = { editing = true }, onDiagnostics, onLibrary) } }
            streamRows(rows, streams, rows[start], initial, onFocus, onPlay)
        }
    }
}

private fun LazyListScope.streamRows(rows: List<Any>, streams: List<Stream>, start: Any, initial: FocusRequester, onFocus: (Int) -> Unit, onPlay: (Int) -> Unit) {
    items(rows.size, key = { rows[it].toString() }) { position ->
        when (val row = rows[position]) {
            is String -> Text(row, Modifier.padding(top = if (position == 0) 0.dp else 14.dp, bottom = 2.dp), style = Airtime.type.small)
            is Int -> FocusRow(
                onClick = { onPlay(row) },
                modifier = Modifier.fillMaxWidth()
                    .then(if (row == start) Modifier.focusRequester(initial) else Modifier)
                    .onFocusChanged { if (it.isFocused) onFocus(row) },
            ) {
                Text(streams[row].name, Modifier.weight(1f), style = Airtime.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (streams[row].live) LiveMark()
            }
        }
    }
}

@Composable
private fun Title() = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Logo()
    Text(stringResource(R.string.proof_title), style = Airtime.type.title)
}

@Composable
private fun Actions(server: String, version: String, onEdit: () -> Unit, onDiagnostics: () -> Unit, onLibrary: () -> Unit) {
    val label = Airtime.type.small.copy(color = Airtime.colors.text)
    Text(stringResource(R.string.server) + "  " + server, style = Airtime.type.small)
    Spacer(Modifier.height(12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FocusRow(onClick = onLibrary, round = true) { Text(stringResource(R.string.library), style = label) }
        FocusRow(onClick = onEdit, round = true) { Text(stringResource(R.string.server_change), style = label) }
        // Hidden entry: a short press does nothing visible except explain itself.
        var hint by remember { mutableStateOf(false) }
        FocusRow(onClick = { hint = true }, onLongClick = onDiagnostics, round = true) {
            Text(if (hint) stringResource(R.string.version_hint) else stringResource(R.string.version, version), style = label)
        }
    }
}

@Composable
fun Logo() {
    Image(painterResource(app.airtime.design.R.drawable.airtime_tile), contentDescription = stringResource(R.string.logo), Modifier.size(36.dp))
}

@Composable
fun LiveMark() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).background(Airtime.colors.live, RoundedCornerShape(50)))
        Text(stringResource(R.string.live), style = Airtime.type.small.copy(color = Airtime.colors.text))
    }
}

@Composable
private fun ServerScreen(server: String, wide: Boolean, onSave: (String) -> Unit, onCancel: () -> Unit) {
    val text = rememberTextFieldState(server)
    val save = { onSave(text.text.toString().trim().trimEnd('/')) }
    val field = remember { FocusRequester() }
    FocusOnOpen(field)
    BackHandler(onBack = onCancel)
    Column(Modifier.padding(horizontal = if (wide) 48.dp else 16.dp, vertical = 27.dp).widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.server), style = Airtime.type.headline)
        Text(stringResource(R.string.server_help), style = Airtime.type.body.copy(color = Airtime.colors.textMuted))
        BasicTextField(
            text,
            Modifier.fillMaxWidth().leaveWithArrows().focusRequester(field).background(Airtime.colors.raised, RoundedCornerShape(12.dp)).padding(18.dp),
            lineLimits = TextFieldLineLimits.SingleLine, textStyle = Airtime.type.body, cursorBrush = SolidColor(Airtime.colors.brandText),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            onKeyboardAction = { save() },
        )
        FocusRow(onClick = save, selected = true, round = true) { Text(stringResource(R.string.save), style = Airtime.type.body) }
    }
}
