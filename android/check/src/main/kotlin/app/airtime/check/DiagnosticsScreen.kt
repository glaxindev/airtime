package app.airtime.check

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import app.airtime.design.Airtime
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.airtime.player.DecoderSupport
import app.airtime.player.DeviceReporter

/** Everything fits on one screen, so one photo of the TV captures it. */
@Composable
fun DiagnosticsScreen(testing: Boolean, keys: List<RemoteKey>, onTestRemote: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val report = remember { DeviceReporter.create(context, view.display) }
    val button = remember { FocusRequester() }
    FocusOnOpen(button)

    Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 27.dp).width(864.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
        Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.diagnostics), Modifier.padding(bottom = 4.dp), style = Airtime.type.title)
            report.device.forEach { (name, value) -> Fact(name, value) }
            Heading(R.string.outputs)
            report.outputs.forEach { (name, value) -> Fact(name, value) }
            Heading(R.string.remote)
            FocusRow(onClick = onTestRemote, modifier = Modifier.padding(vertical = 4.dp).focusRequester(button), selected = testing) {
                Text(stringResource(if (testing) R.string.remote_active else R.string.remote_start), style = Airtime.type.small.copy(color = Airtime.colors.text))
            }
            keys.take(6).forEach { key ->
                Fact(key.code.toString(), key.name + (if (key.held) ", held" else "") + (if (key.scan > 0) ", scan ${key.scan}" else "") + if (key.source.isEmpty()) "" else ", ${key.source}")
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Heading(R.string.video_decoders)
            report.video.forEach { Decoder(it) }
            Heading(R.string.audio_decoders)
            report.audio.forEach { Decoder(it) }
        }
    }
}

@Composable
private fun Heading(text: Int) = Text(stringResource(text), Modifier.padding(top = 10.dp), style = Airtime.type.body)

@Composable
private fun Fact(name: String, value: String) = Row(Modifier.fillMaxWidth()) {
    Text(name, Modifier.width(92.dp), style = Airtime.type.small, maxLines = 1)
    Text(value, style = Airtime.type.small.copy(color = Airtime.colors.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Decoder(item: DecoderSupport) = Row(Modifier.fillMaxWidth()) {
    Text(item.format, Modifier.width(66.dp), style = Airtime.type.small.copy(color = Airtime.colors.text))
    Text(item.summary, Modifier.width(92.dp), style = Airtime.type.small.copy(color = if (item.supported) Airtime.colors.brandText else Airtime.colors.textMuted))
    Text(item.detail, style = Airtime.type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
