package app.airtime.design

import android.graphics.Bitmap
import android.os.Build
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * One background picture, prepared once: lightly blurred with its shade, deeply blurred, and the copy that glass shows.
 * Drawing them costs three plain images, so nothing is blurred while the user moves around.
 */
class Scene(val key: String, val clear: ImageBitmap, val soft: ImageBitmap, val glass: ImageBitmap)

private const val W = 960
private const val H = 540
private const val SMALL = 4 // The deep blurs are made at a quarter of the size.

object Pictures {
    /** Slow on purpose: call from a background thread. [wide] is false for posters, which are too narrow to fill a screen sharply. */
    fun scene(key: String, source: Bitmap, wide: Boolean = source.width > source.height * 1.2f): Scene {
        val base = cover(source, W, H)
        val tint = tint(base)
        val small = cover(base, W / SMALL, H / SMALL)
        if (wide) blur(base, 2.4f) else Canvas(base).drawBitmap(small.copy(Bitmap.Config.ARGB_8888, true).also { blur(it, 6f) }, null, Rect(0, 0, W, H), Paint(Paint.FILTER_BITMAP_FLAG))
        shade(base, tint, 1f)
        val glass = cover(base, W / SMALL, H / SMALL).also { blur(it, 6.5f); adjust(it, 1.7f, 1f) }
        blur(small, 9.5f)
        adjust(small, 1.5f, .62f)
        shade(small, tint, .35f)
        return Scene(key, base.shown(), small.shown(), glass.shown())
    }

