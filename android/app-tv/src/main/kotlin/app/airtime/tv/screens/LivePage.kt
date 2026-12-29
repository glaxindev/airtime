package app.airtime.tv.screens

import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airtime.database.CategoryRow
import app.airtime.database.ItemRow
import app.airtime.design.Buffering
import app.airtime.design.Button
import app.airtime.design.ChannelArt
import app.airtime.design.EmptyState
import app.airtime.design.Item
import app.airtime.design.LiveDot
import app.airtime.design.LocalFocusMemory
import app.airtime.design.Motion
import app.airtime.design.Placeholder
import app.airtime.design.Progress
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Radius
import app.airtime.design.Text
import app.airtime.design.Tone
import app.airtime.design.Type
import app.airtime.library.Group
import app.airtime.library.ItemList
import app.airtime.model.ItemType
import app.airtime.model.Programme
import app.airtime.model.SourceException
import app.airtime.player.Media
import app.airtime.player.Phase
import app.airtime.tv.AppModel
import app.airtime.tv.LocalClock
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.SourceModel
import app.airtime.tv.Watch
import app.airtime.tv.missing
import app.airtime.tv.part
import kotlinx.coroutines.delay

/** Categories on the left, channels in the middle, and what is on in the chosen channel on the right. */
@Composable
fun LivePage(app: AppModel, source: SourceModel, page: FocusRequester) {
    val shelf = source.shelf(ItemType.Live)
    val categories by remember { source.categories(ItemType.Live) }.collectAsStateWithLifecycle(emptyList<CategoryRow>())
    val favourites by source.favourites.collectAsStateWithLifecycle()
    val new by source.newChannels.collectAsStateWithLifecycle()
    val total by produceState(shelf.items, shelf.stamp) { value = source.list(ItemType.Live, Group.All).count() }
    val groups = groupItems(ItemType.Live, categories, favourites.count { it.key.type == ItemType.Live }, total, new)
    var pointed by remember { mutableStateOf(source.lastGroup[ItemType.Live] ?: Group.All) }
    var group by remember { mutableStateOf(pointed) }
    LaunchedEffect(pointed) { if (pointed != group) { delay(110); group = pointed; source.remember(group, null) } }
    val door = remember { Doorway() }
    var channel by remember { mutableStateOf<ItemRow?>(null) }
    val top = LocalTop.current
    LaunchedEffect(top) { if (top) app.backdrop.deep = true }
    LaunchedEffect(channel?.providerId) { channel?.let { app.picture = null to it.name } }
    val text = { id: Int -> app.context.getString(id) }

    Box(Modifier.fillMaxSize()) {
        Categories(
            groups, pointed, { pointed = it; door.waiting = false }, { if (pointed != group) { group = pointed; source.remember(group, null) }; door.waiting = true }, { app.groupMenu(source, ItemType.Live, it) },
            Modifier.offset(48.dp, 84.dp).size(164.dp, 429.dp).then(if (door.empty) Modifier.focusRequester(page) else Modifier),
        )
        Box(Modifier.offset(220.dp, 76.dp).size(294.dp, 445.dp)) {
            key(group) { Channels(app, source, group, groups.firstOrNull { it.group == group }?.name ?: "", page, door, { channel = it }, text) }
        }
        channel?.let { Preview(app, source, it, Modifier.offset(532.dp, 84.dp).width(380.dp)) }
    }
}

