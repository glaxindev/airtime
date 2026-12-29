package app.airtime.tv

import android.app.Activity
import android.app.ActivityManager
import android.provider.Settings.Global
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airtime.design.AirtimeTheme
import app.airtime.design.Backdrop
import app.airtime.design.DarkColors
import app.airtime.design.EaseOut
import app.airtime.design.FocusLayer
import app.airtime.design.LocalBackdrop
import app.airtime.design.LocalCalm
import app.airtime.design.LocalDirection
import app.airtime.design.Scenes
import app.airtime.tv.screens.AddSourceScreen
import app.airtime.tv.screens.BrowseScreen
import app.airtime.tv.screens.DetailsScreen
import app.airtime.tv.screens.MainScreen
import app.airtime.tv.screens.PhoneScreen
import app.airtime.tv.screens.PlayerScreen
import app.airtime.tv.screens.SettingsScreen
import app.airtime.tv.screens.Sheet
import app.airtime.tv.screens.SourcesScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** False for a screen that lies under another one. */
val LocalTop = staticCompositionLocalOf { true }
/** Seconds since 1970, moving on every half minute, for progress bars and times. */
val LocalClock = staticCompositionLocalOf { 0L }

@Composable
fun App(app: AppModel, direction: MutableState<FocusDirection?>) {
    val context = LocalContext.current
    val choices by app.choices.collectAsStateWithLifecycle()
    // Slow devices and people who turned animations off get plain, quick changes.
    val quiet = remember { Global.getFloat(context.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f) == 0f || context.getSystemService(ActivityManager::class.java).isLowRamDevice }
    var clock by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); clock = System.currentTimeMillis() / 1000 } }
    LaunchedEffect(Unit) {
        snapshotFlow { app.picture }.collectLatest { (url, seed) ->
            if (app.backdrop.scene != null) delay(160) // Passing over cards quickly loads nothing.
            app.backdrop.scene = Scenes.load(context, url, seed)
        }
    }

    // The picture covers the whole screen, so nothing is painted under it once it is there.
    val bare = app.backdrop.scene != null
    LaunchedEffect(bare) { if (bare) (context as? Activity)?.window?.setBackgroundDrawable(null) }
    BoxWithConstraints(if (bare) Modifier.fillMaxSize() else Modifier.fillMaxSize().background(DarkColors.bg)) {
        // The layout is always 960 by 540, whatever density the TV reports. Larger text is respected up to a point.
        val density = LocalDensity.current
        val fitted = remember(constraints, density) { Density(minOf(constraints.maxWidth / 960f, constraints.maxHeight / 540f), density.fontScale.coerceIn(1f, 1.12f)) }
        CompositionLocalProvider(LocalDensity provides fitted, LocalDirection provides direction, LocalBackdrop provides app.backdrop, LocalClock provides clock) {
            AirtimeTheme(calm = quiet || choices?.reducedMotion == true) {
                val shown = app.stack.indexOfLast { it.screen !is Screen.Sheet }
                if (app.stack.getOrNull(shown)?.screen != Screen.Player) Backdrop(app.backdrop)
                app.stack.forEachIndexed { i, layer -> key(layer) { Page(layer, i == app.stack.lastIndex, i >= shown) { Content(app, layer.screen) } } }
            }
        }
    }
}

@Composable
private fun Page(layer: Layer, top: Boolean, visible: Boolean, content: @Composable () -> Unit) {
    val calm = LocalCalm.current
    val shown = remember { Animatable(0f) }
    val active by rememberUpdatedState(top)
    LaunchedEffect(visible) { if (visible) shown.animateTo(1f, tween(if (calm) 120 else 320, easing = EaseOut)) else shown.animateTo(0f, tween(if (calm) 100 else 200)) }
    FocusLayer(layer.focus, top) {
        CompositionLocalProvider(LocalTop provides visible) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        alpha = shown.value
                        when {
                            calm || layer.screen == Screen.Player -> Unit
                            layer.screen is Screen.Sheet -> translationX = (1f - shown.value) * 60.dp.toPx()
                            else -> { val s = if (visible) .965f + .035f * shown.value else 1.04f - .04f * shown.value; scaleX = s; scaleY = s }
                        }
                    }
                    .then(if (top) Modifier else Modifier.clearAndSetSemantics { })
                    // Focus cannot slip into a screen below, or out of the one on top.
                    .focusProperties { onEnter = { if (!active) cancelFocusChange() }; onExit = { if (active) cancelFocusChange() } }
                    .focusGroup(),
            ) { content() }
        }
    }
}

@Composable
private fun Content(app: AppModel, screen: Screen) {
    val source = app.source
    when (screen) {
        Screen.Sources -> SourcesScreen(app)
        is Screen.AddSource -> AddSourceScreen(app, screen.edit, screen.way)
        Screen.Phone -> PhoneScreen(app)
        Screen.Settings -> SettingsScreen(app)
        Screen.Main -> if (source != null) MainScreen(app, source)
        is Screen.Browse -> if (source != null) BrowseScreen(app, source, screen.type, screen.group)
        is Screen.Details -> if (source != null) DetailsScreen(app, source, screen.item)
        is Screen.Sheet -> Sheet(screen)
        Screen.Player -> app.watch?.let { PlayerScreen(app, it) }
    }
}
