package io.github.aedev.flow.player.stream

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import com.liskovsoft.sharedutils.okhttp.OkHttpManager
import com.liskovsoft.sharedutils.prefs.GlobalPreferences
import com.liskovsoft.youtubeapi.service.YouTubeMediaItemService
import com.liskovsoft.youtubeapi.videoinfo.V2.VideoInfoService
import com.liskovsoft.youtubeapi.videoinfo.models.VodDelivery
import com.liskovsoft.youtubeapi.web.CookieStore
import com.liskovsoft.youtubeapi.web.WebSession
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Initializes MeeTube's {@code MediaServiceCore} + {@code SharedModules} playback engine with
 * the exact mobile configuration from MeeTube's {@code MobileMainApplication}.
 *
 * Call [enableHttp2BeforeClientInit] before anything constructs `OkHttpManager`'s shared client,
 * and [initialize] once from `Application.onCreate()`. Neither performs network I/O or eagerly
 * loads WebView / V8 on the main thread.
 */
object MeeTubeEngineInitializer {
    private const val TAG = "MeeTubeEngine"
    private val initialized = AtomicBoolean(false)
    private val http2Configured = AtomicBoolean(false)

    /**
     * Must run before anything touches `OkHttpManager` / `VideoInfoService` so InnerTube calls
     * use HTTP/2 multiplexing and 10s PING liveness instead of stalling on dead HTTP/1.1 sockets.
     */
    fun enableHttp2BeforeClientInit() {
        if (http2Configured.compareAndSet(false, true)) {
            OkHttpManager.setPreferHttp2(true)
        }
    }

    fun initialize(context: Context) {
        enableHttp2BeforeClientInit()
        if (!initialized.compareAndSet(false, true)) return

        val appContext = context.applicationContext

        // Optional WebView cookie bridge (lazy — never loads WebView during startup).
        WebSession.cookieStore =
            object : CookieStore {
                override fun get(url: String): String? =
                    runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()

                override fun put(
                    url: String,
                    setCookie: String,
                ) {
                    runCatching {
                        val manager = CookieManager.getInstance()
                        manager.setCookie(url, setCookie)
                        manager.flush()
                    }
                }
            }

        // Initializes MediaServiceCore context/preferences and fires YouTubeSignInService init hooks.
        GlobalPreferences.instance(appContext)

        // Collapse concurrent tap-prefetch + player-open getFormatInfo calls into one network fetch.
        YouTubeMediaItemService.setSingleFlightEnabled(true)

        // MeeTube's measured phone source planner:
        // VISIONOS -> TV_TIZEN -> WEB_EMBED -> ANDROID_VR (with player-JS gate).
        VideoInfoService.setPreferNoPotClient(true)

        // Play SABR-only VOD responses over their HLS manifest when available.
        VodDelivery.setHlsEnabled(true)

        // Fast-path routing hints from MeeTube MobileMainApplication.
        VideoInfoService.setKidsChannelHintEnabled(true)
        VideoInfoService.setLiveCardHintEnabled(true)
        VideoInfoService.setEmbedRerollEnabled(true)
        VideoInfoService.setFoldHlsChallenge(true)

        // Keep J2V8 runtime warm across video opens instead of recreating per video.
        VideoInfoService.setKeepSigRuntimeAlive(true)

        // Live streaming: prefer DASH manifest for DVR and skip redundant synchronous dash-info probes.
        VideoInfoService.setPreferDashManifestForLive(true)
        VideoInfoService.setSkipLiveDashInfoWithManifest(true)

        // One-minute wall mitigation & VOD client ordering from MeeTube.
        VideoInfoService.setWallMemoryEnabled(true)
        VideoInfoService.setVodVrLateEnabled(true)
        VideoInfoService.setPlaybackRerollEnabled(true)
        VideoInfoService.setPlaybackKeepEnabled(true)

        Log.d(TAG, "MeeTube playback engine initialized (H2, PhoneSourcePlanner, HLS-VOD, V8 keep-alive)")
    }
}
