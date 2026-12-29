package app.airtime.tv.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.SurfaceView
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.SubtitleView
import app.airtime.design.Badge
import app.airtime.design.Buffering
import app.airtime.design.Button
import app.airtime.design.EaseOut
import app.airtime.design.IconButton
import app.airtime.design.Item
import app.airtime.design.LiveDot
import app.airtime.design.LocalCalm
import app.airtime.design.LocalFocusMemory
import app.airtime.design.Motion
import app.airtime.design.Progress
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Radius
import app.airtime.design.Text
import app.airtime.design.Type
import app.airtime.design.glass
import app.airtime.library.Group
import app.airtime.library.ItemList
import app.airtime.model.Cause
import app.airtime.model.Episode
import app.airtime.model.Failure
import app.airtime.model.ItemType
import app.airtime.model.Programme
import app.airtime.model.explain
import app.airtime.player.Phase
import app.airtime.player.PlaybackInfo
import app.airtime.tv.AppModel
import app.airtime.tv.LocalClock
import app.airtime.tv.MainActivity
import app.airtime.tv.R
import app.airtime.tv.Screen
import app.airtime.tv.Watch
import app.airtime.tv.missing
import app.airtime.tv.part
import kotlinx.coroutines.delay

/** What lies over the picture. */
private enum class Over { Nothing, Controls, Channels, Programme }

private enum class Fit(val mode: Int) { Whole(AspectRatioFrameLayout.RESIZE_MODE_FIT), Zoom(AspectRatioFrameLayout.RESIZE_MODE_ZOOM), Stretch(AspectRatioFrameLayout.RESIZE_MODE_FILL) }

private const val STEP_MS = 10_000L
/** The next episode is offered this long before the end. */
private const val NEXT_AT_MS = 40_000L

