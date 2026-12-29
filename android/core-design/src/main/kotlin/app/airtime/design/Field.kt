package app.airtime.design

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A line of text to fill in. Focus only rests on it; OK opens the keyboard. So moving past a field never brings the keyboard up,
 * and the direction pad is never trapped inside the text.
 */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, secret: Boolean = false, @DrawableRes icon: Int? = null, height: Dp = 48.dp,
    keyboard: KeyboardType = KeyboardType.Text, requester: FocusRequester = remember { FocusRequester() }, action: ImeAction = ImeAction.Next, onDone: () -> Unit = {},
) {
    var editing by remember { mutableStateOf(false) }
    val state = remember { PressState() }
    val focus = LocalFocusManager.current
    val inner = remember { FocusRequester() }
    /** The text line had focus, so losing it means the user moved on. */
    var had by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(TextFieldValue(value)) }
    if (text.text != value) text = TextFieldValue(value, TextRange(value.length))
    fun finish(done: Boolean) { editing = false; try { requester.requestFocus() } catch (_: IllegalStateException) { }; if (done) { onDone(); if (action == ImeAction.Next) focus.moveFocus(FocusDirection.Down) } }
    LaunchedEffect(editing) { if (editing) inner.requestFocus() }
    BackHandler(editing) { finish(false) }
    val shape = RoundedCornerShape(Radius.item)
    val shown = secretOr(secret && !editing)
    Row(
        modifier.glass(Radius.item, dark = !state.focused)
            .then(if (editing) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .onKeyEvent { e ->
                // A real keyboard can type at once, also while the text line is still opening.
                val c = e.utf16CodePoint
                if (had || e.type != KeyEventType.KeyDown || c <= 32 || c > 0xFFFF) false else {
                    // Added to the newest text, as the next letter can arrive before the screen is drawn again.
                    val next = text.text + c.toChar()
                    text = TextFieldValue(next, TextRange(next.length))
                    onChange(next)
                    editing = true
                    true
                }
            }
            .pressable(state, { editing = true }, label = if (value.isEmpty()) label else label + ", " + if (secret) "•".repeat(value.length) else value, requester = requester)
            .then(if (state.focused && !editing) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .fillMaxWidth().height(height).padding(horizontal = 16.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalInk provides false) {
            icon?.let { Icon(it) }
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(label, style = Type.button, dim = true, maxLines = 1)
                if (!editing) Text(shown.filter(androidx.compose.ui.text.AnnotatedString(value)).text.text, style = Type.button, maxLines = 1)
                else BasicTextField(
                    text, { if (it.text != text.text) onChange(it.text); text = it }, Modifier.fillMaxWidth().focusRequester(inner).leaveWithArrows().onFocusChanged { if (it.isFocused) had = true else if (had) { had = false; editing = false } },
                    textStyle = Type.button.copy(color = Color.White), singleLine = true, cursorBrush = SolidColor(Tone.brandLight),
                    keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else keyboard, imeAction = action, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions { finish(true) },
                )
            }
        }
    }
}

private fun secretOr(secret: Boolean) = if (secret) PasswordVisualTransformation() else VisualTransformation.None
