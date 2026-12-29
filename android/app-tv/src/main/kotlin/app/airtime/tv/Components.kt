package app.airtime.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface

/** One focusable row. White ring on focus, solid blue when selected. */
@Composable
fun FocusRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    round: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (round) 50 else 12)
    // Surface only learns about focus from events, and misses focus it receives while a screen opens.
    var focused by remember { mutableStateOf(false) }
    val ring = Border(BorderStroke(3.dp, Colors.focus), shape = shape)
    val color = if (selected) Colors.brand else if (focused) Colors.raised else Colors.surface
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.onFocusChanged { focused = it.hasFocus },
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.98f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = color, contentColor = Colors.text,
            focusedContainerColor = if (selected) Colors.brand else Colors.raised, focusedContentColor = Color.White,
            pressedContainerColor = if (selected) Colors.brand else Colors.raised, pressedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(border = if (focused) ring else Border.None, focusedBorder = ring),
    ) {
        Row(
            Modifier.padding(horizontal = if (round) 22.dp else 16.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Moves focus here when a screen opens, once the old screen has gone. */
@Composable
fun FocusOnOpen(target: FocusRequester) = LaunchedEffect(target) {
    do withFrameNanos { } while (!target.requestFocus())
}
