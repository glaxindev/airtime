package app.airtime.tv

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.focus.FocusDirection

class MainActivity : ComponentActivity() {
    private val app by viewModels<AppModel>()
    private val direction = mutableStateOf<FocusDirection?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            App(app, direction)
            BackHandler { if (!app.back()) finish() }
        }
        if (savedInstanceState == null) openSample(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); openSample(intent) }

    /** `adb shell am start -n app.airtime.player/app.airtime.tv.MainActivity --es sample demo` opens a mock provider's library. */
    private fun openSample(intent: Intent) {
        if (BuildConfig.TEST_SERVER.isNotEmpty()) intent.getStringExtra("sample")?.let { app.openSample(it, intent.getStringExtra("server") ?: BuildConfig.TEST_SERVER) }
    }

    /** The screen stays on only while something plays. */
    fun keepAwake(on: Boolean) =
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    /** The screen that was on top when OK went down. */
    private var pressedOn: Layer? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Holding OK opens a menu. The rest of that press belongs to the screen below, so it must not choose something in the menu.
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            val top = app.stack.lastOrNull()
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) pressedOn = top else if (pressedOn !== top) return true
        }
        if (event.action == KeyEvent.ACTION_DOWN) app.presses++
        if (event.action == KeyEvent.ACTION_DOWN) when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> direction.value = FocusDirection.Left
            KeyEvent.KEYCODE_DPAD_RIGHT -> direction.value = FocusDirection.Right
            KeyEvent.KEYCODE_DPAD_UP -> direction.value = FocusDirection.Up
            KeyEvent.KEYCODE_DPAD_DOWN -> direction.value = FocusDirection.Down
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() { super.onStart(); app.onShown() }
    override fun onStop() { app.onHidden(); super.onStop() }
}
