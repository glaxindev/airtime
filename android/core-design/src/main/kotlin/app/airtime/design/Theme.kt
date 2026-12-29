package app.airtime.design

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em

private val Inter = FontFamily(Font(R.font.inter_medium, FontWeight.Medium), Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold))
/** Drawn for large sizes, with tighter shapes. */
private val InterDisplay = FontFamily(Font(R.font.inter_display, FontWeight.Bold))

private fun TypeSize.style(family: FontFamily = Inter) = TextStyle(
    fontFamily = family, fontWeight = FontWeight(weight), fontSize = size, lineHeight = line, letterSpacing = spacing.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

object Type {
    val hero = TvType.hero.style(InterDisplay)
    val player = TvType.player.style(InterDisplay)
    val title = TvType.title.style(InterDisplay)
    val row = TvType.row.style()
    val button = TvType.button.style()
    val body = TvType.body.style()
    val caption = TvType.caption.style()
    val small = TvType.small.style()
    /** Times and counters, so digits do not jump. */
    val digits = small.copy(fontFeatureSettings = "tnum")
}

/** Colours on pictures and glass are white or black with some see-through, so they suit any picture. */
object Tone {
    val text = Color.White
    val dim = Color.White.copy(alpha = .7f)
    val ink = DarkColors.ink
    val inkDim = DarkColors.ink.copy(alpha = .66f)
    val live = DarkColors.live
    val warn = Color(0xFFFFC27A)
    val brand = DarkColors.brand
    val brandLight = DarkColors.brandLight
}

/** What text and icons are drawn in. Dark inside a focused white item, white elsewhere. */
val LocalInk = compositionLocalOf { false }
/** True when the user or the device asks for less motion, or the device is slow. */
val LocalCalm = staticCompositionLocalOf { false }

@Composable
fun Text(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.body, dim: Boolean = false, color: Color? = null, maxLines: Int = Int.MAX_VALUE) {
    val ink = LocalInk.current
    val shown = color ?: if (ink) { if (dim) Tone.inkDim else Tone.ink } else if (dim) Tone.dim else Tone.text
    BasicText(text, modifier, style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, color = ColorProducer { shown })
}

@Composable
fun AirtimeTheme(calm: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(LocalCalm provides calm, content = content)
