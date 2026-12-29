package app.airtime.design

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Prepared background pictures. The last few are kept, because people move back and forth. */
object Scenes {
    private const val KEEP = 5
    private val kept = object : LinkedHashMap<String, Scene>(8, .75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Scene>) = size > KEEP
    }

    fun ready(key: String): Scene? = synchronized(kept) { kept[key] }
    fun trim() = synchronized(kept) { kept.clear() }

    /** The picture at [url], or one of the app's own when there is none or it fails. [seed] is the name of a page, or of a channel or title. */
    suspend fun load(context: Context, url: String?, seed: String): Scene {
        val own = Pictures.own(seed)
        val key = url ?: "own:$own"
        ready(key)?.let { return it }
        return withContext(Dispatchers.Default) {
            val picture = url?.let {
                val request = ImageRequest.Builder(context).data(it).size(960, 540).allowHardware(false).build()
                (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
            }
            val scene = if (picture != null) Pictures.scene(key, picture) else ready("own:$own") ?: Pictures.scene("own:$own", BitmapFactory.decodeResource(context.resources, own, BitmapFactory.Options().apply { inScaled = false }), wide = true)
            // A failed picture is not kept under its address, so it is tried again next time.
            scene.also { synchronized(kept) { kept[it.key] = it } }
        }
    }
}

/** Up to two letters for a small square: "Harbor One" is HO, "Lantern" is La. */
fun initials(name: String): String {
    val words = name.split(' ').filter { it.isNotEmpty() && it[0].isLetterOrDigit() }
    return if (words.size > 1) "${words[0].first().uppercase()}${words[1].first().uppercase()}" else words.firstOrNull()?.take(2) ?: "?"
}

private fun gradient(seed: String, colours: Pair<Color, Color>) = Modifier.drawBehind {
    drawRect(Brush.linearGradient(listOf(colours.first, colours.second), Offset(size.width * .1f, 0f), Offset(size.width * .9f, size.height)))
}

/** A channel's logo on a quiet tile, or its name on its own two colours when there is no logo. */
@Composable
fun ChannelArt(name: String, logo: String?, modifier: Modifier = Modifier, small: Boolean = false, faded: Boolean = false) {
    var shown by remember(logo) { mutableStateOf(false) }
    val colours = remember(name) { if (faded) Color(0xFF4A4E55) to Color(0xFF2B2E33) else Pictures.colours(name) }
    Box(modifier.then(if (shown) Modifier.drawBehind { drawRect(PLATE); drawRect(Brush.radialGradient(listOf(Color(0xFF727985), Color(0x00727985)), radius = size.width * .62f)) } else gradient(name, colours)), Alignment.Center) {
        if (!shown) {
            val text = if (small) initials(name) else name
            val size = if (small) 15 else if (name.length <= 10) 24 else if (name.length <= 18) 19 else 16
            Text(text, Modifier.padding(horizontal = if (small) 2.dp else 12.dp), Type.row.copy(fontSize = size.sp, lineHeight = (size * 1.08f).sp, letterSpacing = if (small) (-.03).em else (-.04).em, textAlign = TextAlign.Center), color = Color.White.copy(if (faded) .6f else 1f), maxLines = 2)
        }
        if (logo != null) AsyncImage(logo, null, Modifier.fillMaxSize().padding(if (small) 5.dp else 18.dp), onState = { shown = it is AsyncImagePainter.State.Success }, contentScale = ContentScale.Fit)
    }
}

/** Artwork that fills its space. Without artwork it shows the title's own colours; the caller draws the name. */
@Composable
fun Artwork(url: String?, seed: String, modifier: Modifier = Modifier, onShown: (Boolean) -> Unit = {}) {
    val colours = remember(seed) { Pictures.colours(seed).let { (a, b) -> lerpDark(a) to lerpDark(b) } }
    Box(modifier.then(gradient(seed, colours))) {
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), onState = { onShown(it is AsyncImagePainter.State.Success) }, alignment = BiasAlignment(0f, -.45f), contentScale = ContentScale.Crop)
    }
}

private fun lerpDark(c: Color) = androidx.compose.ui.graphics.lerp(c, Color(0xFF0B0D12), .42f)
/** Logos come in black and in white. A light in the middle keeps both readable. */
private val PLATE = Brush.verticalGradient(listOf(Color(0xFF343942), Color(0xFF22252B)))

@Composable
fun Progress(part: Float, modifier: Modifier = Modifier, plain: Boolean = false, height: Dp = 3.5.dp) {
    val ink = LocalInk.current
    Box(modifier.then(Modifier.drawBehind {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(if (ink) Tone.ink.copy(.16f) else if (plain) Color.Black.copy(.26f) else Color.White.copy(.3f), cornerRadius = r)
        val w = size.width * part.coerceIn(0f, 1f)
        val full = androidx.compose.ui.geometry.Size(maxOf(w, size.height), size.height)
        if (plain) drawRoundRect(Color.White, size = full, cornerRadius = r)
        else drawRoundRect(Brush.horizontalGradient(listOf(Tone.brand, Tone.brandLight), 0f, full.width), size = full, cornerRadius = r)
    }.fillMaxWidthAt(height)))
}


