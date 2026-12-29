package app.airtime.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

data class TextStyles(val headline: TextStyle, val title: TextStyle, val body: TextStyle, val small: TextStyle)

private fun TypeSize.style(color: Color) = TextStyle(fontFamily = Figtree, fontWeight = FontWeight(weight), fontSize = size, lineHeight = line, color = color)

private val LocalColors = staticCompositionLocalOf { DarkColors }
private val LocalStyles = staticCompositionLocalOf<TextStyles> { error("Use AirtimeTheme") }

object Airtime {
    val colors: AirtimeColors @Composable get() = LocalColors.current
    val type: TextStyles @Composable get() = LocalStyles.current
}

/** The TV app is always dark. The phone app passes [light] when the user chooses it. */
@Composable
fun AirtimeTheme(tv: Boolean, light: Boolean = false, content: @Composable () -> Unit) {
    val colors = if (light && !tv) LightColors else DarkColors
    val styles = remember(tv, colors) {
        val scale = if (tv) TvType else PhoneType
        TextStyles(scale.headline.style(colors.text), scale.title.style(colors.text), scale.body.style(colors.text), scale.small.style(colors.textMuted))
    }
    CompositionLocalProvider(LocalColors provides colors, LocalStyles provides styles, content = content)
}
