package app.airtime.check

import app.airtime.design.Airtime
import android.Manifest
import android.content.Intent
import android.graphics.Color
import androidx.activity.SystemBarStyle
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
import app.airtime.player.Media
import app.airtime.design.AirtimeTheme
import app.airtime.model.ItemType
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.unit.dp
import androidx.activity.enableEdgeToEdge

enum class Screen { List, Library, Player, Diagnostics }

data class RemoteKey(val name: String, val code: Int, val scan: Int, val source: String, val held: Boolean)

/** Test screens for both apps: test streams, a sample library, one player and hidden diagnostics. */
abstract class CheckActivity(private val tv: Boolean, private val testServer: String, private val version: String, private val free: Boolean) : ComponentActivity() {
    private lateinit var engine: PlayerEngine
    private lateinit var streams: List<Stream>
    private val settings by lazy { getSharedPreferences("proof", MODE_PRIVATE) }

    private var screen by mutableStateOf(Screen.List)
    private var current by mutableStateOf(0)
    private var server by mutableStateOf("")
    private val library by lazy { LibraryCheck(applicationContext, lifecycleScope) }
    /** What the player shows. Null while a test stream plays from the list. */
    private var fromLibrary by mutableStateOf<Int?>(null)
    private var now by mutableStateOf<String?>(null)

    private var testingRemote by mutableStateOf(false)
    private val remoteKeys = mutableStateListOf<RemoteKey>()

    private val localNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) { afterPermission() }
    private var afterPermission: () -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!tv) enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        engine = PlayerEngine(this)
        streams = loadStreams(this)
        server = settings.getString("server", null) ?: testServer
        openFrom(intent)
        lifecycleScope.launch {
            engine.info.collect { info ->
                val awake = info.phase == Phase.Playing || info.phase == Phase.Buffering
                if (awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        setContent {
            AirtimeTheme(tv) {
                BoxWithConstraints(Modifier.fillMaxSize().background(Airtime.colors.bg).then(if (tv || screen == Screen.Player) Modifier else Modifier.safeDrawingPadding())) {
                    val wide = maxWidth >= 700.dp
                    when (screen) {
                        Screen.List -> StreamListScreen(
                            streams, current, server, version, wide,
                            onFocus = { current = it },
                            onPlay = { play(it) },
                            onServer = { server = it; settings.edit().putString("server", it).apply() },
                            onDiagnostics = { screen = Screen.Diagnostics },
                            onLibrary = { screen = Screen.Library },
                        )
                        Screen.Library -> {
                            LibraryScreen(library, wide, free, onImport = { withNetwork(it != Sample.Free) { library.load(it, server) } }, onPlay = ::playItem)
                            BackHandler { screen = Screen.List }
                        }
                        Screen.Player -> {
                            val item = fromLibrary
                            val title = if (item == null) streams[current].name else library.items[item].name
                            val live = if (item == null) streams[current].live else library.items[item].type == ItemType.Live
                            PlayerScreen(engine, title, now, live, wide, tv, onSwitch = { step ->
                                if (item == null) play((current + step).mod(streams.size)) else playItem((item + step).mod(library.items.size))
                            })
                            BackHandler { engine.stop(); screen = if (item == null) Screen.List else Screen.Library }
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
        fromLibrary = null
        now = null
        screen = Screen.Player
        engine.stop()
        withNetwork(streams[index].usesTestServer) { start() }
    }

    private fun playItem(index: Int) {
        fromLibrary = index
        now = null
        screen = Screen.Player
        engine.stop()
        start()
    }

    private fun start() {
        val index = fromLibrary
        if (index == null) {
            val stream = streams[current]
            return engine.play(Media(listOf(stream.address(server)), stream.live))
        }
        val item = library.items[index]
        lifecycleScope.launch {
            val play = library.open(item)
            // The user may have moved on while the links were read.
            if (play == null || fromLibrary != index || screen != Screen.Player) return@launch
            engine.play(Media(play.urls, item.type == ItemType.Live, play.userAgent, play.referrer))
            now = library.now(item)
        }
    }

    /** Android 17 asks before an app may reach devices in the home, such as the test server. */
    private fun withNetwork(local: Boolean, action: () -> Unit) {
        if (local && Build.VERSION.SDK_INT >= 37 && checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            afterPermission = action
            localNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            action()
        }
    }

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
