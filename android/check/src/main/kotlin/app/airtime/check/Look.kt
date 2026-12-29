package app.airtime.check

import androidx.compose.ui.graphics.Color
import app.airtime.design.DarkColors
import app.airtime.design.Type

/** The test screens keep a plain look of their own. */
object Airtime {
    val colors = DarkColors
    val type = Look
}

object Look {
    val headline = Type.player.copy(color = Color.White)
    val title = Type.title.copy(color = Color.White)
    val body = Type.button.copy(color = Color.White)
    val small = Type.caption.copy(color = DarkColors.textMuted)
}
