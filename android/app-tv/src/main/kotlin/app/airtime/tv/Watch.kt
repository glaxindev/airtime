package app.airtime.tv

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.airtime.database.ItemRow
import app.airtime.library.ItemList
import app.airtime.library.Playable
import app.airtime.model.AccountStatus
import app.airtime.model.Episode
import app.airtime.model.Failure
import app.airtime.model.ItemType
import app.airtime.model.SourceException
import app.airtime.player.Media
import app.airtime.player.Phase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What is being watched. For a channel, [list] is where playback started, and channel up and down stay inside it.
 * For a series, [episodes] are all of them in order.
 */
@Stable
class Watch(
    val source: SourceModel, first: ItemRow, val list: ItemList? = null, private var index: Int = -1, val listName: String = "",
    val episodes: List<Episode> = emptyList(), firstEpisode: Episode? = null, private var startSeconds: Int = 0,
) {
    private val app = source.app
    private val engine get() = app.engine
    var item by mutableStateOf(first)
        private set
    var episode by mutableStateOf(firstEpisode)
        private set
    /** Known only after a failure, when the account is checked for a clearer reason. */
    var failure by mutableStateOf<Failure?>(null)
        private set
    /** Set when the links could not even be read. */
    var unreadable by mutableStateOf(false)
        private set
    val live get() = item.type == ItemType.Live
    val place get() = index
    private var opening: Job? = null
    private var playing: Playable? = null
    private var jobs: Job? = null

    fun start() {
        jobs?.cancel()
        jobs = source.scope.launch {
            launch { while (true) { delay(10_000); save() } }
            engine.info.collect { info ->
                when (info.phase) {
                    Phase.Playing -> if (live && info.startMs != null) worked(info.link)
                    Phase.Ended -> if (!live) { save(ended = true); if (nextEpisode != null) next() }
                    Phase.Failed -> if (failure == null) explain(info.failure ?: Failure())
                    else -> Unit
                }
            }
        }
        open(0)
    }

    /** [waitMs] lets quick channel presses pass without opening a connection for each. */
    private fun open(waitMs: Long) {
        opening?.cancel()
        failure = null
        unreadable = false
        val same = app.engine.info.value.phase in listOf(Phase.Playing, Phase.Buffering, Phase.Loading) && app.playingId == item.rowId && live
        engine.muted = false
        if (same) return // The preview is already playing this channel.
        engine.stop()
        val current = item
        val part = episode
        opening = source.scope.launch {
            delay(waitMs)
            val repo = app.repo
            val links = try {
                if (part != null) repo.playable(source.id, part) else repo.playable(source.id, current, app.settings.format(source.id))
            } catch (_: SourceException) { unreadable = true; return@launch }
            playing = links
            app.playingId = current.rowId
            engine.play(Media(links.urls, current.type == ItemType.Live, links.userAgent, links.referrer, startSeconds * 1000L))
            startSeconds = 0
            if (current.type == ItemType.Live) { delay(5_000); repo.remember(source.id, current); source.lastChannel = current.providerId }
        }
    }

    private suspend fun worked(link: Int) {
        val url = playing?.urls?.getOrNull(link) ?: return
        if ((playing?.urls?.size ?: 0) > 1) app.settings.setFormat(source.id, url.substringAfterLast('.').take(4))
    }

    private suspend fun explain(f: Failure) {
        failure = f
        if (!f.online) return
        try { app.repo.checkAccount(source.id) } catch (_: SourceException) { }
        val account = app.db.sources().get(source.id) ?: return
        // Our own stream has just ended, so any stream still counted belongs to another device.
        failure = f.copy(expired = account.status == AccountStatus.Expired, limitReached = (account.maxConnections ?: 0) in 1..(account.activeConnections ?: 0))
    }

    /** The next or previous channel in the same list. The name changes at once, the stream a moment later. */
    fun zap(step: Int) {
        val list = list ?: return
        source.scope.launch {
            val count = list.count()
            if (count < 2) return@launch
            for (i in 1..count) {
                val to = (index + step * i).mod(count)
                val next = list.at(to) ?: continue
                if (!next.missing()) { index = to; show(next); return@launch }
            }
        }
    }

    fun choose(next: ItemRow, at: Int) { index = at; if (next.rowId != item.rowId) show(next) }

    private fun show(next: ItemRow) {
        item = next
        engine.stop()
        open(250)
    }

    val nextEpisode: Episode? get() = episode?.let { e -> episodes.getOrNull(episodes.indexOfFirst { it.id == e.id } + 1) }

    fun next() { nextEpisode?.let { play(it) } }
    fun play(next: Episode) { save(); episode = next; startSeconds = 0; engine.stop(); open(0) }

    /** Remembers the place while another app is in front. */
    fun pauseAt() { if (!live) startSeconds = (engine.positionMs / 1000).toInt() }

    fun retry() { app.playingId = null; startSeconds = (engine.positionMs / 1000).toInt(); open(0) }

    /** The address with the login in it. Handed only to an app the user picks after a warning. */
    fun address(): String? = playing?.urls?.getOrNull(engine.info.value.link)

    fun save(ended: Boolean = false) {
        if (live) return
        val length = (engine.lengthMs / 1000).toInt()
        val at = if (ended) length else (engine.positionMs / 1000).toInt()
        if (length <= 0 || (at < 10 && !ended)) return
        val e = episode
        source.scope.launch {
            app.repo.saveProgress(source.id, item, e?.id ?: "", at, length)
            // The next episode joins "Continue watching" when this one is finished.
            if (at >= length * .95) episodes.getOrNull(episodes.indexOfFirst { it.id == e?.id } + 1)?.takeIf { e != null }?.let { app.repo.saveProgress(source.id, item, it.id, 1, it.seconds ?: 2700) }
        }
    }

    fun close() { save(); jobs?.cancel(); opening?.cancel(); app.playingId = null }
}
