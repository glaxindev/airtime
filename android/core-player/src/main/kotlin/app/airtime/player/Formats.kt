package app.airtime.player

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import java.util.Locale

/** Plain names for the formats Airtime cares about. */
internal val VIDEO_TYPES = linkedMapOf(
    MimeTypes.VIDEO_H264 to "H.264",
    MimeTypes.VIDEO_H265 to "HEVC",
    MimeTypes.VIDEO_AV1 to "AV1",
    MimeTypes.VIDEO_VP9 to "VP9",
    MimeTypes.VIDEO_MPEG2 to "MPEG-2",
)

internal val AUDIO_TYPES = linkedMapOf(
    MimeTypes.AUDIO_AAC to "AAC",
    MimeTypes.AUDIO_MPEG to "MP3",
    MimeTypes.AUDIO_MPEG_L2 to "MP2",
    MimeTypes.AUDIO_AC3 to "AC-3",
    MimeTypes.AUDIO_E_AC3 to "E-AC-3",
    MimeTypes.AUDIO_DTS to "DTS",
    MimeTypes.AUDIO_TRUEHD to "TrueHD",
    MimeTypes.AUDIO_OPUS to "Opus",
)

@OptIn(UnstableApi::class)
internal fun Format.describe(): String {
    val type = sampleMimeType
    val name = VIDEO_TYPES[type] ?: AUDIO_TYPES[type] ?: type?.substringAfter('/') ?: "Unknown"
    return buildList {
        add(name)
        if (width > 0 && height > 0) add("${width}x$height")
        if (frameRate > 0) add("%.0f fps".format(Locale.ROOT, frameRate))
        if (channelCount > 0) add(if (channelCount == 1) "mono" else if (channelCount == 2) "stereo" else "$channelCount channels")
        if (sampleRate > 0) add("${sampleRate / 1000} kHz")
    }.joinToString(", ")
}

internal fun Format.trackName(): String =
    label ?: language?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }?.takeIf { it.isNotBlank() } ?: "Track ${id ?: ""}".trim()
