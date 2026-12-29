package app.airtime.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo

/**
 * Media3 also retries by itself. On top of the engine's own two retries that would send a provider many
 * requests in seconds, which can get an account blocked. Only parts of an HLS stream keep the built-in retries.
 */
@OptIn(UnstableApi::class)
internal object FewRetries : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long {
        val load = loadErrorInfo.mediaLoadData
        // A stream that is one long file or connection has no track type; HLS parts do.
        val single = load.dataType == C.DATA_TYPE_MEDIA && load.trackType == C.TRACK_TYPE_UNKNOWN
        val refused = (loadErrorInfo.exception as? InvalidResponseCodeException)?.responseCode in 400..499
        return if (single || refused) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
    }
}
