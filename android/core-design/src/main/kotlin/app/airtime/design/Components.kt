package app.airtime.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

internal val FocusWhite = Brush.verticalGradient(listOf(Color.White, Color(0xFFE4E6EA)))

fun Modifier.fillMaxWidthAt(height: Dp) = fillMaxWidth().height(height)

@Composable
fun Icon(@DrawableRes id: Int, modifier: Modifier = Modifier, size: Dp = 17.dp, color: Color? = null) {
    val ink = LocalInk.current
    val shown = color ?: if (ink) Tone.ink else Color.White
    Image(painterResource(id), null, modifier.size(size), colorFilter = ColorFilter.tint(shown))
}

/** The surface behind every button, round button and list item: glass or nothing at rest, raised white when focused. */
@Composable
private fun Modifier.face(state: PressState, radius: Dp, scale: Float, lift: Dp, rest: Modifier): Modifier {
    val size = focusScale(state.focused, scale)
    val fade = focusFade(state.focused)
    val shape = remember(radius) { RoundedCornerShape(radius) }
    return this
        .graphicsLayer { val s = size.value * state.dip.value; scaleX = s; scaleY = s }
        .then(if (state.focused) Modifier.lift(shape, lift, lift / 2.4f, .4f) { fade.value } else Modifier)
        .then(rest)
        .drawBehind { if (fade.value > 0f) drawRoundRect(FocusWhite, cornerRadius = CornerRadius(radius.toPx()), alpha = fade.value) }
}

@Composable
fun Button(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, overVideo: Boolean = false,
    enabled: Boolean = true, requester: FocusRequester = remember { FocusRequester() }, onHold: (() -> Unit)? = null, onFocus: () -> Unit = {},
) {
    val state = remember { PressState() }
    Row(
        modifier.graphicsLayer { alpha = if (enabled) 1f else .45f }
            .face(state, Radius.button, Focus.button, 28.dp, Modifier.glass(Radius.button, dark = true, overVideo = overVideo))
            .pressable(state, onClick, onHold, onFocus, enabled, requester = requester)
            .height(36.dp).padding(horizontal = 17.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalInk provides state.focused) {
            icon?.let { Icon(it, size = 15.dp) }
            Text(text, style = Type.button, maxLines = 1)
        }
    }
}

@Composable
fun IconButton(
    @DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 36.dp, overVideo: Boolean = false, dark: Boolean = false,
    requester: FocusRequester = remember { FocusRequester() }, onHold: (() -> Unit)? = null, onFocus: () -> Unit = {}, status: String? = null, mark: Boolean = false,
) {
    val state = remember { PressState() }
    Box(
        modifier.face(state, size / 2, Focus.button, 26.dp, Modifier.glass(size / 2, dark, overVideo))
            .pressable(state, onClick, onHold, onFocus, label = label, status = status, requester = requester).size(size),
        Alignment.Center,
    ) {
        CompositionLocalProvider(LocalInk provides state.focused) { Icon(icon, size = if (size > 40.dp) 19.dp else 17.dp) }
        if (mark) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(6.dp).background(Tone.live, CircleShape))
    }
}

/** A tall glass card for a source. It turns white when focused, and OK launches it. */
@Composable
fun SourceTile(onClick: () -> Unit, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, requester: FocusRequester = remember { FocusRequester() }, width: Dp = 262.dp, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val state = remember { PressState() }
    Column(modifier.face(state, 18.dp, 1.05f, 34.dp, Modifier.glass(18.dp)).pressable(state, onClick, onHold, requester = requester).size(width, 188.dp).padding(18.dp)) {
        CompositionLocalProvider(LocalInk provides state.focused) { content() }
    }
}

