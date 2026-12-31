package io.github.aedev.flow.player.stream

import android.util.Log
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager
import io.github.aedev.flow.innertube.SignableCall
import io.github.aedev.flow.innertube.YouTube
import io.github.aedev.flow.innertube.models.ResponseContext
import io.github.aedev.flow.innertube.models.YouTubeClient
import io.github.aedev.flow.innertube.models.response.PlayerResponse
import io.github.aedev.flow.player.error.PlayerDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Bridge to MeeTube's [YouTubeServiceManager] engine (`yashoncode/MediaServiceCore` +
 * `yashoncode/SharedModules` git submodules).
 *
 * Syncs Flow's signed-in YouTube TV OAuth token before each resolve so signed-in `TV_TIZEN`,
 * age-restricted, members-only, and made-for-kids videos work seamlessly inside Flow's player.
 * Maps [MediaItemFormatInfo] into [InnerTubeVideoStreamExtractor.VideoExtractionResult].
 */
internal object MeeTubeStreamBridge {
    private const val TAG = "MeeTubeStreamBridge"
    private const val RESOLVE_TIMEOUT_MS = 12_000L

    suspend fun resolve(
        videoId: String,
        failureReasons: MutableList<String>? = null,
    ): InnerTubeVideoStreamExtractor.VideoExtractionResult? =
        withContext(Dispatchers.IO) {
            val signedIn = syncAccountAuth()
            val formatInfo =
                withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                    try {
                        YouTubeServiceManager.instance().mediaItemService.getFormatInfo(videoId)
                    } catch (e: Exception) {
                        val reason = "${e.javaClass.simpleName}: ${e.message.orEmpty()}"
                        failureReasons?.add("MeeTube: $reason")
                        Log.w(TAG, "MeeTube engine failed for $videoId: $reason")
                        null
                    }
                } ?: run {
                    failureReasons?.add("MeeTube: timeout or null")
                    return@withContext null
                }

