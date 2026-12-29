// Generated from shared/tokens/tokens.json by generate.mjs. Do not edit.
package app.airtime.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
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
)

val DarkColors = AirtimeColors(
    bg = Color(0xFF0B0C0E),
    surface = Color(0xFF15171A),
    raised = Color(0xFF1F2226),
    text = Color(0xFFF4F5F6),
    textMuted = Color(0xFFA4A9B0),
    brand = Color(0xFF2563FF),
    onBrand = Color(0xFFFFFFFF),
    brandText = Color(0xFF7AA5FF),
    focus = Color(0xFFFFFFFF),
    focusGap = Color(0xFF0B0C0E),
    live = Color(0xFFFF5A4F),
    onLive = Color(0xFF0B0C0E),
)

val LightColors = AirtimeColors(
    bg = Color(0xFFF6F7F8),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFFFFFFF),
    text = Color(0xFF14161A),
    textMuted = Color(0xFF565C66),
    brand = Color(0xFF2563FF),
    onBrand = Color(0xFFFFFFFF),
    brandText = Color(0xFF2563FF),
    focus = Color(0xFF14161A),
    focusGap = Color(0xFFFFFFFF),
    live = Color(0xFFFF5A4F),
    onLive = Color(0xFF0B0C0E),
)

data class TypeSize(val size: androidx.compose.ui.unit.TextUnit, val line: androidx.compose.ui.unit.TextUnit, val weight: Int)
data class TypeScale(val headline: TypeSize, val title: TypeSize, val body: TypeSize, val small: TypeSize)

val TvType = TypeScale(
    headline = TypeSize(40.sp, 46.sp, 600),
    title = TypeSize(24.sp, 30.sp, 600),
    body = TypeSize(18.sp, 24.sp, 500),
    small = TypeSize(14.sp, 19.sp, 400),
)

val PhoneType = TypeScale(
    headline = TypeSize(28.sp, 34.sp, 600),
    title = TypeSize(20.sp, 26.sp, 600),
    body = TypeSize(16.sp, 22.sp, 500),
    small = TypeSize(13.sp, 18.sp, 400),
)

object Radius {
    val card = 12.dp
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
    const val focus = 160
    const val launch = 320
    const val details = 280
    const val channel = 200
    const val panel = 220
    const val favourite = 160
    const val loading = 200
    const val bufferingAfter = 500
    const val previewAfter = 1000
}

object Focus {
    const val scale = 1.06f
    val ring = 3.dp
}

val MinTouch = 48.dp