/** A label shaped like a button inside a card that is itself the button. */
@Composable
fun Pill(text: String, @DrawableRes icon: Int) {
    val ink = LocalInk.current
    Row(Modifier.background(if (ink) Tone.brand else Color.White.copy(.18f), RoundedCornerShape(Radius.button)).height(30.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Icon(icon, size = 12.dp, color = Color.White)
        Text(text, style = Type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = Color.White)
    }
}

/** One line in a list: categories, channels, menus and settings. [selected] keeps a quiet mark while focus is elsewhere. */
@Composable
fun Item(
    onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false, height: Dp = 40.dp, onHold: (() -> Unit)? = null, onFocus: () -> Unit = {},
    requester: FocusRequester = remember { FocusRequester() }, role: Role = Role.Button, label: String? = null, status: String? = null, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val state = remember { PressState() }
    Row(
        modifier.face(state, Radius.item, Focus.item, 26.dp, if (selected) Modifier.background(Color.White.copy(.17f), RoundedCornerShape(Radius.item)) else Modifier)
            .pressable(state, onClick, onHold, onFocus, enabled, role, label, status, requester)
            .fillMaxWidth().height(height).padding(horizontal = 12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) { CompositionLocalProvider(LocalInk provides state.focused) { content() } }
}

/** A picture that lifts, leans into the movement and catches the light when focused. */
@Composable
fun ArtCard(
    onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 160.dp, height: Dp = 90.dp, scale: Float = Focus.card, onHold: (() -> Unit)? = null,
    onFocus: () -> Unit = {}, label: String, status: String? = null, requester: FocusRequester = remember { FocusRequester() },
    caption: (@Composable (focused: Boolean) -> Unit)? = null, picture: @Composable BoxScope.() -> Unit,
) {
    val state = remember { PressState() }
    val size = focusScale(state.focused, scale)
    val fade = focusFade(state.focused)
    val calm = LocalCalm.current
    val direction = LocalDirection.current
    val lean = remember { Animatable(0f) }
    var way by remember { mutableStateOf(FocusDirection.Right) }
    LaunchedEffect(state.focused) {
        if (state.focused && !calm) { way = direction.value ?: return@LaunchedEffect; lean.snapTo(1f); lean.animateTo(0f, spring(.7f, 190f)) } else lean.snapTo(0f)
    }
    Column(modifier.width(width)) {
        Box(
            Modifier.size(width, height)
                .graphicsLayer {
                    val s = size.value * state.dip.value
                    scaleX = s; scaleY = s; cameraDistance = 9f
                    rotationY = lean.value * when (way) { FocusDirection.Right -> 9f; FocusDirection.Left -> -9f; else -> 0f }
                    rotationX = lean.value * when (way) { FocusDirection.Down -> -8f; FocusDirection.Up -> 8f; else -> 0f }
                }
                .then(if (state.focused) Modifier.lift(RoundedCornerShape(Radius.card), 36.dp, 18.dp, .5f) { fade.value } else Modifier)
                .pressable(state, onClick, onHold, onFocus, label = label, status = status, requester = requester)
                .clip(RoundedCornerShape(Radius.card))
                .drawWithContent {
                    drawContent()
                    val f = fade.value
                    val corner = Radius.card.toPx()
                    if (f > 0f) {
                        val center = Offset(this.size.width * (.35f + .25f * f), this.size.height * (.02f + .1f * f))
                        drawRect(Brush.radialGradient(listOf(Color.White.copy(.32f * f), Color.Transparent), center, this.size.width * .62f))
                    }
                    val line = (.6f + 1.6f * f).dp.toPx()
                    drawRoundRect(Color.White.copy(.14f + .8f * f), Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(this.size.width - line, this.size.height - line), CornerRadius(corner - line / 2), androidx.compose.ui.graphics.drawscope.Stroke(line))
                },
            content = picture,
        )
        if (caption != null) {
            val drop by animateDpAsState(if (state.focused) 8.dp else 0.dp, if (calm) snap() else tween(340, easing = EaseOut), label = "caption")
            Box(Modifier.padding(top = 8.dp).graphicsLayer { translationY = drop.toPx() }.clearAndSetSemantics { }) { caption(state.focused) }
        }
    }
}

@Composable
fun ChannelCard(name: String, logo: String?, now: String?, part: Float?, onClick: () -> Unit, modifier: Modifier = Modifier, missing: Boolean = false, onHold: (() -> Unit)? = null, onFocus: () -> Unit = {}, requester: FocusRequester = remember { FocusRequester() }) {
    val gone = stringResource(R.string.not_in_source)
    ArtCard(
        onClick, modifier, onHold = onHold, onFocus = onFocus, requester = requester, label = listOfNotNull(name, now).joinToString(", "), status = if (missing) gone else null,
        caption = { focused -> Text(if (missing) gone else now ?: name, style = Type.caption, color = Color.White.copy(if (focused) 1f else .74f), maxLines = 1) },
    ) {
        ChannelArt(name, logo, Modifier.fillMaxSize(), faded = missing)
        if (part != null && !missing) Progress(part, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 9.dp), plain = true)
    }
}

/** A movie or series in a row, with its name on the picture. */
@Composable
fun TitleCard(name: String, art: String?, part: Float?, onClick: () -> Unit, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null, onFocus: () -> Unit = {}, requester: FocusRequester = remember { FocusRequester() }) =
    ArtCard(onClick, modifier, onHold = onHold, onFocus = onFocus, label = name, requester = requester) {
        Artwork(art, name, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(FADE))
        Text(name, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = if (part != null) 19.dp else 10.dp), Type.row.copy(fontSize = 16.sp, lineHeight = 17.sp), maxLines = 2)
        if (part != null) Progress(part, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 9.dp))
    }