@Composable
fun PlayerScreen(app: AppModel, watch: Watch) {
    val engine = app.engine
    val info by engine.info.collectAsStateWithLifecycle()
    val source = watch.source
    val memory = LocalFocusMemory.current
    val context = LocalContext.current
    val live = watch.live
    var over by remember { mutableStateOf(Over.Nothing) }
    /** Shows the lower bar without its buttons for a moment, after a channel change or a jump. */
    var glimpse by remember { mutableIntStateOf(1) }
    var glimpsing by remember { mutableStateOf(true) }
    /** Counts key presses, so the controls stay while the remote is in use. */
    var touched by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    var fit by remember { mutableStateOf(Fit.Whole) }
    var position by remember { mutableLongStateOf(0L) }
    var length by remember { mutableLongStateOf(0L) }
    val ground = remember { FocusRequester() }
    val failed = watch.failure != null || watch.unreadable
    val covered = app.stack.lastOrNull()?.screen != Screen.Player
    val text = { id: Int -> context.getString(id) }

    LaunchedEffect(glimpse, watch.item, watch.episode) { glimpsing = true; delay(Motion.controls.toLong()); glimpsing = false }
    LaunchedEffect(over, touched, covered) { if (over == Over.Controls && !covered) { delay(Motion.controls.toLong()); if (info.phase != Phase.Paused) over = Over.Nothing } }
    LaunchedEffect(info.phase) { if (info.phase == Phase.Paused) over = Over.Controls }
    LaunchedEffect(live) { if (!live) while (true) { position = engine.positionMs; length = engine.lengthMs; delay(400) } }
    LaunchedEffect(typed) {
        if (typed.isEmpty()) return@LaunchedEffect
        delay(1600)
        val number = typed.toIntOrNull()
        typed = ""
        val to = number?.let { app.db.library().byNumber(source.id, ItemType.Live, it) } ?: return@LaunchedEffect
        val place = watch.list?.placeOf(to) ?: -1
        watch.choose(to, place)
    }
    // Closing a layer gives the remote back to the picture.
    LaunchedEffect(over, failed, covered) {
        if (over == Over.Nothing && !failed && !covered) repeat(10) { if (try { ground.requestFocus() } catch (_: IllegalStateException) { false }) return@LaunchedEffect; withFrameNanos { } }
    }
    val awake = info.phase in listOf(Phase.Playing, Phase.Loading, Phase.Buffering, Phase.Retrying)
    DisposableEffect(awake) { (context as? MainActivity)?.keepAwake(awake); onDispose { (context as? MainActivity)?.keepAwake(false) } }
    // Focus moves in the same step, so a key pressed right after Back is not lost.
    BackHandler(over != Over.Nothing && !covered) { over = Over.Nothing; if (!failed) try { ground.requestFocus() } catch (_: IllegalStateException) { } }

    val nextUp = watch.nextEpisode?.takeIf { !live && length > 120_000 && length - position in 0..NEXT_AT_MS }
    var okDown by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    fun seek(back: Boolean, repeats: Int) {
        val step = STEP_MS * when { repeats > 40 -> 12; repeats > 15 -> 6; repeats > 5 -> 3; else -> 1 }
        engine.seekBy(if (back) -step else step)
        position = engine.positionMs
        glimpse++
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { e ->
            val down = e.type == KeyEventType.KeyDown
            val repeats = e.nativeKeyEvent.repeatCount
            if (down) touched++
            when (e.key) {
                Key.ChannelUp, Key.PageUp -> { if (down) watch.zap(1); return@onPreviewKeyEvent true }
                Key.ChannelDown, Key.PageDown -> { if (down) watch.zap(-1); return@onPreviewKeyEvent true }
                Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { if (down && repeats == 0) engine.togglePause(); return@onPreviewKeyEvent true }
                Key.MediaRewind -> { if (down && !live) seek(true, repeats); return@onPreviewKeyEvent true }
                Key.MediaFastForward -> { if (down && !live) seek(false, repeats); return@onPreviewKeyEvent true }
                Key.MediaNext -> { if (down && repeats == 0) { if (live) watch.zap(1) else watch.next() }; return@onPreviewKeyEvent true }
                Key.MediaPrevious -> { if (down && repeats == 0 && live) watch.zap(-1); return@onPreviewKeyEvent true }
                Key.Captions -> { if (down && repeats == 0) app.subtitleMenu(); return@onPreviewKeyEvent true }
            }
            val digit = e.nativeKeyEvent.keyCode - android.view.KeyEvent.KEYCODE_0
            if (live && digit in 0..9) { if (down && repeats == 0 && typed.length < 5) typed += digit; return@onPreviewKeyEvent true }
            // While Playback help is open, Up and Down still change the channel.
            if (failed && live && over == Over.Nothing && (e.key == Key.DirectionUp || e.key == Key.DirectionDown)) { if (down) watch.zap(if (e.key == Key.DirectionUp) 1 else -1); return@onPreviewKeyEvent true }
            if (over != Over.Nothing || failed) return@onPreviewKeyEvent false
            when (e.key) {
                Key.DirectionUp -> { if (down) if (live) watch.zap(1) else over = Over.Controls; true }
                Key.DirectionDown -> { if (down) if (live) watch.zap(-1) else over = Over.Controls; true }
                Key.DirectionLeft -> { if (down) if (live) { if (watch.list != null) over = Over.Channels } else seek(true, repeats); true }
                Key.DirectionRight -> { if (down) if (live) over = Over.Programme else seek(false, repeats); true }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    if (down && repeats == 0) { okDown = true; held = false }
                    if (down && !held && e.nativeKeyEvent.isLongPress) { held = true; app.streamMenu(watch, fit.ordinal) { fit = Fit.entries[it] } }
                    if (!down && okDown) { okDown = false; if (!held) if (nextUp != null) watch.next() else over = Over.Controls }
                    true
                }
                else -> false
            }
        },
    ) {
        Picture(app, fit)
        Box(Modifier.fillMaxSize().focusRequester(ground).semantics { contentDescription = watch.item.name }.focusable())

        val waiting = info.phase in listOf(Phase.Loading, Phase.Buffering, Phase.Retrying) || info.phase == Phase.Idle && !failed
        if (waiting && !failed) Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            Buffering()
            if (info.phase == Phase.Retrying) Text(stringResource(R.string.reconnecting), style = Type.caption)
        }

        val calm = LocalCalm.current
        val bar = !failed && (over == Over.Controls || over == Over.Nothing && glimpsing)
        AnimatedVisibility(bar, enter = fadeIn(tween(200)) + if (calm) fadeIn() else slideInVertically(tween(320, easing = EaseOut)) { it / 14 }, exit = fadeOut(tween(260)) + if (calm) fadeOut() else slideOutVertically(tween(260)) { it / 14 }) {
            Bar(app, watch, info, over == Over.Controls, position, length, { fit.ordinal }, { fit = Fit.entries[it] }) { back -> seek(back, 0) }
        }
        AnimatedVisibility(over == Over.Channels, enter = if (calm) fadeIn(tween(120)) else slideInHorizontally(tween(Motion.panel, easing = EaseOut)) { -it }, exit = if (calm) fadeOut(tween(100)) else slideOutHorizontally(tween(260)) { -it }) {
            watch.list?.let { ChannelPanel(app, watch, it) { over = Over.Nothing } }
        }
        AnimatedVisibility(over == Over.Programme, Modifier.align(Alignment.CenterEnd), enter = if (calm) fadeIn(tween(120)) else slideInHorizontally(tween(Motion.panel, easing = EaseOut)) { it }, exit = if (calm) fadeOut(tween(100)) else slideOutHorizontally(tween(260)) { it }) {
            ProgrammePanel(watch)
        }
        if (failed) HelpPanel(app, watch, watch.failure ?: Failure(), over == Over.Nothing) { over = Over.Channels }
        AnimatedVisibility(nextUp != null && over == Over.Nothing && !bar, Modifier.align(Alignment.BottomEnd), enter = fadeIn(), exit = fadeOut()) {
            nextUp?.let { NextUp(it) }
        }
        if (typed.isNotEmpty()) Text(typed, Modifier.align(Alignment.TopEnd).padding(48.dp).glass(Radius.item, dark = true, overVideo = true).padding(horizontal = 18.dp, vertical = 8.dp), Type.player)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Picture(app: AppModel, fit: Fit) {
    val player = app.engine.player
    val cues by app.engine.cues.collectAsStateWithLifecycle()
    var frame by remember { mutableStateOf<AspectRatioFrameLayout?>(null) }
    AndroidView(
        { c ->
            val root = FrameLayout(c)
            val ratio = AspectRatioFrameLayout(c).also { frame = it }
            val surface = SurfaceView(c)
            ratio.addView(surface, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            root.addView(ratio, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, android.view.Gravity.CENTER))
            root.addView(SubtitleView(c).apply { setUserDefaultStyle(); setUserDefaultTextSize() }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            player.setVideoSurfaceView(surface)
            root.tag = surface
            root
        },
        Modifier.fillMaxSize(),
        onRelease = { player.clearVideoSurfaceView(it.tag as SurfaceView) },
    ) { root ->
        (root.getChildAt(1) as SubtitleView).setCues(cues.cues)
        frame?.resizeMode = fit.mode
    }
    DisposableEffect(frame) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(size: VideoSize) { if (size.height > 0) frame?.setAspectRatio(size.width * size.pixelWidthHeightRatio / size.height) }
        }
        listener.onVideoSizeChanged(player.videoSize)
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
}

