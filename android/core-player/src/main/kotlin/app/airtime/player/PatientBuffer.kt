package app.airtime.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl

/** Starts live channels quickly. After each stall it waits for a little more, so a weak connection stops stuttering. */
@OptIn(UnstableApi::class)
internal class PatientBuffer : DefaultLoadControl() {
    @Volatile var stalls = 0

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        val needed = if (stalls == 0) START_MS else (AFTER_STALL_MS * stalls).coerceAtMost(MOST_MS)
        return parameters.bufferedDurationUs >= needed * 1000 || super.shouldStartPlayback(parameters) && !shouldContinueLoading(parameters)
    }

    private companion object {
        const val START_MS = 1_000L
        const val AFTER_STALL_MS = 3_000L
        const val MOST_MS = 12_000L
    }
}
