package app.airtime.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.airtime.model.Failure
import app.airtime.model.nextAttempt
import okhttp3.OkHttpClient
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.TimeUnit

enum class Phase { Idle, Loading, Playing, Paused, Buffering, Retrying, Ended, Failed }

/** What is playing and how. Contains no addresses, so it is safe to show or save. */
data class PlaybackInfo(
    val phase: Phase = Phase.Idle,
    /** From the request to the first picture. */
    val startMs: Long? = null,
    val videoFormat: String? = null,
    val videoDecoder: String? = null,
    val audioFormat: String? = null,
    val audioDecoder: String? = null,
    val audioOutput: String? = null,
    val stalls: Int = 0,
    val droppedFrames: Int = 0,
    val retries: Int = 0,
    val audioTracks: List<String> = emptyList(),
    val audioTrack: Int = -1,
    val subtitleTracks: List<String> = emptyList(),
    /** -1 means off. */
    val subtitleTrack: Int = -1,
    /** Picture heights to choose from, largest first. Empty when the stream has one size. */
    val qualities: List<Int> = emptyList(),
    /** Null means the player chooses by itself. */
    val quality: Int? = null,
    /** Tracks this device cannot play, so a missing picture or missing sound is explained. */
    val unsupported: List<String> = emptyList(),
    val error: String? = null,
    /** Which link is playing, so the app can start with it next time. */
    val link: Int = 0,
    val failure: Failure? = null,
)

/** The same stream in one or more formats, best first. */
data class Media(val links: List<String>, val live: Boolean = false, val userAgent: String? = null, val referrer: String? = null, val startMs: Long = 0)

/**
 * [sound] may change the sound on its way to the speakers. It is empty today, so sound still passes through untouched to a soundbar.
 * One reusable player. The previous stream is always stopped before the next one opens. */