    /** For a channel or title without a picture: two soft lights in colours of its own. */
    fun painted(seed: String): Bitmap {
        val (a, b) = if (seed == "Airtime") Color(0xFF3E7BFF) to Color(0xFF17338F) else colours(seed)
        val out = Bitmap.createBitmap(W / 2, H / 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        c.drawColor(ColorUtils.blendARGB(b.toArgb(), 0xFF05060A.toInt(), .74f))
        fun light(x: Float, y: Float, r: Float, color: Int, alpha: Int) = c.drawRect(0f, 0f, w, h, Paint().apply {
            shader = RadialGradient(x * w, y * h, r * w, ColorUtils.setAlphaComponent(color, alpha), ColorUtils.setAlphaComponent(color, 0), Shader.TileMode.CLAMP)
        })
        light(.78f, .16f, .62f, a.toArgb(), 150)
        light(.34f, .84f, .52f, b.toArgb(), 170)
        return out
    }

    private val PAIRS = listOf(
        0xFFFF7A59 to 0xFFB3263F, 0xFFFFB53D to 0xFFD9582B, 0xFF2FD0A0 to 0xFF0C5A6B, 0xFFF2A65A to 0xFFB5475C, 0xFF9FBF5A to 0xFF3F6B3A,
        0xFFA98BFF to 0xFF5B3BB0, 0xFF8D99A8 to 0xFF3B4452, 0xFF5AB0FF to 0xFF2456B8, 0xFFFF8FA3 to 0xFFA83268, 0xFF6FD3D0 to 0xFF2A6A8C,
    ).map { Color(it.first) to Color(it.second) }

    /** The same name always gets the same two colours. */
    fun colours(seed: String): Pair<Color, Color> = PAIRS[(seed.hashCode() * 31 ushr 4) % PAIRS.size]

    /** Sent to the graphics memory here, on a background thread, so the screen does not wait for it. */
    private fun Bitmap.shown() = ((if (Build.VERSION.SDK_INT >= 26) copy(Bitmap.Config.HARDWARE, false) else null) ?: this).asImageBitmap().also { it.prepareToDraw() }

    private fun cover(from: Bitmap, w: Int, h: Int): Bitmap {
        val scale = max(w / from.width.toFloat(), h / from.height.toFloat())
        val cw = min(from.width, (w / scale).roundToInt())
        val ch = min(from.height, (h / scale).roundToInt())
        // Posters keep their upper part, where the faces and titles are.
        val top = ((from.height - ch) * if (from.height > from.width) .2f else .5f).roundToInt()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // Halving in steps keeps a much larger picture from looking rough.
        var src = from
        var rect = Rect((from.width - cw) / 2, top, (from.width + cw) / 2, top + ch)
        while (rect.width() >= w * 2) {
            val half = Bitmap.createBitmap(rect.width() / 2, max(1, rect.height() / 2), Bitmap.Config.ARGB_8888)
            Canvas(half).drawBitmap(src, rect, Rect(0, 0, half.width, half.height), Paint(Paint.FILTER_BITMAP_FLAG))
            src = half
            rect = Rect(0, 0, half.width, half.height)
        }
        Canvas(out).drawBitmap(src, rect, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** A very dark colour from the picture itself, so the shade behind text belongs to it. */
    private fun tint(from: Bitmap): Int {
        val pixels = IntArray(W / 16 * (H / 16))
        val tiny = Bitmap.createScaledBitmap(from, W / 16, H / 16, true).also { it.getPixels(pixels, 0, it.width, 0, 0, it.width, it.height) }
        val hsl = FloatArray(3)
        var r = 0f; var g = 0f; var b = 0f; var sum = 0.01f
        pixels.forEachIndexed { i, p ->
            ColorUtils.colorToHSL(p, hsl)
            // Left and bottom count more: that is where the text sits.
            val weight = (.15f + hsl[1]) * (1f - i % tiny.width / (tiny.width * 1.3f)) * (.4f + i / tiny.width / tiny.height.toFloat())
            r += (p shr 16 and 255) * weight; g += (p shr 8 and 255) * weight; b += (p and 255) * weight; sum += weight
        }
        ColorUtils.RGBToHSL((r / sum).toInt(), (g / sum).toInt(), (b / sum).toInt(), hsl)
        return ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceIn(.1f, .66f), .085f))
    }

    private fun shade(on: Bitmap, tint: Int, strength: Float) {
        val c = Canvas(on)
        val w = on.width.toFloat()
        val h = on.height.toFloat()
        fun a(alpha: Float) = ColorUtils.setAlphaComponent(tint, (alpha * strength * 255).roundToInt())
        val none = ColorUtils.setAlphaComponent(tint, 0)
        val side = RadialGradient(0f, 0f, 1f, intArrayOf(a(.86f), a(.46f), none), floatArrayOf(0f, .46f, .78f), Shader.TileMode.CLAMP)
        side.setLocalMatrix(android.graphics.Matrix().apply { setScale(w * .62f, h * .92f); postTranslate(0f, h * .66f) })
        for (s in listOf(
            side,
            LinearGradient(0f, h, 0f, 0f, intArrayOf(a(.97f), a(.97f), a(.66f), none), floatArrayOf(0f, .04f, .24f, .46f), Shader.TileMode.CLAMP),
            LinearGradient(0f, 0f, 0f, h * .2f, (56 * strength).roundToInt() shl 24, 0, Shader.TileMode.CLAMP),
        )) c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = s })
    }

    private fun adjust(on: Bitmap, saturation: Float, light: Float) {
        val pixels = IntArray(on.width * on.height).also { on.getPixels(it, 0, on.width, 0, 0, on.width, on.height) }
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
            val grey = .213f * r + .715f * g + .072f * b
            fun f(v: Int) = ((grey + (v - grey) * saturation) * light).roundToInt().coerceIn(0, 255)
            pixels[i] = (255 shl 24) or (f(r) shl 16) or (f(g) shl 8) or f(b)
        }
        on.setPixels(pixels, 0, on.width, 0, 0, on.width, on.height)
    }

    /** Three box blurs look like a true Gaussian blur and cost the same for any [sigma]. */
    internal fun blur(on: Bitmap, sigma: Float) {
        val w = on.width
        val h = on.height
        var from = IntArray(w * h).also { on.getPixels(it, 0, w, 0, 0, w, h) }
        var to = IntArray(w * h)
        val radius = max(1, ((sigma * sigma * 4 + 1).let { kotlin.math.sqrt(it) } / 2).roundToInt())
        repeat(3) {
            pass(from, to, w, h, radius); from = to.also { to = from } // Each pass also turns the picture,
            pass(from, to, h, w, radius); from = to.also { to = from } // so both directions read memory in order.
        }
        on.setPixels(from, 0, w, 0, 0, w, h)
    }

    private fun pass(from: IntArray, to: IntArray, w: Int, h: Int, radius: Int) {
        val size = radius * 2 + 1
        val share = (1 shl 16) / size + 1
        for (y in 0 until h) {
            val row = y * w
            var r = 0; var g = 0; var b = 0
            for (i in -radius..radius) { val p = from[row + i.coerceIn(0, w - 1)]; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255 }
            for (x in 0 until w) {
                to[x * h + y] = (255 shl 24) or (min(255, r * share shr 16) shl 16) or (min(255, g * share shr 16) shl 8) or min(255, b * share shr 16)
                val out = from[row + max(0, x - radius)]
                val inn = from[row + min(w - 1, x + radius + 1)]
                r += (inn shr 16 and 255) - (out shr 16 and 255); g += (inn shr 8 and 255) - (out shr 8 and 255); b += (inn and 255) - (out and 255)
            }
        }
    }
}
