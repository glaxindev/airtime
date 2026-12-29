// Generated from shared/tokens/tokens.json by generate.mjs. Do not edit.
package app.airtime.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class AirtimeColors(
    val bg: Color,
    val surface: Color,
    val raised: Color,
    val text: Color,
    val textMuted: Color,
    val brand: Color,
    val onBrand: Color,
    val brandText: Color,
    val focus: Color,
    val focusGap: Color,
    val live: Color,
    val onLive: Color,
    val ink: Color,
    val brandLight: Color,
)

val DarkColors = AirtimeColors(
    bg = Color(0xFF07080A),
    surface = Color(0xFF15171A),
    raised = Color(0xFF1F2226),
    text = Color(0xFFFFFFFF),
    textMuted = Color(0xFFABAEB3),
    brand = Color(0xFF2563FF),
    onBrand = Color(0xFFFFFFFF),
    brandText = Color(0xFF7AA5FF),
    focus = Color(0xFFFFFFFF),
    focusGap = Color(0xFF0B0C0E),
    live = Color(0xFFFF5A4F),
    onLive = Color(0xFF0B0C0E),
    ink = Color(0xFF0C0D10),
    brandLight = Color(0xFF6F9BFF),
)

/** [spacing] is in em. */
data class TypeSize(val size: TextUnit, val line: TextUnit, val weight: Int, val spacing: Float)

object TvType {
    val hero = TypeSize(48.sp, 51.sp, 700, -0.032f)
    val player = TypeSize(32.sp, 38.sp, 700, -0.028f)
    val title = TypeSize(27.sp, 32.sp, 700, -0.028f)
    val row = TypeSize(18.sp, 22.sp, 700, -0.02f)
    val button = TypeSize(15.sp, 20.sp, 600, -0.008f)
    val body = TypeSize(14.sp, 19.sp, 500, -0.008f)
    val caption = TypeSize(13.sp, 17.sp, 500, -0.008f)
    val small = TypeSize(12.sp, 15.sp, 500, -0.004f)
}

object Radius {
    val card = 9.dp
    val button = 10.dp
    val item = 12.dp
    val preview = 16.dp
    val panel = 20.dp
}

object Space {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 24.dp
    val s6 = 32.dp
    val s7 = 48.dp
    val s8 = 64.dp
}

object TvCanvas {
    val side = 48.dp
    val edge = 27.dp
}

/** Milliseconds. */
object Motion {
    const val focus = 280
    const val slide = 380
    const val page = 350
    const val scroll = 550
    const val picture = 800
    const val panel = 420
    const val controls = 5000
    const val bufferingAfter = 500
    const val previewAfter = 1000
}

object Focus {
    const val card = 1.13f
    const val button = 1.08f
    const val item = 1.045f
    val ring = 2.dp
}

val MinTouch = 48.dp
