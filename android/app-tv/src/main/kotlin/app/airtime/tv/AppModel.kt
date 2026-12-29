package app.airtime.tv

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.airtime.database.AirtimeDatabase
import app.airtime.database.ItemRow
import app.airtime.database.SourceRow
import app.airtime.design.BackdropState
import app.airtime.design.FocusMemory
import app.airtime.design.Pictures
import app.airtime.library.BackupStore
import app.airtime.library.FREE_CHANNELS
import app.airtime.library.Group
import app.airtime.library.LibraryRepository
import app.airtime.library.Settings
import app.airtime.model.ItemType
import app.airtime.model.Login
import app.airtime.model.SourceKind
import app.airtime.player.PlayerEngine
import app.airtime.tv.screens.Way
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Screen {
    data object Sources : Screen
    data class AddSource(val edit: SourceRow? = null, val way: Way? = null) : Screen
    data object Phone : Screen
    data object Main : Screen
    data class Browse(val type: ItemType, val group: Group) : Screen
    data class Details(val item: ItemRow) : Screen
    data object Player : Screen
    data object Settings : Screen
    /** A menu or question over the screen, which stays visible behind it. */
    class Sheet(val title: String, val text: String?, val content: @Composable () -> Unit) : Screen
}

enum class Tab { Home, Live, Movies, Series, Search }

/** One screen on the stack. The screens below stay as they were, so Back finds focus and scroll unchanged. */
class Layer(val screen: Screen) { val focus = FocusMemory() }

class AppModel(app: Application) : AndroidViewModel(app) {
    val context: Application = app
    val settings = Settings(app)
    val db = AirtimeDatabase.open(app)
    val repo = LibraryRepository(db, files = File(app.filesDir, "playlists"))
    val backups = BackupStore(repo, settings, BuildConfig.INCLUDE_FREE_CHANNELS)
    val backdrop = BackdropState()
    private var made: PlayerEngine? = null
    /** Made when something first plays, so opening the app stays quick. */
    val engine: PlayerEngine get() = made ?: PlayerEngine(context).also { made = it }

    val choices = settings.choices.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** Null until the first read, so the screen does not flash "no sources". */
    val sources = db.sources().all().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Counts key presses, so a page that loads slowly never takes focus from someone who is already moving. */
    var presses = 0
    val stack = mutableStateListOf<Layer>()
    var source by mutableStateOf<SourceModel?>(null)
        private set
    var watch by mutableStateOf<Watch?>(null)
        private set
    /** The row the player has open, so a preview can grow into the player without a new connection. */
    var playingId: Long? = null
    /** The picture the screen asks for: an address, and a name whose colours are used without one. */
    var picture by mutableStateOf<Pair<String?, String>>(null to "Sources")

    init {
        viewModelScope.launch {
            repo.importer.cleanUp()
            val now = settings.now()
            if (BuildConfig.INCLUDE_FREE_CHANNELS && !now.freeAdded) {
                repo.addPlaylist(context.getString(R.string.free_channels), FREE_CHANNELS, SourceKind.Free)
                settings.setFreeAdded()
                // The first screen waits for the card, so focus starts on it.
                sources.first { !it.isNullOrEmpty() }
            }
            stack += Layer(Screen.Sources)
            if (now.autoLaunch) now.lastSource?.let { db.sources().get(it) }?.let { launchSource(it.id) }
        }
    }

    fun open(screen: Screen) { stack += Layer(screen) }

    fun sheet(title: String, text: String? = null, content: @Composable () -> Unit) = open(Screen.Sheet(title, text, content))
    fun closeSheet() { if (stack.lastOrNull()?.screen is Screen.Sheet) stack.removeAt(stack.lastIndex) }

    /** False when there is nothing left to close, so the app leaves. */
    fun back(): Boolean {
        when (stack.lastOrNull()?.screen) {
            Screen.Player -> closePlayer()
            Screen.Main -> if (choices.value?.autoLaunch == true) return false else openSources()
            else -> if (stack.size < 2) return false else stack.removeAt(stack.lastIndex)
        }
        return true
    }

    fun launchSource(id: Long) {
        source?.close()
        source = SourceModel(this, id)
        stack.removeAll { it.screen != Screen.Sources }
        // Back on Sources, focus starts at the source that is open now.
        stack.forEach { it.focus.forget() }
        stack += Layer(Screen.Main)
        viewModelScope.launch { settings.setLastSource(id) }
    }

    /** For tests only: signs in to the mock provider, or opens it when it is already here. */
    fun openSample(user: String, server: String) = viewModelScope.launch {
        while (stack.isEmpty()) delay(20)
        val known = db.sources().all().first().firstOrNull { it.name == user }
        launchSource(known?.id ?: repo.addXtream(user, server, Login(user, "demo")))
    }

    fun openSources() {
        stopPlaying()
        stack.removeAll { it.screen != Screen.Sources }
        source?.close()
        source = null
        picture = null to "Sources"
    }

    fun play(next: Watch) {
        watch?.takeIf { it !== next }?.close()
        // A menu that started the player closes with it.
        while (stack.lastOrNull()?.screen is Screen.Sheet) closeSheet()
        watch = next
        if (stack.lastOrNull()?.screen != Screen.Player) stack += Layer(Screen.Player)
        next.start()
    }

    private fun closePlayer() {
        stopPlaying()
        stack.removeAt(stack.lastIndex)
    }

    fun stopPlaying() {
        watch?.close()
        watch = null
        made?.stop()
        playingId = null
    }

    /** The preview or player pauses its connection while another app is in front. */
    fun onHidden() { watch?.save(); watch?.pauseAt(); made?.stop(); playingId = null }
    fun onShown() { watch?.start() }

    /** A frame of the preview becomes the background, so Live is lit by the channel itself. */
    suspend fun showFrame(key: String, frame: Bitmap) { backdrop.scene = withContext(Dispatchers.Default) { Pictures.scene("frame:$key:${System.currentTimeMillis()}", frame, wide = true) } }

    fun removeSource(row: SourceRow) = viewModelScope.launch { repo.remove(row.id) }

    override fun onCleared() { watch?.close(); made?.release(); db.close() }
}

