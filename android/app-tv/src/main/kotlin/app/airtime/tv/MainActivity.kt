package app.airtime.tv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.airtime.player.PlayerEngine
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import app.airtime.player.Phase

enum class Screen { List, Player, Diagnostics }

data class RemoteKey(val name: String, val code: Int, val scan: Int, val source: String, val held: Boolean)

/** Phase 1 playback proof: a list of test streams, one player and a hidden diagnostics screen. */
class MainActivity : ComponentActivity() {
    private lateinit var engine: PlayerEngine
    private lateinit var streams: List<Stream>
    private val settings by lazy { getSharedPreferences("proof", MODE_PRIVATE) }

    private var screen by mutableStateOf(Screen.List)
    private var current by mutableStateOf(0)
    private var server by mutableStateOf("")

    private var testingRemote by mutableStateOf(false)
    private val remoteKeys = mutableStateListOf<RemoteKey>()

    private val localNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = PlayerEngine(this)
        streams = loadStreams(this)
        server = settings.getString("server", null) ?: BuildConfig.TEST_SERVER
        openFrom(intent)
        lifecycleScope.launch {
            engine.info.collect { info ->
                val awake = info.phase == Phase.Playing || info.phase == Phase.Buffering
                if (awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        setContent {
            AirtimeTheme {
                Box(Modifier.fillMaxSize().background(Colors.bg)) {
                    when (screen) {
                        Screen.List -> StreamListScreen(
                            streams, current, server,
                            onFocus = { current = it },
                            onPlay = { play(it) },
                            onServer = { server = it; settings.edit().putString("server", it).apply() },
                            onDiagnostics = { screen = Screen.Diagnostics },
                        )
                        Screen.Player -> {
                            PlayerScreen(engine, streams[current], onSwitch = { step -> play((current + step).mod(streams.size)) })
                            BackHandler { engine.stop(); screen = Screen.List }
                        }
                        Screen.Diagnostics -> {
                            DiagnosticsScreen(testingRemote, remoteKeys, onTestRemote = { remoteKeys.clear(); testingRemote = true })
                            BackHandler { if (testingRemote) recordBack() else screen = Screen.List }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    /** `adb shell am start -n <app>/app.airtime.tv.MainActivity --es stream live-ts` opens one listed stream. */
    private fun openFrom(intent: Intent) {
        val index = streams.indexOfFirst { it.id == intent.getStringExtra("stream") }
        if (index >= 0) play(index)
    }

    private fun play(index: Int) {
        current = index
        screen = Screen.Player
        val needsPermission = Build.VERSION.SDK_INT >= 37 && streams[index].usesTestServer &&
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            engine.stop()
            localNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            start()
        }
    }

    private fun start() = engine.play(streams[current].address(server))

    /** The remote test sees every key first. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Android versions differ in how they deliver Back, some as a key and an event, so BackHandler records it.
        if (!testingRemote || event.keyCode == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val name = KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_")
            remoteKeys.add(0, RemoteKey(name, event.keyCode, event.scanCode, event.device?.name.orEmpty(), false))
        } else if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 1 && remoteKeys.isNotEmpty()) {
            remoteKeys[0] = remoteKeys[0].copy(held = true)
        }
        return true
    }

    private fun recordBack() {
        if (remoteKeys.firstOrNull()?.code == KeyEvent.KEYCODE_BACK) testingRemote = false
        remoteKeys.add(0, RemoteKey("BACK", KeyEvent.KEYCODE_BACK, 0, "", false))
    }

    override fun onStart() {
        super.onStart()
        if (screen == Screen.Player && engine.info.value.phase == Phase.Idle) start()
    }

    override fun onStop() {
        engine.stop()
        super.onStop()
    }

    override fun onDestroy() {
        engine.release()
        super.onDestroy()
    }
}
