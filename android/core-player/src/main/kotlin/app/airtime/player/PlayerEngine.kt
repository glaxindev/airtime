package app.airtime.player

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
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
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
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
import okhttp3.OkHttpClient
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
    /** Tracks this device cannot play, so a missing picture or missing sound is explained. */
    val unsupported: List<String> = emptyList(),
    val error: String? = null,
)

/** One reusable player. The previous stream is always stopped before the next one opens. */
@OptIn(UnstableApi::class)
class PlayerEngine(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _info = MutableStateFlow(PlaybackInfo())
    val info: StateFlow<PlaybackInfo> = _info.asStateFlow()
    private val _cues = MutableStateFlow(CueGroup.EMPTY_TIME_ZERO)
    val cues: StateFlow<CueGroup> = _cues.asStateFlow()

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

    val player: ExoPlayer = ExoPlayer.Builder(
        context,
        // Device decoders and passthrough first, then FFmpeg for sound the device cannot handle.
        DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true),
    )
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(context, OkHttpDataSource.Factory(http).setUserAgent("Airtime")),
                // Many live channels never send full IDR frames, only recovery points.
                DefaultExtractorsFactory().setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES),
            ).setLoadErrorHandlingPolicy(FewRetries),
        )
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(15_000, 50_000, 1_000, 3_000)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build(),
        )
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            addListener(Events())
            addAnalyticsListener(Measurements())
        }

    fun play(url: String) {
        stop()
        requestedAt = SystemClock.elapsedRealtime()
        attempts = 0
        readyAt = null
        _info.value = PlaybackInfo(phase = Phase.Loading)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        openJob = scope.launch {
            // Many providers allow one stream at a time and refuse a second, even for a moment.
            connections.awaitNone()
            player.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
            player.prepare()
            player.playWhenReady = true
        }
    }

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

    private fun select(group: Tracks.Group, type: Int) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }

    private fun Tracks.playable(type: Int) = groups.filter { it.type == type && it.isSupported }

    private fun updatePhase() {
        val phase = when {
            _info.value.phase == Phase.Failed || _info.value.phase == Phase.Retrying && player.playbackState == Player.STATE_IDLE -> return
            player.playbackState == Player.STATE_ENDED -> Phase.Ended
            player.playbackState == Player.STATE_BUFFERING -> if (hasPicture) Phase.Buffering else Phase.Loading
            player.playbackState == Player.STATE_READY -> if (player.playWhenReady) Phase.Playing else Phase.Paused
            else -> return
        }
        _info.update { old ->
            val stalled = phase == Phase.Buffering && old.phase == Phase.Playing
            old.copy(phase = phase, stalls = old.stalls + if (stalled) 1 else 0)
        }
    }

    private inner class Events : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && readyAt == null) readyAt = SystemClock.elapsedRealtime()
            updatePhase()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updatePhase()
        override fun onCues(cueGroup: CueGroup) { _cues.value = cueGroup }

        override fun onRenderedFirstFrame() {
            if (hasPicture) return
            hasPicture = true
            _info.update { it.copy(startMs = SystemClock.elapsedRealtime() - requestedAt) }
        }


        override fun onTracksChanged(tracks: Tracks) {
            val audio = tracks.playable(C.TRACK_TYPE_AUDIO)
            val text = tracks.playable(C.TRACK_TYPE_TEXT)
            _info.update { old ->
                old.copy(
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
            // A stream that had been playing well gets its full set of retries again.
            if (readyAt?.let { SystemClock.elapsedRealtime() - it > STEADY_MS } == true) attempts = 0
            readyAt = null
            if (attempts < RETRY_WAITS_MS.size) {
                val wait = RETRY_WAITS_MS[attempts++]
                _info.update { it.copy(phase = Phase.Retrying, retries = it.retries + 1, error = name) }
                openJob = scope.launch {
                    delay(wait)
                    connections.awaitNone()
                    player.prepare()
                }
            } else {
                _info.update { it.copy(phase = Phase.Failed, error = name) }
            }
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
        val RETRY_WAITS_MS = longArrayOf(1_000, 2_500)
        const val STEADY_MS = 10_000L
    }
}
