package app.airtime.tv

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.airtime.library.Settings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import java.io.File

/**
 * Drives the app with a remote's keys only, and checks where focus is after each step. It needs the mock provider from
 * shared/test-streams to run on the computer (npm start).
 */
abstract class Remote {
    protected val test = InstrumentationRegistry.getInstrumentation()
    protected val context = test.targetContext
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun clean() = runBlocking {
        if (Build.VERSION.SDK_INT >= 37) test.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.ACCESS_LOCAL_NETWORK)
        context.deleteDatabase("airtime.db")
        Settings(context).run { setAutoLaunch(false); setPreview(true); setReducedMotion(true); setFreeAdded(false) }
    }

    @After fun close() { scenario?.close() }

    fun launch(sample: String? = null) {
        test.setInTouchMode(false) // A phone emulator starts in touch mode, where nothing has focus.
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java).apply { sample?.let { putExtra("sample", it) } })
    }

    fun activityState(check: (androidx.lifecycle.Lifecycle.State) -> Unit) = check(scenario!!.state)

    fun press(vararg keys: Int) = keys.forEach { test.sendKeyDownUpSync(it); pause(60) }

    fun hold(key: Int) {
        val at = SystemClock.uptimeMillis()
        test.sendKeySync(KeyEvent(at, at, KeyEvent.ACTION_DOWN, key, 0))
        SystemClock.sleep(700)
        test.sendKeySync(KeyEvent(at, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, key, 1, 0, 0, 0, KeyEvent.FLAG_LONG_PRESS))
        SystemClock.sleep(50)
        test.sendKeySync(KeyEvent(at, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, key, 0))
        pause(80)
    }

    fun type(text: String) { test.sendStringSync(text); pause(80) }

    fun pause(ms: Long) = SystemClock.sleep(ms)

    /** Everything the app shows, read the way TalkBack does, while the app runs at its own pace. */
    private fun <T> nodes(merged: Boolean, read: (List<SemanticsNode>) -> T): T {
        var result: T? = null
        scenario!!.onActivity { a ->
            fun roots(v: View): List<RootForTest> = if (v is RootForTest) listOf(v) else if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
            result = read(roots(a.window.decorView).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = merged) })
        }
        @Suppress("UNCHECKED_CAST") return result as T
    }

    private fun SemanticsNode.words() = (config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + listOfNotNull(config.getOrNull(SemanticsProperties.StateDescription))).joinToString()


    /** The label of what has focus, or null when nothing has. */
    fun focus(): String? = nodes(true) { all -> all.lastOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }?.words() }

    fun expectFocus(text: String, seconds: Int = SLOW * 6) {
        val end = SystemClock.uptimeMillis() + seconds * 1000
        while (SystemClock.uptimeMillis() < end) { if (focus()?.contains(text) == true) return; pause(40) }
        shot("failed")
        fail("Focus should be on “$text” but is on “${focus()}”")
    }

    fun expect(text: String, seconds: Int = SLOW * 8) {
        val end = SystemClock.uptimeMillis() + seconds * 1000
        while (SystemClock.uptimeMillis() < end) { if (shows(text)) return; pause(40) }
        shot("failed")
        fail("The screen should show “$text”")
    }

    fun expectGone(text: String) { val end = SystemClock.uptimeMillis() + 4000; while (shows(text)) { if (SystemClock.uptimeMillis() > end) fail("The screen should no longer show “$text”"); pause(40) } }

    fun shows(text: String) = nodes(true) { all -> all.any { text in it.words() } }

    fun find(pattern: Regex): String = nodes(true) { all -> all.firstNotNullOf { pattern.find(it.words())?.value } }

    /** Pictures for review, in the app's own folder. */
    fun shot(name: String) {
        pause(700)
        val folder = File(context.getExternalFilesDir(null), "shots").apply { mkdirs() }
        test.uiAutomation.takeScreenshot()?.let { b -> File(folder, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    companion object {
        /** Longer waits for a slow device: -e slow 3 */
        val SLOW = InstrumentationRegistry.getArguments().getString("slow")?.toInt() ?: 1
        const val UP = KeyEvent.KEYCODE_DPAD_UP
        const val DOWN = KeyEvent.KEYCODE_DPAD_DOWN
        const val LEFT = KeyEvent.KEYCODE_DPAD_LEFT
        const val RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT
        const val OK = KeyEvent.KEYCODE_DPAD_CENTER
        const val BACK = KeyEvent.KEYCODE_BACK
    }
}
