package app.airtime.design

import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

val EaseOut = CubicBezierEasing(.22f, 1f, .36f, 1f)

/** What the whole app is drawn on. A new picture always fades in over the old one, so the screen never dips to black. */
@Stable
class BackdropState {
    internal class Layer(val scene: Scene) { val fade = Animatable(0f) }

    internal val layers = mutableStateListOf<Layer>()
    internal val depth = Animatable(0f)
    internal val drift = Animatable(1f)
    /** Deep blur, used on Live, in lists and in settings. */
    var deep by mutableStateOf(false)
    var scene by mutableStateOf<Scene?>(null)

    internal suspend fun follow(scene: Scene, calm: Boolean) {
        if (layers.lastOrNull()?.scene?.key == scene.key) return
        val layer = Layer(scene)
        if (layers.isEmpty()) layer.fade.snapTo(1f)
        layers += layer
        coroutineScope {
            if (!calm) launch { drift.snapTo(1.05f); drift.animateTo(1f, tween(5000, easing = CubicBezierEasing(.16f, .8f, .3f, 1f))) }
            layer.fade.animateTo(1f, if (calm) tween(200) else tween(Motion.picture, easing = FastOutSlowInEasing))
            while (layers.first() !== layer) layers.removeAt(0)
        }
    }
}

val LocalBackdrop = staticCompositionLocalOf<BackdropState?> { null }

@Composable
fun Backdrop(state: BackdropState, modifier: Modifier = Modifier) {
    val calm = LocalCalm.current
    LaunchedEffect(state.scene, calm) { state.scene?.let { state.follow(it, calm) } }
    LaunchedEffect(state.deep) { state.depth.animateTo(if (state.deep) 1f else 0f, tween(500)) }
    Box(
        modifier.fillMaxSize().drawBehind {
            val depth = state.depth.value
            if (depth < 1f) {
                val zoom = 1.015f * state.drift.value
                withTransform({ scale(zoom, zoom) }) { state.layers.forEach { image(it.scene.clear, it.fade.value) } }
            }
            if (depth > 0f) state.layers.forEach { image(it.scene.soft, it.fade.value * depth) }
        },
    )
}

private fun DrawScope.image(image: ImageBitmap, alpha: Float) =
    drawImage(image, dstSize = IntSize(size.width.toInt() + 1, size.height.toInt() + 1), alpha = alpha, filterQuality = FilterQuality.Low)

/**
 * Glass over the background picture. It draws the part of the blurred copy that lies behind it, then light on top.
 * Over a video there is nothing to copy, so [dark] glass is drawn denser there.
 */
fun Modifier.glass(radius: Dp, dark: Boolean = false, overVideo: Boolean = false): Modifier = this then GlassElement(radius, dark, overVideo)

private data class GlassElement(val radius: Dp, val dark: Boolean, val overVideo: Boolean) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(radius, dark, overVideo)
    override fun update(node: GlassNode) { node.radius = radius; node.dark = dark; node.overVideo = overVideo }
}

private class GlassNode(var radius: Dp, var dark: Boolean, var overVideo: Boolean) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var at by mutableStateOf(Offset.Zero)
    private var root by mutableStateOf(Size.Zero)
    private val paints = HashMap<ImageBitmap, Paint>()
    private val matrix = Matrix()

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val top = coordinates.positionInRoot()
        if (top != at) at = top
        var r = coordinates
        while (true) r = r.parentLayoutCoordinates ?: break
        val size = Size(r.size.width.toFloat(), r.size.height.toFloat())
        if (size != root) root = size
    }

    /** The picture is drawn through a shader that is moved to line up with the background. */
    private fun DrawScope.behind(image: ImageBitmap, corner: Float, alpha: Float) {
        val paint = paints.getOrPut(image) { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) } }
        matrix.setScale(root.width / image.width, root.height / image.height)
        matrix.postTranslate(-at.x, -at.y)
        paint.shader.setLocalMatrix(matrix)
        paint.alpha = (alpha * 255).toInt()
        drawContext.canvas.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, corner, corner, paint)
    }

    override fun ContentDrawScope.draw() {
        val corner = CornerRadius(minOf(radius.toPx(), size.minDimension / 2))
        val back = currentValueOf(LocalBackdrop)
        if (overVideo || back == null || back.layers.isEmpty()) {
            drawRoundRect(if (overVideo) Color(0xD914151A) else Color(0xFF1B1D22), cornerRadius = corner)
        } else {
            val depth = back.depth.value
            back.layers.forEach { l ->
                if (depth < 1f) behind(l.scene.glass, corner.x, l.fade.value)
                if (depth > 0f) behind(l.scene.soft, corner.x, l.fade.value * depth)
            }
            if (paints.size > 6) paints.keys.retainAll(back.layers.flatMap { listOf(it.scene.glass, it.scene.soft) }.toSet())
        }
        drawRoundRect(if (overVideo) VIDEO else if (dark) DARK else LIGHT, cornerRadius = corner)
        val line = .8.dp.toPx()
        drawRoundRect(EDGE, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(corner.x - line / 2), style = Stroke(line))
        drawContent()
    }

    private companion object {
        val LIGHT = Brush.verticalGradient(listOf(Color.White.copy(.2f), Color.White.copy(.11f)))
        val DARK = Brush.verticalGradient(listOf(Color(0x6B141418), Color(0x8F141418)))
        val VIDEO = Brush.verticalGradient(listOf(Color.White.copy(.09f), Color.White.copy(.03f)))
        val EDGE = Brush.verticalGradient(0f to Color.White.copy(.38f), .22f to Color.White.copy(.13f), 1f to Color.White.copy(.1f))
    }
}