@Composable
private fun Channels(app: AppModel, source: SourceModel, group: Group, name: String, page: FocusRequester, door: Doorway, onChannel: (ItemRow) -> Unit, text: (Int) -> String) {
    val shelf = source.shelf(ItemType.Live)
    val now = LocalClock.current
    // Null until the place of the last channel is known.
    val start by produceState<Int?>(null) {
        val last = source.lastChannel?.let { app.db.library().byId(source.id, ItemType.Live, it) }
        value = last?.let { source.list(ItemType.Live, group).placeOf(it) }?.coerceAtLeast(0) ?: 0
    }
    val from = start ?: return
    var list by remember { mutableStateOf<ItemList?>(null) }
    val pages = pagesOf({ source.list(ItemType.Live, group).also { list = it } }, group, shelf.stamp, from)
    val state = rememberLazyListState(maxOf(0, from - 2))
    val lines = remember { Lines() }
    var at by remember { mutableIntStateOf(from) }
    val memory = LocalFocusMemory.current

    // While channels change in the player, this list follows, so Back lands on the channel that was watched.
    val watch = app.watch
    LaunchedEffect(watch, watch?.place, watch?.item) {
        if (watch != null && watch.list === list && watch.place >= 0) {
            at = watch.place
            state.scrollToItem(maxOf(0, at - 2))
            withFrameNanos { }
            lines.all[at]?.let(memory::moveTo)
        }
    }
    val loaded = pages.itemCount
    LaunchedEffect(loaded > 0, door.waiting) { if (door.waiting) repeat(600) { if (!door.waiting || (if (loaded > 0) lines.focus(at) else if (pages.arriving) false else try { page.requestFocus() } catch (_: IllegalStateException) { false })) { door.waiting = false; return@LaunchedEffect }; withFrameNanos { } } }
    LaunchedEffect(loaded > 0) { if (loaded > 0) (pages.peekSafe(at) ?: pages.peekSafe(0))?.let(onChannel) }

    if (loaded == 0) {
        val problem = shelf.problem
        when {
            shelf.waiting || shelf.loading -> Column(Modifier.padding(8.dp), Arrangement.spacedBy(4.dp)) { repeat(7) { Row(Modifier.padding(11.dp, 12.dp), Arrangement.spacedBy(13.dp)) { Placeholder(Modifier.size(52.dp, 34.dp), 7.dp); Column(Modifier.padding(top = 3.dp), Arrangement.spacedBy(7.dp)) { Placeholder(Modifier.size(130.dp, 11.dp), 5.dp); Placeholder(Modifier.size(90.dp, 9.dp), 5.dp) } } } }
            pages.arriving -> {}
            problem != null && group !is Group.Favourites && group !is Group.Recent -> Note(R.string.cannot_load, stringResource(problemText(problem))) { Button(stringResource(R.string.try_again), { source.refresh(ItemType.Live) }, icon = Pic.ic_refresh_cw, requester = page) }
            group is Group.Favourites -> { door.Empty(); Note(R.string.no_favourites, stringResource(R.string.no_favourites_text)) }
            group is Group.Recent -> { door.Empty(); Note(R.string.no_recent, stringResource(R.string.no_recent_text)) }
            else -> Note(R.string.nothing_here, stringResource(R.string.nothing_here_text)) { Button(stringResource(R.string.try_again), { source.refresh(ItemType.Live) }, icon = Pic.ic_refresh_cw, requester = page) }
        }
        return
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides with(LocalDensity.current) { remember { LookAhead(66.dp.toPx()) } }) {
        LazyColumn(
            Modifier.fillMaxSize().focusRequester(page)
                .focusProperties { onEnter = { lines.focus(at) }; onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() } }.focusGroup(),
            state, PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // A line keeps its place while its item arrives. With the item as its key it would be replaced then, and focus lost with it.
            items(loaded, { it }) { i ->
                val item = pages[i]
                val on = source.programmes(item).firstOrNull()
                Item(
                    { if (item != null && !item.missing()) list?.let { app.play(Watch(source, item, it, i, name)); source.remember(group, item) } }, height = 58.dp, requester = lines.line(i),
                    onFocus = { at = i; item?.let(onChannel) }, onHold = { item?.let { app.itemMenu(source, it, text) { if (group == Group.New) SheetItem(text(R.string.accept_new), Pic.ic_check) { app.closeSheet(); source.accept(it) } } } },
                    label = item?.let { listOfNotNull(it.name, on?.title).joinToString(", ") },
                ) {
                    LaunchedEffect(item) { if (item != null && at == i) onChannel(item) }
                    if (item != null) ChannelLine(item, on, now)
                }
            }
        }
    }
}

private fun <T : Any> androidx.paging.compose.LazyPagingItems<T>.peekSafe(i: Int) = if (i in 0 until itemCount) peek(i) else null

/** A channel in a list: its mark, name and what is on. */
@Composable
fun androidx.compose.foundation.layout.RowScope.ChannelLine(item: ItemRow, on: Programme?, now: Long) {
    ChannelArt(item.name, item.logo, Modifier.size(52.dp, 34.dp).clip(RoundedCornerShape(7.dp)), small = true, faded = item.missing())
    Column(Modifier.weight(1f)) {
        Text(item.name, style = Type.button, maxLines = 1, dim = item.missing())
        val below = if (item.missing()) stringResource(R.string.not_in_list) else on?.title ?: item.number?.let { stringResource(R.string.channel_number, it) }
        below?.let { Text(it, style = Type.caption, dim = true, maxLines = 1) }
    }
    if (on != null) Progress(on.part(now), Modifier.width(26.dp), height = 3.dp)
}

