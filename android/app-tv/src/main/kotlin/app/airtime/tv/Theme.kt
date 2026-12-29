package app.airtime.tv

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object Colors {
    val bg = Color(0xFF0B0C0E)
    val surface = Color(0xFF15171A)
    val raised = Color(0xFF1F2226)
    val text = Color(0xFFF4F5F6)
    val muted = Color(0xFFA4A9B0)
    val brand = Color(0xFF2563FF)
    val brandText = Color(0xFF7AA5FF)
    val focus = Color(0xFFFFFFFF)
    val live = Color(0xFFFF5A4F)
}

private val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

object Type {
    val headline = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 46.sp, color = Colors.text)
    val title = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, color = Colors.text)
    val body = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp, color = Colors.text)
    val small = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp, color = Colors.muted)
}

@Composable
fun AirtimeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Colors.brand, onPrimary = Color.White, background = Colors.bg, onBackground = Colors.text,
            surface = Colors.surface, onSurface = Colors.text, border = Colors.focus,
        ),
        content = content,
    )
}
