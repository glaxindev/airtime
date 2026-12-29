package app.airtime.tv

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.ContentFrame
import androidx.tv.material3.Text
import app.airtime.player.Phase
import app.airtime.player.PlaybackInfo
import app.airtime.player.PlayerEngine

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerScreen(engine: PlayerEngine, stream: Stream, onSwitch: (Int) -> Unit) {
    val info by engine.info.collectAsStateWithLifecycle()
    val cues by engine.cues.collectAsStateWithLifecycle()
    var details by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }
    FocusOnOpen(focus)

    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus)
            .onKeyEvent { event ->
                val key = event.nativeKeyEvent
                if (key.action != KeyEvent.ACTION_DOWN) return@onKeyEvent false
                // Holding a button must not open a new connection many times a second.
                if (key.repeatCount > 0) return@onKeyEvent key.keyCode != KeyEvent.KEYCODE_BACK
                when (key.keyCode) {
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT -> onSwitch(1)
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> onSwitch(-1)
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> details = !details
                    KeyEvent.KEYCODE_DPAD_LEFT -> engine.nextAudioTrack()
                    KeyEvent.KEYCODE_DPAD_RIGHT -> engine.nextSubtitleTrack()
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> engine.togglePause()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable(),
    ) {
        ContentFrame(engine.player, Modifier.fillMaxSize())
        AndroidView({ SubtitleView(it).apply { setUserDefaultStyle(); setUserDefaultTextSize() } }, Modifier.fillMaxSize()) { it.setCues(cues.cues) }
        if (details || info.phase == Phase.Failed) Details(stream, info, Modifier.align(Alignment.TopStart))
    }
}

@Composable
private fun Details(stream: Stream, info: PlaybackInfo, modifier: Modifier) {
    val none = stringResource(R.string.none)
    Column(
        modifier.padding(horizontal = 48.dp, vertical = 27.dp).background(Colors.surface, RoundedCornerShape(20.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stream.name, style = Type.title)
            if (stream.live) LiveMark()
            Text(phaseName(info.phase), style = Type.body.copy(color = Colors.brandText))
        }
        Line(R.string.video, listOfNotNull(info.videoFormat, info.videoDecoder).joinToString("  ").ifEmpty { none })
        Line(R.string.audio, listOfNotNull(info.audioFormat, info.audioDecoder).joinToString("  ").ifEmpty { none })
        Line(R.string.output, info.audioOutput ?: none)
        Line(R.string.start, info.startMs?.let { stringResource(R.string.start_value, it) } ?: none)
        Line(R.string.health, stringResource(R.string.health_value, info.stalls, info.droppedFrames, info.retries))
        if (info.audioTracks.size > 1) Line(R.string.tracks, info.audioTracks.getOrNull(info.audioTrack) ?: none)
        if (info.subtitleTracks.isNotEmpty()) Line(R.string.subtitles, info.subtitleTracks.getOrNull(info.subtitleTrack) ?: stringResource(R.string.off))
        if (info.unsupported.isNotEmpty()) Line(R.string.cannot_play, info.unsupported.joinToString("; "))
        info.error?.let { Line(R.string.problem, it) }
        Text(stringResource(R.string.player_help), Modifier.padding(top = 6.dp), style = Type.small)
    }
}

@Composable
private fun phaseName(phase: Phase) = when (phase) {
    Phase.Idle -> ""
    Phase.Loading -> stringResource(R.string.phase_loading)
    Phase.Playing -> stringResource(R.string.phase_playing)
    Phase.Paused -> stringResource(R.string.phase_paused)
    Phase.Buffering -> stringResource(R.string.phase_buffering)
    Phase.Retrying -> stringResource(R.string.phase_retrying)
    Phase.Ended -> stringResource(R.string.phase_ended)
    Phase.Failed -> stringResource(R.string.phase_failed)
}

@Composable
private fun Line(label: Int, value: String) {
    Row {
        Text(stringResource(label), Modifier.width(110.dp), style = Type.small)
        Text(value, style = Type.small.copy(color = Colors.text))
    }
}
