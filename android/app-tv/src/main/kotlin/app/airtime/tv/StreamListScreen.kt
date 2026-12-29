package app.airtime.tv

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
import androidx.tv.material3.Text

@Composable
fun StreamListScreen(
    streams: List<Stream>,
    current: Int,
    server: String,
    onFocus: (Int) -> Unit,
    onPlay: (Int) -> Unit,
    onServer: (String) -> Unit,
    onDiagnostics: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        ServerScreen(server, onSave = { onServer(it); editing = false }, onCancel = { editing = false })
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

    Row(Modifier.fillMaxSize().padding(horizontal = 48.dp)) {
        LazyColumn(
            Modifier.width(420.dp).fillMaxHeight(),
            state = list,
            contentPadding = PaddingValues(vertical = 27.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(rows.size, key = { rows[it].toString() }) { position ->
                when (val row = rows[position]) {
                    is String -> Text(row, Modifier.padding(top = if (position == 0) 0.dp else 14.dp, bottom = 2.dp), style = Type.small)
                    is Int -> FocusRow(
                        onClick = { onPlay(row) },
                        modifier = Modifier.fillMaxWidth()
                            .then(if (row == rows[start]) Modifier.focusRequester(initial) else Modifier)
                            .onFocusChanged { if (it.isFocused) onFocus(row) },
                    ) {
                        Text(streams[row].name, Modifier.weight(1f), style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (streams[row].live) LiveMark()
                    }
                }
            }
        }
        Spacer(Modifier.width(56.dp))
        Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 27.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Logo()
                Text(stringResource(R.string.proof_title), style = Type.title)
            }
            Spacer(Modifier.weight(1f))
            val stream = streams[current]
            Text(stream.name, style = Type.headline, maxLines = 2)
            Spacer(Modifier.height(10.dp))
            Text("${stream.video}, ${stream.audio}", style = Type.body.copy(color = Colors.brandText))
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.proof_hint), style = Type.small)
            Spacer(Modifier.weight(1.2f))
            Text(stringResource(R.string.server) + "  " + server, style = Type.small)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FocusRow(onClick = { editing = true }, round = true) { Text(stringResource(R.string.server_change), style = Type.small.copy(color = Colors.text)) }
                // Hidden entry: a short press does nothing visible except explain itself.
                var hint by remember { mutableStateOf(false) }
                FocusRow(onClick = { hint = true }, onLongClick = onDiagnostics, round = true) {
                    Text(
                        if (hint) stringResource(R.string.version_hint) else stringResource(R.string.version, BuildConfig.VERSION_NAME),
                        style = Type.small.copy(color = Colors.text),
                    )
                }
            }
        }
    }
}

@Composable
fun Logo() {
    Image(painterResource(R.drawable.airtime_tile), contentDescription = stringResource(R.string.app_name), Modifier.size(36.dp))
}

@Composable
fun LiveMark() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).background(Colors.live, RoundedCornerShape(50)))
        Text(stringResource(R.string.live), style = Type.small.copy(color = Colors.text))
    }
}

@Composable
private fun ServerScreen(server: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    val text = rememberTextFieldState(server)
    val save = { onSave(text.text.toString().trim().trimEnd('/')) }
    val field = remember { FocusRequester() }
    FocusOnOpen(field)
    BackHandler(onBack = onCancel)
    Column(Modifier.padding(horizontal = 48.dp, vertical = 27.dp).width(560.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.server), style = Type.headline)
        Text(stringResource(R.string.server_help), style = Type.body.copy(color = Colors.muted))
        BasicTextField(
            text,
            Modifier.fillMaxWidth().focusRequester(field).background(Colors.raised, RoundedCornerShape(12.dp)).padding(18.dp),
            lineLimits = TextFieldLineLimits.SingleLine, textStyle = Type.body, cursorBrush = SolidColor(Colors.brandText),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            onKeyboardAction = { save() },
        )
        FocusRow(onClick = save, selected = true, round = true) { Text(stringResource(R.string.save), style = Type.body) }
    }
}
