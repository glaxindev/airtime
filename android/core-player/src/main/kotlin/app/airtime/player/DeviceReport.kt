package app.airtime.player

import android.app.ActivityManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import androidx.annotation.OptIn
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.ffmpeg.FfmpegLibrary

data class DecoderSupport(val format: String, val summary: String, val detail: String, val supported: Boolean)

data class DeviceReport(
    val device: List<Pair<String, String>>,
    val video: List<DecoderSupport>,
    val audio: List<DecoderSupport>,
    val outputs: List<Pair<String, String>>,
)

/** What this device says it can do. Boxes sometimes claim more than they manage, so clips must still be tried. */
@OptIn(UnstableApi::class)
object DeviceReporter {
    fun create(context: Context, display: Display?): DeviceReport {
        val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
        return DeviceReport(
            device = device(context, display),
            video = VIDEO_TYPES.map { (type, name) -> video(name, type, decoders) },
            audio = AUDIO_TYPES.map { (type, name) -> audio(name, type, decoders) },
            outputs = outputs(context),
        )
    }

    private fun MediaCodecInfo.handles(type: String) = supportedTypes.any { it.equals(type, ignoreCase = true) }

    private fun MediaCodecInfo.isHardware() =
        if (Build.VERSION.SDK_INT >= 29) isHardwareAccelerated
        else listOf("omx.google.", "c2.android.", "omx.ffmpeg.").none { name.lowercase().startsWith(it) }

    private fun video(name: String, type: String, decoders: List<MediaCodecInfo>): DecoderSupport {
        val found = decoders.filter { it.handles(type) && !it.name.contains("secure") }
        val best = found.firstOrNull { it.isHardware() } ?: found.firstOrNull()
            ?: return DecoderSupport(name, "Not supported", "No decoder", false)
        val caps = best.getCapabilitiesForType(type)
        val limits = caps.videoCapabilities
        val largest = listOf(3840 to 2160, 1920 to 1080, 1280 to 720).firstOrNull { (w, h) -> limits?.isSizeSupported(w, h) == true }
        val rate = largest?.let { (w, h) -> runCatching { limits?.getSupportedFrameRatesFor(w, h)?.upper?.toInt() }.getOrNull() }
        val tenBit = caps.profileLevels.any {
            (name == "HEVC" && it.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10) ||
                (name == "AV1" && it.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10) ||
                (name == "VP9" && it.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2)
        }
        val size = largest?.let { "${it.second}p" + (rate?.let { r -> " at $r fps" } ?: "") } ?: "small sizes only"
        return DecoderSupport(name, if (best.isHardware()) "Hardware" else "Software", "$size${if (tenBit) ", 10-bit" else ""}  ${best.name}", true)
    }

    private fun audio(name: String, type: String, decoders: List<MediaCodecInfo>): DecoderSupport {
        val own = decoders.firstOrNull { it.handles(type) }
        val ffmpeg = FfmpegLibrary.supportsFormat(type)
        val detail = listOfNotNull(own?.name, if (ffmpeg) "FFmpeg" else null).joinToString(", ").ifEmpty { "No decoder" }
        return DecoderSupport(name, if (own != null) "Device" else if (ffmpeg) "FFmpeg" else "Not supported", detail, own != null || ffmpeg)
    }

    private fun device(context: Context, display: Display?): List<Pair<String, String>> {
        val memory = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        return listOfNotNull(
            "Device" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), patch ${Build.VERSION.SECURITY_PATCH}",
            "Processor" to "${Build.HARDWARE}, ${Build.SUPPORTED_ABIS.joinToString()}",
            "Memory" to "${memory.totalMem / 1_048_576} MB${if (context.getSystemService(ActivityManager::class.java).isLowRamDevice) ", low-memory device" else ""}",
            display?.mode?.let { "Screen" to "${it.physicalWidth}x${it.physicalHeight} at ${it.refreshRate.toInt()} Hz" },
            "Player" to "Media3 ${MediaLibraryInfo.VERSION}",
            "FFmpeg" to (if (FfmpegLibrary.isAvailable()) FfmpegLibrary.getVersion() ?: "Loaded" else "Not loaded"),
        )
    }

    private val ENCODINGS = linkedMapOf(
        AudioFormat.ENCODING_AC3 to "AC-3", AudioFormat.ENCODING_E_AC3 to "E-AC-3", 18 to "E-AC-3 JOC",
        AudioFormat.ENCODING_DTS to "DTS", AudioFormat.ENCODING_DTS_HD to "DTS-HD", 14 to "TrueHD",
    )

    private fun outputs(context: Context): List<Pair<String, String>> =
        context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { out ->
            val name = when (out.type) {
                AudioDeviceInfo.TYPE_HDMI -> "HDMI"
                AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
                29 -> "HDMI eARC"
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "TV speakers"
                AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Optical"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
                AudioDeviceInfo.TYPE_AUX_LINE -> "Line out"
                else -> return@mapNotNull null
            }
            val direct = out.encodings.toList().mapNotNull { ENCODINGS[it] }.distinct()
            val channels = out.channelCounts.maxOrNull()?.let { "up to $it channels" } ?: "channels not reported"
            name to "$channels, " + if (direct.isEmpty()) "no passthrough reported" else "passes through ${direct.joinToString()}"
        }.distinct()
}