            mapToExtractionResult(videoId, formatInfo, signedIn)?.also {
                Log.w(
                    TAG,
                    "Extraction OK for $videoId via MeeTube engine (auth=$signedIn, live=${it.isLive}, v=${it.videoFormats.size}, a=${it.audioFormats.size}, hls=${it.liveHlsUrl != null}, dash=${it.liveDashUrl != null})",
                )
                PlayerDiagnostics.logWarning(TAG, "extract OK $videoId via MeeTube auth=$signedIn live=${it.isLive}")
            } ?: run {
                failureReasons?.add("MeeTube: no playable formats")
                null
            }
        }

    private fun syncAccountAuth(): Boolean {
        val signer = YouTube.requestSigner
        if (signer == null || !signer.hasAccount()) {
            MeeTubeAuthBridge.syncBearerAuth(null, null)
            return false
        }
        val creds =
            signer.sign(
                SignableCall(
                    clientName = "TVHTML5",
                    host = "www.youtube.com",
                    endpoint = "player",
                    personal = true,
                ),
            )
        val authHeader = creds?.headers?.get("Authorization")
        val pageId = creds?.headers?.get("X-Goog-Pageid")
        MeeTubeAuthBridge.syncBearerAuth(authHeader, pageId)
        return authHeader?.startsWith("Bearer ") == true
    }

    private fun mapToExtractionResult(
        videoId: String,
        info: MediaItemFormatInfo,
        signedIn: Boolean,
    ): InnerTubeVideoStreamExtractor.VideoExtractionResult? {
        val adaptive =
            info.adaptiveFormats
                .orEmpty()
                .mapNotNull(::toFlowFormat)
                .filter { !it.url.isNullOrBlank() }
        val regular =
            info.urlFormats
                .orEmpty()
                .mapNotNull(::toFlowFormat)
                .filter { !it.url.isNullOrBlank() }

        val videoFormats = (adaptive + regular).filter { !it.isAudio && !it.isText && it.width != null && it.height != null }
        val audioFormats = adaptive.filter { it.isAudio }
        val isLive = info.isLive
        val hlsUrl = info.hlsManifestUrl?.takeIf { it.isNotBlank() }
        val dashUrl = info.dashManifestUrl?.takeIf { it.isNotBlank() }

        val hasPlayableStreams =
            if (isLive) {
                hlsUrl != null || dashUrl != null || (videoFormats.isNotEmpty() && audioFormats.isNotEmpty())
            } else {
                (videoFormats.isNotEmpty() && audioFormats.isNotEmpty()) || regular.isNotEmpty() || hlsUrl != null
            }
        if (!hasPlayableStreams) return null

        val durationSeconds =
            (adaptive + regular)
                .firstNotNullOfOrNull { it.approxDurationMs?.toLongOrNull() }
                ?.div(1000L)
                ?.toString()
                ?: "0"

        val response =
            PlayerResponse(
                responseContext = ResponseContext(visitorData = null, serviceTrackingParams = null),
                playabilityStatus = PlayerResponse.PlayabilityStatus(status = "OK", reason = null),
                playerConfig = null,
                streamingData =
                    PlayerResponse.StreamingData(
                        formats = regular.ifEmpty { null },
                        adaptiveFormats = adaptive,
                        hlsManifestUrl = hlsUrl,
                        dashManifestUrl = dashUrl,
                    ),
                videoDetails =
                    PlayerResponse.VideoDetails(
                        videoId = info.videoId?.takeIf { it.isNotBlank() } ?: videoId,
                        title = info.title,
                        author = info.author,
                        channelId = info.channelId.orEmpty(),
                        shortDescription = info.description,
                        lengthSeconds = durationSeconds,
                        isLive = isLive,
                        isLiveContent = info.isLiveContent,
                    ),
                playbackTracking = null,
            )

        return InnerTubeVideoStreamExtractor.VideoExtractionResult(
            videoFormats = videoFormats,
            audioFormats = audioFormats,
            playerResponse = response,
            usedClient = if (signedIn) YouTubeClient.TV_TIZEN else YouTubeClient.VISIONOS,
            sabrInfo = null,
            isLive = isLive,
            liveHlsUrl = hlsUrl,
            liveDashUrl = dashUrl,
        )
    }

    private fun toFlowFormat(format: MediaFormat): PlayerResponse.StreamingData.Format? {
        val url = format.url?.takeIf { it.isNotBlank() } ?: return null
        val mime = format.mimeType?.takeIf { it.isNotBlank() } ?: return null
        val itag = format.iTag?.toIntOrNull() ?: return null
        val audioTrack =
            format.audioTrackId?.takeIf { it.isNotBlank() }?.let { trackId ->
                PlayerResponse.StreamingData.Format.AudioTrack(
                    displayName = format.language ?: trackId,
                    id = trackId,
                    audioIsDefault = null,
                )
            }
        return PlayerResponse.StreamingData.Format(
            itag = itag,
            url = url,
            mimeType = mime,
            bitrate = format.bitrate?.toIntOrNull() ?: 0,
            width = format.width.takeIf { it > 0 },
            height = format.height.takeIf { it > 0 },
            contentLength = format.clen?.toLongOrNull(),
            quality = format.quality ?: format.qualityLabel.orEmpty(),
            fps = format.fps?.toIntOrNull(),
            qualityLabel = format.qualityLabel,
            averageBitrate = format.bitrate?.toIntOrNull(),
            audioQuality = null,
            approxDurationMs = format.approxDurationMs.takeIf { it > 0 }?.toString(),
            audioSampleRate = format.audioSamplingRate?.toIntOrNull(),
            audioChannels = if (mime.startsWith("audio/")) 2 else null,
            loudnessDb = format.loudnessDb?.toDouble(),
            lastModified = format.lmt?.toLongOrNull(),
            signatureCipher = null,
            cipher = null,
            audioTrack = audioTrack,
            isDrc = format.isDrc,
            xtags = format.xtags,
            initRange = parseByteRange(format.init),
            indexRange = parseByteRange(format.index),
            targetDurationSec = format.targetDurationSec.takeIf { it > 0 }?.toDouble(),
            maxDvrDurationSec = format.maxDvrDurationSec.takeIf { it > 0 }?.toLong(),
        )
    }

    /** Parses MediaServiceCore byte range strings (e.g. "0-740") into [PlayerResponse.StreamingData.Format.Range]. */
    private fun parseByteRange(raw: String?): PlayerResponse.StreamingData.Format.Range? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val dash = text.indexOf('-')
        if (dash <= 0 || dash >= text.lastIndex) return null
        val start = text.substring(0, dash).toLongOrNull() ?: return null
        val end = text.substring(dash + 1).toLongOrNull() ?: return null
        if (start < 0L || end < start) return null
        return PlayerResponse.StreamingData.Format.Range(
            start = start.toString(),
            end = end.toString(),
        )
    }
}
