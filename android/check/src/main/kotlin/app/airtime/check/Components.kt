package app.airtime.check

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.airtime.design.Airtime
import app.airtime.design.Focus
import app.airtime.design.MinTouch
import app.airtime.design.Radius

@Composable
fun Text(text: String, modifier: Modifier = Modifier, style: TextStyle, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip) =
    BasicText(text, modifier, style, maxLines = maxLines, overflow = overflow)

/** One row for the remote and for touch. White ring on focus, solid blue when selected. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    round: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = Airtime.colors
    val shape = if (round) RoundedCornerShape(50) else RoundedCornerShape(Radius.card)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(Focus.ring, colors.focus, shape) else Modifier)
            .clip(shape)
            .background(if (selected) colors.brand else if (focused) colors.raised else colors.surface)
            .combinedClickable(interactionSource = null, indication = null, role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = MinTouch)
            .padding(horizontal = if (round) 22.dp else 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A text field keeps Up and Down for itself, which traps a remote inside it. This lets it leave. */
@Composable
fun Modifier.leaveWithArrows(): Modifier {
    val focus = LocalFocusManager.current
    return onPreviewKeyEvent { event ->
        val direction = when (event.key) { Key.DirectionDown -> FocusDirection.Down; Key.DirectionUp -> FocusDirection.Up; else -> return@onPreviewKeyEvent false }
        event.type != KeyEventType.KeyDown || focus.moveFocus(direction)
    }
}

/** Moves focus here when a screen opens, once the old screen has gone. */
@Composable
fun FocusOnOpen(target: FocusRequester) = LaunchedEffect(target) {
    do withFrameNanos { } while (!target.requestFocus())
}
