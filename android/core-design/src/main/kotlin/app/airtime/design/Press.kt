package app.airtime.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Where focus was in one layer of the screen, such as a page, a sheet or the player. When the layer is on top again, focus returns
 * there. If that item is gone, focus goes to the layer's first item instead, so it can never vanish.
 */
@Stable
class FocusMemory {
    val first = FocusRequester()
    internal var last: FocusRequester? = null
    /** While another layer covers this one. Compose may focus some item for a moment when that layer goes, which must not count. */
    internal var covered = false
    internal var lost by mutableIntStateOf(0)

    /** Focus returns here instead, for example to the channel that was watched last. */
    fun moveTo(item: FocusRequester) { last = item }

    /** Focus starts at the first item next time. */
    fun forget() { last = null }

    suspend fun restore() {
        val target = last
        repeat(40) { attempt ->
            withFrameNanos { }
            val place = if (covered) last else target
            val to = if (place != null && attempt < 6) place else first
            // The first request may only enter the group around it, which then picks its own item. The second one reaches the item.
            if (to.tryFocus() && (to === first || to.tryFocus())) { covered = false; if (place == null || attempt >= 6) last = first; return }
        }
        covered = false
    }
}

private fun FocusRequester.tryFocus() = try { requestFocus() } catch (_: IllegalStateException) { false }

val LocalFocusMemory = staticCompositionLocalOf { FocusMemory() }
/** The last direction pressed, so a card can lean into the movement. */
val LocalDirection = staticCompositionLocalOf<MutableState<FocusDirection?>> { mutableStateOf(null) }

/** Keeps focus inside one layer and brings it back. [active] is false while another layer covers it. */
@Composable
fun FocusLayer(memory: FocusMemory, active: Boolean, content: @Composable () -> Unit) {
    LaunchedEffect(active, memory.lost) { if (active) memory.restore() else memory.covered = true }
    CompositionLocalProvider(LocalFocusMemory provides memory, content = content)
}

@Stable
class PressState { var focused by mutableStateOf(false); val dip = Animatable(1f) }

/** OK, hold OK, touch and focus for anything that can be chosen. */
@Composable
fun Modifier.pressable(
    state: PressState,
    onClick: () -> Unit,
    onHold: (() -> Unit)? = null,
    onFocus: () -> Unit = {},
    enabled: Boolean = true,
    role: Role = Role.Button,
    label: String? = null,
    status: String? = null,
    requester: FocusRequester = remember { FocusRequester() },
): Modifier {
    val memory = LocalFocusMemory.current
    val scope = rememberCoroutineScope()
    DisposableEffect(memory) { onDispose { if (state.focused) { if (memory.last === requester) memory.last = null; memory.lost++ } } }
    return this
        .focusRequester(requester)
        .onFocusChanged { f ->
            if (f.isFocused == state.focused) return@onFocusChanged
            state.focused = f.isFocused
            if (f.isFocused) { if (!memory.covered) memory.last = requester; onFocus() }
        }
        .then(if (label != null || status != null) Modifier.semantics(mergeDescendants = true) { label?.let { contentDescription = it }; status?.let { stateDescription = it } } else Modifier)
        .combinedClickable(null, null, enabled = enabled, role = role, onLongClick = onHold, onClick = {
            scope.launch { state.dip.animateTo(.95f, tween(70)); state.dip.animateTo(1f, spring(.5f, 700f)) }
            onClick()
        })
}

/** The size of a focused item. A new press interrupts the old movement. */
@Composable
fun focusScale(focused: Boolean, size: Float): State<Float> =
    animateFloatAsState(if (focused) size else 1f, if (LocalCalm.current) snap() else spring(.62f, 480f), label = "focus")

@Composable
fun focusFade(focused: Boolean): State<Float> = animateFloatAsState(if (focused) 1f else 0f, if (LocalCalm.current) snap() else tween(160), label = "fade")

/** A soft shadow that only shows while [alpha] is above zero. The shadow itself is drawn once and reused. */
fun Modifier.lift(shape: androidx.compose.ui.graphics.Shape, radius: Dp, down: Dp, strength: Float, alpha: () -> Float): Modifier =
    dropShadow(shape) { this.radius = radius.toPx(); offset = androidx.compose.ui.geometry.Offset(0f, down.toPx()); color = Color.Black; this.alpha = strength * alpha() }

/** Moves focus out of a text field, which otherwise keeps Up and Down for itself and traps a remote. */
@Composable
fun Modifier.leaveWithArrows(): Modifier {
    val focus = LocalFocusManager.current
    return onPreviewKeyEvent { event ->
        val direction = when (event.key) { Key.DirectionDown -> FocusDirection.Down; Key.DirectionUp -> FocusDirection.Up; else -> return@onPreviewKeyEvent false }
        event.type != KeyEventType.KeyDown || focus.moveFocus(direction)
    }
}

/**
 * Fades everything inside by itself. The usual way draws the whole area to a separate buffer first, which is slow on small TV chips
 * when half the screen is dimmed.
 */
fun Modifier.fade(alpha: () -> Float): Modifier = graphicsLayer { this.alpha = alpha(); compositingStrategy = CompositingStrategy.ModulateAlpha }