/** A movie or series in a grid, in the shape of a poster. The name is drawn only when there is no artwork, and always read aloud. */
@Composable
fun PosterCard(name: String, art: String?, part: Float?, watched: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, missing: Boolean = false, onHold: (() -> Unit)? = null, onFocus: () -> Unit = {}, requester: FocusRequester = remember { FocusRequester() }) {
    var shown by remember(art) { mutableStateOf(false) }
    val gone = stringResource(R.string.not_in_source)
    ArtCard(
        onClick, modifier, 120.dp, 168.dp, 1.09f, onHold, onFocus, name, if (missing) gone else if (watched) stringResource(R.string.watched) else null, requester,
        caption = { focused -> Text(if (missing) gone else name, style = Type.caption, color = Color.White.copy(if (focused) 1f else .74f), maxLines = 1) },
    ) {
        Artwork(art, name, Modifier.fillMaxSize().graphicsLayer { alpha = if (missing) .35f else 1f }) { shown = it }
        if (!shown) Text(name, Modifier.align(Alignment.BottomStart).padding(12.dp), Type.row.copy(fontSize = 16.sp, lineHeight = 18.sp), maxLines = 4)
        if (watched) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp).background(Tone.brand, CircleShape), Alignment.Center) { Icon(R.drawable.ic_check, size = 12.dp, color = Color.White) }
        if (part != null) Progress(part, Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 9.dp))
    }
}

private val FADE = Brush.verticalGradient(.3f to Color.Transparent, 1f to Color.Black.copy(.66f))

/** Holds the place of something that is still loading, in its final size. */
@Composable
fun Placeholder(modifier: Modifier, radius: Dp = Radius.card) = Spacer(modifier.background(Color.White.copy(.09f), RoundedCornerShape(radius)))

@Composable
fun LiveDot(modifier: Modifier = Modifier) = Canvas(modifier.size(7.dp)) { drawCircle(Tone.live) }

@Composable
fun Badge(text: String) = Text(text, Modifier.border(1.2.dp, (if (LocalInk.current) Tone.ink else Color.White).copy(.6f), RoundedCornerShape(3.5.dp)).padding(horizontal = 4.dp), Type.small.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1)