private val SHADE = Brush.verticalGradient(.42f to Color.Transparent, 1f to Color.Black.copy(.82f))

@Composable
private fun Bar(app: AppModel, watch: Watch, info: PlaybackInfo, buttons: Boolean, position: Long, length: Long, fit: () -> Int, onFit: (Int) -> Unit, onSeek: (back: Boolean) -> Unit) {
    val item = watch.item
    val source = watch.source
    val now = LocalClock.current
    val favourites by source.favourites.collectAsStateWithLifecycle()
    val favourite = source.isFavourite(item, favourites)
    val on = source.programmes(item).firstOrNull()
    val first = remember { FocusRequester() }
    LaunchedEffect(buttons) { if (buttons) repeat(10) { withFrameNanos { }; if (try { first.requestFocus() } catch (_: IllegalStateException) { false }) return@LaunchedEffect } }
    Box(Modifier.fillMaxSize().background(SHADE).padding(start = 48.dp, end = 48.dp, bottom = 32.dp)) {
        Column(Modifier.align(Alignment.BottomStart)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
                Column(Modifier.weight(1f).padding(end = 24.dp)) {
                    val episode = watch.episode
                    if (item.type == ItemType.Live || episode != null) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (watch.live) LiveDot()
                        Text(if (episode != null) item.name + ", " + stringResource(R.string.season_episode, episode.season, episode.number) else listOfNotNull(item.name, item.number?.let { stringResource(R.string.channel_number, it) }).joinToString(", "), style = Type.caption, dim = true, maxLines = 1)
                    }
                    Text(episode?.name?.ifBlank { null } ?: on?.title ?: item.name, style = Type.player, maxLines = 2)
                }
                if (buttons) Row(Modifier.focusGroup(), Arrangement.spacedBy(12.dp)) {
                    val paused = info.phase == Phase.Paused
                    IconButton(if (favourite) Pic.ic_heart_filled else Pic.ic_heart, stringResource(if (favourite) R.string.remove_favourite else R.string.add_favourite), { source.toggleFavourite(item) }, size = 42.dp, overVideo = true, requester = if (watch.live) first else remember { FocusRequester() })
                    IconButton(if (paused) Pic.ic_play else Pic.ic_pause, stringResource(if (paused) R.string.play else R.string.pause), { app.engine.togglePause() }, size = 42.dp, overVideo = true, requester = if (watch.live) remember { FocusRequester() } else first)
                    if (watch.nextEpisode != null) IconButton(Pic.ic_skip_forward, stringResource(R.string.next_episode), { watch.next() }, size = 42.dp, overVideo = true)
                    IconButton(Pic.ic_captions, stringResource(R.string.subtitles), { app.subtitleMenu() }, size = 42.dp, overVideo = true)
                    IconButton(Pic.ic_audio_lines, stringResource(R.string.audio), { app.audioMenu() }, size = 42.dp, overVideo = true)
                    IconButton(Pic.ic_sliders_horizontal, stringResource(R.string.more_options), { app.streamMenu(watch, fit(), onFit) }, size = 42.dp, overVideo = true)
                }
            }
            if (watch.live) {
                if (on != null) {
                    Progress(on.part(now), Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp))
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(clock(on.start), style = Type.digits, dim = true); Text(clock(on.end), style = Type.digits, dim = true) }
                }
            } else if (length > 0) {
                Progress(position / length.toFloat(), Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(time(position), style = Type.digits, dim = true); Text("−" + time(length - position), style = Type.digits, dim = true) }
            }
        }
    }
}