@Composable
private fun Note(title: Int, text: String, action: (@Composable () -> Unit)? = null) = Column(Modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp), Arrangement.spacedBy(6.dp)) {
    Text(stringResource(title), style = Type.row)
    Text(text, dim = true)
    action?.let { Box(Modifier.padding(top = 10.dp)) { it() } }
}

/** Plays the focused channel once focus rests on it, without sound and on the player's one connection. */
@Composable
private fun Preview(app: AppModel, source: SourceModel, item: ItemRow, modifier: Modifier) {
    val top = LocalTop.current
    val choices by app.choices.collectAsStateWithLifecycle()
    val now = LocalClock.current
    val programmes = source.programmes(item)
    val on = programmes.firstOrNull()
    var texture by remember { mutableStateOf<TextureView?>(null) }
    var picture by remember { mutableStateOf(false) }
    /** The picture is there, but the stream has run dry for a moment. */
    var stalled by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    // It goes on behind the menu that hold OK opens.
    val allowed = top && choices?.preview == true && !item.missing()

    LaunchedEffect(item.providerId, allowed) {
        picture = false; stalled = false; failed = false
        if (!allowed) return@LaunchedEffect
        if (app.playingId != item.rowId) app.stopPlaying()
        delay(Motion.previewAfter.toLong())
        val links = try { app.repo.playable(source.id, item, app.settings.format(source.id)) } catch (_: SourceException) { failed = true; return@LaunchedEffect }
        val engine = app.engine
        engine.muted = true
        engine.player.setVideoTextureView(texture)
        app.playingId = item.rowId
        engine.play(Media(links.urls, true, links.userAgent, links.referrer))
        engine.info.collect { info ->
            val shows = info.startMs != null && info.phase != Phase.Failed
            failed = info.phase == Phase.Failed
            stalled = info.phase == Phase.Buffering || info.phase == Phase.Retrying
            if (shows && !picture) {
                picture = true
                delay(500)
                texture?.getBitmap(480, 270)?.let { app.showFrame(item.providerId, it) }
            } else if (!shows) picture = false
        }
    }
    // Leaving Live stops the preview. Opening the player keeps it, so the picture grows instead of starting again.
    DisposableEffect(Unit) { onDispose { if (app.watch == null) app.stopPlaying() } }

    Column(modifier) {
        val fade by animateFloatAsState(if (picture) 1f else 0f, tween(300), label = "preview")
        Box(Modifier.size(380.dp, 214.dp).clip(RoundedCornerShape(Radius.preview))) {
            ChannelArt(item.name, item.logo, Modifier.fillMaxSize(), faded = item.missing())
            AndroidView({ TextureView(it).also { v -> texture = v } }, Modifier.fillMaxSize().graphicsLayer { alpha = fade })
            if (allowed && !failed && (!picture || stalled)) key(item.providerId) { Starting() }
            if (failed) Text(stringResource(R.string.preview_failed), Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.8f)))).padding(12.dp, 24.dp, 12.dp, 10.dp), Type.caption.copy(textAlign = TextAlign.Center))
        }
        key(item.providerId, on?.start) {
            Column(Modifier.padding(top = 18.dp)) {
                Rise(0) { Text(on?.title ?: item.name, style = Type.title, maxLines = 2) }
                Rise(1) {
                    Row(Modifier.padding(top = 6.dp, bottom = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        if (!item.missing()) LiveDot()
                        Text(if (item.missing()) stringResource(R.string.not_in_list) else if (on != null) item.name + ", " + stringResource(R.string.from_to, clock(on.start), clock(on.end)) else item.number?.let { stringResource(R.string.channel_number, it) } ?: stringResource(R.string.live), dim = true, maxLines = 1)
                    }
                }
                if (on != null) Rise(2) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Progress(on.part(now), Modifier.fillMaxWidth())
                        programmes.getOrNull(1)?.let { next -> Row { Text(stringResource(R.string.up_next) + " ", dim = true); Text(next.title, maxLines = 1) } }
                    }
                }
            }
        }
        val shelf = source.shelf(ItemType.Live)
        shelf.problem?.let { Text(stringResource(R.string.old_list, stringResource(problemText(it))), Modifier.padding(top = 14.dp), Type.caption, color = Tone.warn, maxLines = 3) }
    }
}

/** The moving bars over a dimmed logo while the preview starts. They wait a moment, so passing over channels stays calm. */
@Composable
private fun Starting() {
    val shade = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shade.animateTo(.96f, tween(300, Motion.bufferingAfter)) }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = shade.value) }, Alignment.Center) { Buffering() }
}