@Composable
fun Switch(on: Boolean) {
    val at by animateFloatAsState(if (on) 1f else 0f, if (LocalCalm.current) snap() else spring(.75f, 700f), label = "switch")
    val ink = LocalInk.current
    Canvas(Modifier.size(38.dp, 22.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(if (ink) Tone.ink.copy(.26f) else Color.White.copy(.26f), cornerRadius = r)
        if (at > 0f) drawRoundRect(Tone.brand, cornerRadius = r, alpha = at.coerceIn(0f, 1f))
        val knob = size.height / 2 - 2.5.dp.toPx()
        drawCircle(Color.White, knob, Offset(size.height / 2 + (size.width - size.height) * at, size.height / 2))
    }
}

data class NavTab(val label: String, @param:DrawableRes val icon: Int? = null)

/** Tabs in a glass pill. A white pill slides to the focused tab; moving along the bar opens each page. */
@Composable
fun AppBar(tabs: List<NavTab>, selected: Int, onSelect: (Int) -> Unit, sources: String, settings: String, onSources: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier, onDown: () -> Unit = {}, first: FocusRequester = remember { FocusRequester() }) {
    val states = remember(tabs.size) { List(tabs.size) { PressState() } }
    val requesters = remember(tabs.size) { List(tabs.size) { FocusRequester() } }
    val places = remember(tabs.size) { mutableStateMapOf<Int, Pair<Dp, Dp>>() }
    val focused = states.any { it.focused }
    val density = LocalDensity.current
    val calm = LocalCalm.current
    Box(modifier.fillMaxWidth().height(36.dp).focusRequester(first).onPreviewKeyEvent { e ->
        // The page fills the screen behind the bar, so a search for something below finds nothing.
        (e.key == Key.DirectionDown).also { if (it && e.type == KeyEventType.KeyDown) onDown() }
    }.focusProperties { onEnter = { requesters[selected.coerceIn(requesters.indices)].requestFocus() } }.focusGroup()) {
        Image(painterResource(R.drawable.airtime_mark), stringResource(R.string.airtime), Modifier.align(Alignment.CenterStart).size(39.5.dp, 36.dp))
        Box(Modifier.align(Alignment.Center).glass(18.dp)) {
            places[selected]?.let { (x, w) ->
                val move = if (calm) snap<Dp>() else tween(Motion.slide, easing = EaseOut)
                val left by animateDpAsState(x, move, label = "x")
                val width by animateDpAsState(w, move, label = "w")
                val fade = focusFade(focused)
                Box(
                    Modifier.offset(left).width(width).requiredHeight(40.dp).lift(RoundedCornerShape(20.dp), 20.dp, 8.dp, .34f) { fade.value }.drawBehind {
                        val rest = 2.dp.toPx()
                        if (fade.value < 1f) drawRoundRect(Color.White.copy(.24f), Offset(0f, rest), androidx.compose.ui.geometry.Size(size.width, size.height - 2 * rest), CornerRadius(size.height), alpha = 1f - fade.value)
                        if (fade.value > 0f) drawRoundRect(FocusWhite, cornerRadius = CornerRadius(size.height), alpha = fade.value)
                    },
                )
            }
            Row(Modifier.height(36.dp)) {
                tabs.forEachIndexed { i, tab ->
                    Box(
                        Modifier.onPlaced { with(density) { places[i] = it.positionInParent().x.toDp() to it.size.width.toDp() } }
                            .pressable(states[i], onDown, onFocus = { onSelect(i) }, role = Role.Tab, label = tab.label, requester = requesters[i]).fillMaxHeight().padding(horizontal = 17.dp),
                        Alignment.Center,
                    ) {
                        CompositionLocalProvider(LocalInk provides (focused && i == selected)) {
                            if (tab.icon != null) Icon(tab.icon) else Text(tab.label, style = Type.button, color = if (LocalInk.current) null else Color.White.copy(if (i == selected) 1f else .88f))
                        }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.CenterEnd), Arrangement.spacedBy(10.dp)) {
            IconButton(R.drawable.ic_layers, sources, onSources)
            IconButton(R.drawable.ic_settings, settings, onSettings)
        }
    }
}

/** Says what is empty or wrong, and offers what to do about it. */
@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) =
    Column(modifier.width(400.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Text(title, style = Type.row.copy(fontSize = 22.sp, lineHeight = 28.sp, textAlign = TextAlign.Center))
        Text(text, style = Type.body.copy(textAlign = TextAlign.Center), dim = true)
        action?.let { Box(Modifier.padding(top = 14.dp)) { it() } }
    }

/** The logo's bars move gently while a stream waits, and only after half a second. */
@Composable
fun Buffering(modifier: Modifier = Modifier) {
    var due by remember { mutableStateOf(false) }
    val phase = remember { Animatable(0f) }
    val calm = LocalCalm.current
    LaunchedEffect(Unit) {
        delay(Motion.bufferingAfter.toLong())
        due = true
        if (!calm) while (true) { phase.snapTo(0f); phase.animateTo(1f, tween(1300, easing = androidx.compose.animation.core.LinearEasing)) }
    }
    if (due) Canvas(modifier.size(48.dp, 44.dp)) {
        val unit = size.width / 68f
        listOf(0f to 62f, 18f to 46f, 36f to 30f, 54f to 14f).forEachIndexed { i, (x, full) ->
            val wave = if (calm) 1f else .72f + .28f * kotlin.math.sin((phase.value * 2 * Math.PI - i * .9)).toFloat()
            val h = maxOf(14f, full * wave) * unit
            drawRoundRect(Color.White, Offset(x * unit, (size.height - h) / 2), androidx.compose.ui.geometry.Size(14f * unit, h), CornerRadius(7f * unit))
        }
    }
}