private fun time(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

@Composable
private fun ChannelPanel(app: AppModel, watch: Watch, list: ItemList, onClose: () -> Unit) {
    val now = LocalClock.current
    val pages = pagesOf({ list }, Group.All, 0, watch.place)
    val state = rememberLazyListState(maxOf(0, watch.place - 3))
    val lines = remember { Lines() }
    LaunchedEffect(pages.itemCount > 0) { if (pages.itemCount > 0) repeat(20) { withFrameNanos { }; if (lines.all.containsKey(watch.place) && lines.focus(watch.place)) return@LaunchedEffect } ; lines.focus(watch.place) }
    Column(Modifier.padding(24.dp).width(286.dp).fillMaxHeight().glass(Radius.panel, dark = true, overVideo = true)) {
        Text(watch.listName.ifBlank { stringResource(R.string.all_channels) }, Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp), Type.row, maxLines = 1)
        CompositionLocalProvider(LocalBringIntoViewSpec provides with(LocalDensity.current) { remember { LookAhead(60.dp.toPx()) } }) {
            LazyColumn(Modifier.fillMaxSize().focusProperties { onExit = { if (requestedFocusDirection != FocusDirection.Enter && requestedFocusDirection != FocusDirection.Exit) cancelFocusChange() } }.focusGroup(), state, PaddingValues(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
                items(pages.itemCount) { i ->
                    val item = pages[i]
                    Item({ if (item != null && !item.missing()) { watch.choose(item, i); onClose() } }, height = 56.dp, selected = i == watch.place, requester = lines.line(i)) {
                        if (item != null) ChannelLine(item, watch.source.programmes(item).firstOrNull(), now)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgrammePanel(watch: Watch) {
    val programmes = watch.source.programmes(watch.item)
    val on = programmes.firstOrNull()
    val next = programmes.getOrNull(1)
    val now = LocalClock.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; try { focus.requestFocus() } catch (_: IllegalStateException) { } }
    Column(Modifier.padding(24.dp).width(330.dp).fillMaxHeight().glass(Radius.panel, dark = true, overVideo = true).focusRequester(focus).focusable().padding(24.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { LiveDot(); Text(watch.item.name, style = Type.caption, dim = true, maxLines = 1) }
        Text(on?.title ?: stringResource(R.string.no_programme), Modifier.padding(top = 6.dp), Type.title, maxLines = 4)
        if (on == null) Text(stringResource(R.string.no_programme_text), Modifier.padding(top = 8.dp), dim = true) else {
            Text(stringResource(R.string.from_to, clock(on.start), clock(on.end)), Modifier.padding(top = 6.dp), Type.caption, dim = true)
            Progress(on.part(now), Modifier.fillMaxWidth().padding(vertical = 14.dp))
            if (on.description.isNotBlank()) Text(on.description, maxLines = 9)
        }
        next?.let {
            Text(stringResource(R.string.up_next), Modifier.padding(top = 20.dp), Type.caption, dim = true)
            Text(it.title, style = Type.button, maxLines = 2)
            Text(stringResource(R.string.from_to, clock(it.start), clock(it.end)), style = Type.caption, dim = true)
        }
    }
}

@Composable
private fun NextUp(next: Episode) = Column(Modifier.padding(48.dp).glass(Radius.item, dark = true, overVideo = true).padding(horizontal = 18.dp, vertical = 12.dp)) {
    Text(stringResource(R.string.press_ok_next), style = Type.caption, dim = true)
    Text(listOf(stringResource(R.string.season_episode, next.season, next.number), next.name).filter { it.isNotBlank() }.joinToString(", "), Modifier.width(260.dp), Type.button, maxLines = 1)
}

/** One likely cause and one thing to do about it. */
@Composable
private fun HelpPanel(app: AppModel, watch: Watch, failure: Failure, focused: Boolean, onChannels: () -> Unit) {
    val help = explain(failure)
    val memory = LocalFocusMemory.current
    val context = LocalContext.current
    val live = watch.live
    LaunchedEffect(focused, help.cause) { if (focused) repeat(10) { withFrameNanos { }; if (try { memory.first.requestFocus() } catch (_: IllegalStateException) { false }) return@LaunchedEffect } }
    val (title, text) = when (help.cause) {
        Cause.NoInternet -> R.string.help_offline to R.string.help_offline_text
        Cause.AccountExpired -> R.string.help_expired to R.string.help_expired_text
        Cause.FormatNotSupported -> R.string.help_format to R.string.help_format_text
        Cause.ConnectionLimit -> R.string.help_limit to R.string.help_limit_text
        Cause.Region -> R.string.help_region to R.string.help_region_text
        else -> if (live) R.string.help_channel to R.string.help_channel_text else R.string.help_title to R.string.help_title_text
    }
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp), Arrangement.Center) {
        Text(watch.item.name, style = Type.caption, dim = true, maxLines = 1)
        Text(stringResource(title), Modifier.padding(top = 6.dp).width(560.dp), Type.player)
        Text(stringResource(text), Modifier.padding(top = 10.dp, bottom = 22.dp).width(460.dp), dim = true)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val other: @Composable (Boolean) -> Unit = { first -> Button(stringResource(R.string.other_player), { app.otherPlayer(watch) }, icon = Pic.ic_external_link, overVideo = true, requester = if (first) memory.first else remember { FocusRequester() }) }
            when (help.cause) {
                Cause.NoInternet -> Button(stringResource(R.string.network_settings), { try { context.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)) } catch (_: ActivityNotFoundException) { try { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } catch (_: ActivityNotFoundException) { } } }, icon = Pic.ic_wifi_off, overVideo = true, requester = memory.first)
                Cause.AccountExpired -> Button(stringResource(R.string.go_sources), { app.openSources() }, icon = Pic.ic_layers, overVideo = true, requester = memory.first)
                Cause.FormatNotSupported -> other(true)
                Cause.Region -> if (live && watch.list != null) Button(stringResource(R.string.choose_channel), onChannels, icon = Pic.ic_list, overVideo = true, requester = memory.first) else Button(stringResource(R.string.try_again), { watch.retry() }, icon = Pic.ic_refresh_cw, overVideo = true, requester = memory.first)
                else -> Button(stringResource(R.string.try_again), { watch.retry() }, icon = Pic.ic_refresh_cw, overVideo = true, requester = memory.first)
            }
            if (help.cause !in listOf(Cause.NoInternet, Cause.AccountExpired, Cause.FormatNotSupported)) other(false)
        }
        if (live && watch.list != null) Text(stringResource(R.string.help_zap), Modifier.padding(top = 20.dp), Type.caption, dim = true)
    }
}

private fun AppModel.audioMenu() = trackMenu(R.string.audio, R.string.no_audio, { it.audioTracks }, { it.audioTrack }, false) { engine.chooseAudio(it) }
private fun AppModel.subtitleMenu() = trackMenu(R.string.subtitles, R.string.no_subtitles, { it.subtitleTracks }, { it.subtitleTrack }, true) { engine.chooseSubtitles(it) }

private fun AppModel.trackMenu(title: Int, none: Int, names: (PlaybackInfo) -> List<String>, chosen: (PlaybackInfo) -> Int, off: Boolean, onChoose: (Int) -> Unit) = sheet(context.getString(title)) {
    val info by engine.info.collectAsStateWithLifecycle()
    val list = names(info)
    if (off) SheetItem(stringResource(R.string.off), null, first = list.isEmpty() || chosen(info) < 0, checked = chosen(info) < 0) { onChoose(-1); closeSheet() }
    list.forEachIndexed { i, name -> SheetItem(name, null, first = i == chosen(info), checked = i == chosen(info)) { onChoose(i); closeSheet() } }
    if (list.isEmpty()) {
        Text(stringResource(none), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), dim = true)
        if (!off) SheetItem(stringResource(R.string.close), Pic.ic_x, first = true) { closeSheet() }
    }
}

/** Stream options, behind hold OK and the last button of the controls. */
private fun AppModel.streamMenu(watch: Watch, fit: Int, onFit: (Int) -> Unit) = sheet(watch.item.name) {
    val info by engine.info.collectAsStateWithLifecycle()
    val favourites by watch.source.favourites.collectAsStateWithLifecycle()
    val favourite = watch.source.isFavourite(watch.item, favourites)
    var shape by remember { mutableIntStateOf(fit) }
    SheetItem(stringResource(if (favourite) R.string.remove_favourite else R.string.add_favourite), if (favourite) Pic.ic_heart_filled else Pic.ic_heart, first = true) { watch.source.toggleFavourite(watch.item) }
    SheetItem(stringResource(R.string.picture_size), Pic.ic_scaling, value = stringResource(listOf(R.string.fit_whole, R.string.fit_zoom, R.string.fit_stretch)[shape])) { shape = (shape + 1) % 3; onFit(shape) }
    if (info.qualities.isNotEmpty()) {
        val steps = listOf<Int?>(null) + info.qualities
        SheetItem(stringResource(R.string.quality), Pic.ic_sliders_horizontal, value = info.quality?.let { "${it}p" } ?: stringResource(R.string.automatic)) { engine.chooseQuality(steps[(steps.indexOf(info.quality) + 1) % steps.size]) }
    }
    SheetItem(stringResource(R.string.subtitles), Pic.ic_captions) { closeSheet(); subtitleMenu() }
    SheetItem(stringResource(R.string.audio), Pic.ic_audio_lines) { closeSheet(); audioMenu() }
    SheetItem(stringResource(R.string.other_player), Pic.ic_external_link) { closeSheet(); otherPlayer(watch) }
}

private fun AppModel.otherPlayer(watch: Watch) {
    val text = { id: Int -> context.getString(id) }
    confirm(text(R.string.other_player), text(R.string.other_player_text), text(R.string.open), text(R.string.cancel), Pic.ic_external_link) {
        val url = watch.address() ?: return@confirm
        // Many providers allow one stream, so ours stops first.
        back()
        try { context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: ActivityNotFoundException) { sheet(text(R.string.no_other_player), text(R.string.no_other_player_text)) { SheetItem(text(R.string.close), Pic.ic_x, first = true) { closeSheet() } } }
    }
}