@OptIn(UnstableApi::class)
class PlayerEngine(context: Context, sound: List<AudioProcessor> = emptyList()) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _info = MutableStateFlow(PlaybackInfo())
    val info: StateFlow<PlaybackInfo> = _info.asStateFlow()
    private val _cues = MutableStateFlow(CueGroup.EMPTY_TIME_ZERO)
    val cues: StateFlow<CueGroup> = _cues.asStateFlow()

    /** Subtitles from outside the stream, added while it plays. They replace the stream's own until set to null. */
    var extraCues: CueGroup? = null
        set(value) { field = value; _cues.value = value ?: player.currentCues }

    private var requestedAt = 0L
    private var hasPicture = false
    private var openJob: Job? = null
    private var attempts = 0
    private var readyAt: Long? = null

    private val connections = OpenConnections()

    private val http = OkHttpClient.Builder()
        .eventListener(connections)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val requests = OkHttpDataSource.Factory(http)
    private val buffer = PatientBuffer()
    private var media: Media? = null
    /** Decoders that crashed. The device's next one, often a software decoder, is tried first from then on. */
    private val brokenDecoders = CopyOnWriteArraySet<String>()
    /** Which of the media's links is in use. */
    private var link = 0

    // Starts again by itself when the internet returns.
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            scope.launch(Dispatchers.Main) {
                val lost = _info.value.failure?.online == false
                if (_info.value.phase == Phase.Failed && lost) media?.let(::play)
            }
        }
    }.also(connectivity::registerDefaultNetworkCallback)

    val player: ExoPlayer = ExoPlayer.Builder(
        context,
        // Device decoders and passthrough first, then FFmpeg for sound the device cannot handle.
        object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink? =
                if (sound.isEmpty()) super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)
                else DefaultAudioSink.Builder(context).setAudioProcessors(sound.toTypedArray()).build()
        }
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector { type, secure, tunneling ->
                MediaCodecSelector.DEFAULT.getDecoderInfos(type, secure, tunneling).sortedBy { it.name in brokenDecoders }
            },
    )
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(context, requests),
                // Many live channels never send full IDR frames, only recovery points.
                DefaultExtractorsFactory().setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES),
            ).setLoadErrorHandlingPolicy(FewRetries),
        )
        .setLoadControl(
            buffer,
        )
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            addListener(Events())
            addAnalyticsListener(Measurements())
        }

    fun play(url: String) = play(Media(listOf(url)))

    fun play(media: Media) {
        stop()
        this.media = media
        link = 0
        buffer.stalls = 0
        requests.setDefaultRequestProperties(buildMap {
            put("User-Agent", media.userAgent ?: "Airtime")
            media.referrer?.let { put("Referer", it) }
        })
        requestedAt = SystemClock.elapsedRealtime()
        attempts = 0
        readyAt = null
        _info.value = PlaybackInfo(phase = Phase.Loading)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE).setMinVideoSize(0, 0)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        extraCues = null
        open(0, if (media.startMs > 0) media.startMs else C.TIME_UNSET)
    }

    /** Off for the small preview, which never makes a sound. */
    var muted: Boolean
        get() = player.volume == 0f
        set(value) {
            player.volume = if (value) 0f else 1f
            // Other apps go quiet for the player, but not for a silent preview.
            player.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), !value)
        }

    val positionMs get() = player.currentPosition.coerceAtLeast(0)
    val lengthMs get() = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0

    /** Moves within a film. Several quick presses add up, because each starts from the last target. */
    fun seekBy(ms: Long) = seekTo(positionMs + ms)
    fun seekTo(ms: Long) = player.seekTo(ms.coerceIn(0, maxOf(0, lengthMs - 1_000)))

    private fun open(waitMs: Long, positionMs: Long = C.TIME_UNSET) {
        val url = media!!.links[link]
        openJob = scope.launch {
            delay(waitMs)
            // Many providers allow one stream at a time and refuse a second, even for a moment.
            connections.awaitNone()
            player.setMediaItem(MediaItem.fromUri(Uri.parse(url)), positionMs)
            player.prepare()
            player.playWhenReady = true
        }
    }

    /** Two more tries, then the other format, then an explanation. */
    private fun recover(name: String, failure: Failure, retryable: Boolean) {
        // A stream that had been playing well gets its full set of retries again.
        if (readyAt?.let { SystemClock.elapsedRealtime() - it > STEADY_MS } == true) attempts = 0
        readyAt = null
        attempts++
        val next = if (failure.online) nextAttempt(link, attempts, media!!.links.size, retryable) else null
        if (next == null) {
            player.stop()
            _info.update { it.copy(phase = Phase.Failed, error = name, failure = failure) }
            return
        }
        if (next.format != link) attempts = 0
        link = next.format
        _info.update { it.copy(phase = Phase.Retrying, retries = it.retries + 1, error = name, link = link) }
        // A film continues where it stopped. A live channel starts at the newest moment.
        val position = if (media!!.live) C.TIME_UNSET else player.currentPosition
        player.stop()
        open(next.waitMs, position)
    }

    private fun online() = connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    fun stop() {
        openJob?.cancel()
        player.stop()
        player.clearMediaItems()
        connections.cancelAll()
        hasPicture = false
        _cues.value = CueGroup.EMPTY_TIME_ZERO
        _info.value = PlaybackInfo()
    }

    fun release() {
        connectivity.unregisterNetworkCallback(network)
        scope.cancel()
        player.release()
        connections.cancelAll()
    }

    fun togglePause() {
        player.playWhenReady = !player.playWhenReady
    }

    fun nextAudioTrack() {
        val groups = player.currentTracks.playable(C.TRACK_TYPE_AUDIO)
        if (groups.size < 2) return
        select(groups[(groups.indexOfFirst { it.isSelected } + 1) % groups.size], C.TRACK_TYPE_AUDIO)
    }

    /** Off, then each subtitle track, then off again. */
    fun nextSubtitleTrack() {
        val groups = player.currentTracks.playable(C.TRACK_TYPE_TEXT)
        if (groups.isEmpty()) return
        val next = groups.indexOfFirst { it.isSelected } + 1
        if (next < groups.size) {
            select(groups[next], C.TRACK_TYPE_TEXT)
        } else {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
    }

    fun chooseAudio(index: Int) { player.currentTracks.playable(C.TRACK_TYPE_AUDIO).getOrNull(index)?.let { select(it, C.TRACK_TYPE_AUDIO) } }

    /** -1 turns subtitles off. */
    fun chooseSubtitles(index: Int) {
        val group = player.currentTracks.playable(C.TRACK_TYPE_TEXT).getOrNull(index)
        if (group != null) return select(group, C.TRACK_TYPE_TEXT)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        _info.update { it.copy(subtitleTrack = -1) }
    }

    /** Null lets the player follow the connection's speed. */
    fun chooseQuality(height: Int?) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, height ?: Int.MAX_VALUE).setMinVideoSize(0, height ?: 0).build()
        _info.update { it.copy(quality = height) }
    }

    private fun select(group: Tracks.Group, type: Int) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }

    private fun Tracks.playable(type: Int) = groups.filter { it.type == type && it.isSupported }

    private fun updatePhase() {
        val phase = when {
            _info.value.phase == Phase.Failed || player.playbackState == Player.STATE_IDLE -> return
            player.playbackState == Player.STATE_ENDED && media?.live == true -> {
                // A live channel has no end, so the server hung up.
                if (_info.value.phase != Phase.Retrying) recover("STREAM_ENDED", Failure(online()), true)
                return
            }
            player.playbackState == Player.STATE_ENDED -> Phase.Ended
            player.playbackState == Player.STATE_BUFFERING -> if (hasPicture) Phase.Buffering else Phase.Loading
            player.playbackState == Player.STATE_READY -> if (player.playWhenReady) Phase.Playing else Phase.Paused
            else -> return
        }
        _info.update { old ->
            val stalled = phase == Phase.Buffering && old.phase == Phase.Playing
            if (stalled) buffer.stalls++
            old.copy(phase = phase, stalls = old.stalls + if (stalled) 1 else 0)
        }
    }

    private inner class Events : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && readyAt == null) readyAt = SystemClock.elapsedRealtime()
            updatePhase()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updatePhase()
        override fun onCues(cueGroup: CueGroup) { if (extraCues == null) _cues.value = cueGroup }

        override fun onRenderedFirstFrame() {
            if (hasPicture) return
            hasPicture = true
            _info.update { it.copy(startMs = SystemClock.elapsedRealtime() - requestedAt) }
        }


        override fun onTracksChanged(tracks: Tracks) {
            val audio = tracks.playable(C.TRACK_TYPE_AUDIO)
            val text = tracks.playable(C.TRACK_TYPE_TEXT)
            _info.update { old ->
                val heights = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g.getTrackFormat(it).height } }.filter { it > 0 }.distinct().sortedDescending()
                old.copy(
                    qualities = if (heights.size > 1) heights else emptyList(),
                    audioTracks = audio.map { it.getTrackFormat(0).trackName() },
                    audioTrack = audio.indexOfFirst { it.isSelected },
                    subtitleTracks = text.map { it.getTrackFormat(0).trackName() },
                    subtitleTrack = text.indexOfFirst { it.isSelected },
                    unsupported = tracks.groups
                        .filter { !it.isSupported && (it.type == C.TRACK_TYPE_AUDIO || it.type == C.TRACK_TYPE_VIDEO) }
                        .map { it.getTrackFormat(0).describe() }.distinct(),
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player.seekToDefaultPosition()
                player.prepare()
                return
            }
            // The name only: messages can contain the stream address, and so the login.
            val name = error.errorCodeName.removePrefix("ERROR_CODE_")
            val http = generateSequence<Throwable>(error) { it.cause }.filterIsInstance<InvalidResponseCodeException>().firstOrNull()?.responseCode
            val unsupported = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
            val decoder = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED || error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
            if (decoder) {
                val video = (error as? ExoPlaybackException)?.rendererFormat?.sampleMimeType?.startsWith("video/") == true
                (if (video) _info.value.videoDecoder else _info.value.audioDecoder)?.let(brokenDecoders::add)
            }
            // Codes 3001 to 3004 mean the content could not be read: the same link would fail the same way.
            recover(name, Failure(online(), http, unsupported || decoder), retryable = !unsupported && error.errorCode !in 3001..3004)
        }
    }

    private inner class Measurements : AnalyticsListener {
        override fun onVideoInputFormatChanged(t: AnalyticsListener.EventTime, format: Format, reuse: androidx.media3.exoplayer.DecoderReuseEvaluation?) {
            _info.update { it.copy(videoFormat = format.describe()) }
        }

        override fun onAudioInputFormatChanged(t: AnalyticsListener.EventTime, format: Format, reuse: androidx.media3.exoplayer.DecoderReuseEvaluation?) {
            _info.update { it.copy(audioFormat = format.describe()) }
        }

        override fun onVideoDecoderInitialized(t: AnalyticsListener.EventTime, name: String, at: Long, tookMs: Long) {
            _info.update { it.copy(videoDecoder = name) }
        }

        override fun onAudioDecoderInitialized(t: AnalyticsListener.EventTime, name: String, at: Long, tookMs: Long) {
            _info.update { it.copy(audioDecoder = name) }
        }

        override fun onAudioTrackInitialized(t: AnalyticsListener.EventTime, config: AudioSink.AudioTrackConfig) {
            val pcm = config.encoding == C.ENCODING_PCM_16BIT || config.encoding == C.ENCODING_PCM_FLOAT ||
                config.encoding == C.ENCODING_PCM_24BIT || config.encoding == C.ENCODING_PCM_32BIT
            val channels = Integer.bitCount(config.channelConfig)
            val kind = if (pcm) "decoded here" else "passed through"
            _info.update { it.copy(audioOutput = "$kind, $channels channels, ${config.sampleRate / 1000} kHz") }
        }

        override fun onDroppedVideoFrames(t: AnalyticsListener.EventTime, dropped: Int, elapsedMs: Long) {
            _info.update { it.copy(droppedFrames = it.droppedFrames + dropped) }
        }
    }

    private companion object {
        const val STEADY_MS = 10_000L
    }
}
