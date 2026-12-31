package io.github.aedev.flow.auth.oauth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * YouTube TV OAuth 2.0 device-code client (NewTube/SmartTube-style login with short code in browser).
 * Dynamically fetches the TV client credentials from youtube.com/tv instead of hardcoding secrets.
 */
@Singleton
class TvDeviceOAuthClient
    @Inject
    constructor(
        private val tokenStore: TvOAuthTokenStore,
    ) {
        private val json = Json { ignoreUnknownKeys = true }
        private val refreshMutex = Mutex()
        private val httpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()

        @Volatile
        private var cachedCredentials: TvClientCredentials? = null

        val isSignedIn: Boolean get() = tokenStore.current() != null

        fun signOut() {
            tokenStore.clear()
        }

        suspend fun requestDeviceCode(): Result<Pair<TvClientCredentials, DeviceCodeResponse>> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val creds = resolveClientCredentials() ?: throw IOException("TV OAuth credentials unavailable")
                    val body =
                        FormBody
                            .Builder()
                            .add("client_id", creds.clientId)
                            .add("scope", YOUTUBE_SCOPE)
                            .build()
                    val request =
                        Request
                            .Builder()
                            .url(DEVICE_CODE_URL)
                            .header("User-Agent", TV_USER_AGENT)
                            .post(body)
                            .build()
                    httpClient.newCall(request).execute().use { response ->
                        val raw = response.body.string()
                        if (!response.isSuccessful) {
                            throw IOException("Device code request failed: HTTP ${response.code}")
                        }
                        creds to json.decodeFromString(DeviceCodeResponse.serializer(), raw)
                    }
                }
            }

        suspend fun pollForToken(
            credentials: TvClientCredentials,
            deviceCode: DeviceCodeResponse,
        ): TvOAuthFlowState =
            withContext(Dispatchers.IO) {
                var intervalMs = (deviceCode.intervalSeconds.coerceAtLeast(3)) * 1000L
                val deadlineMs = System.currentTimeMillis() + deviceCode.expiresInSeconds * 1000L
                while (System.currentTimeMillis() < deadlineMs) {
                    delay(intervalMs)
                    val body =
                        FormBody
                            .Builder()
                            .add("client_id", credentials.clientId)
                            .add("client_secret", credentials.clientSecret)
                            .add("device_code", deviceCode.deviceCode)
                            .add("grant_type", DEVICE_GRANT_TYPE)
                            .build()
                    val request =
                        Request
                            .Builder()
                            .url(TOKEN_URL)
                            .header("User-Agent", TV_USER_AGENT)
                            .post(body)
                            .build()
                    val outcome =
                        try {
                            httpClient.newCall(request).execute().use { response ->
                                val raw = response.body.string()
                                if (response.isSuccessful) {
                                    val token = json.decodeFromString(OAuthTokenResponse.serializer(), raw)
                                    val nowSec = System.currentTimeMillis() / 1000L
                                    tokenStore.save(
                                        StoredTvOAuthToken(
                                            accessToken = token.accessToken,
                                            refreshToken = token.refreshToken.orEmpty(),
                                            expiresAtEpochSeconds = nowSec + token.expiresInSeconds,
                                            clientId = credentials.clientId,
                                            clientSecret = credentials.clientSecret,
                                        ),
                                    )
                                    TvOAuthFlowState.SignedIn
                                } else {
                                    val err =
                                        runCatching { json.decodeFromString(OAuthErrorResponse.serializer(), raw) }
                                            .getOrNull()
                                            ?.error
                                    when (err) {
                                        "authorization_pending" -> null
                                        "slow_down" -> {
                                            intervalMs += 2000L
                                            null
                                        }
                                        "expired_token" -> TvOAuthFlowState.Failed(TvOAuthFailure.EXPIRED)
                                        "access_denied" -> TvOAuthFlowState.Failed(TvOAuthFailure.DENIED)
                                        else -> TvOAuthFlowState.Failed(TvOAuthFailure.NETWORK)
                                    }
                                }
                            }
                        } catch (_: IOException) {
                            null
                        }
                    if (outcome != null) return@withContext outcome
                }
                TvOAuthFlowState.Failed(TvOAuthFailure.EXPIRED)
            }

        /**
         * Returns a valid access token for Bearer auth on InnerTube TV requests.
         * Uses the cached token synchronously when still fresh; refreshes on-demand when expired.
         */
        fun currentAccessTokenIfFresh(): String? {
            val stored = tokenStore.current() ?: return null
            val nowSec = System.currentTimeMillis() / 1000L
            return if (!stored.isExpired(nowSec)) stored.accessToken else null
        }

        suspend fun refreshIfNeeded(): String? =
            refreshMutex.withLock {
                val stored = tokenStore.current() ?: return null
                val nowSec = System.currentTimeMillis() / 1000L
                if (!stored.isExpired(nowSec)) return stored.accessToken
                if (stored.refreshToken.isBlank()) return null
                withContext(Dispatchers.IO) {
                    val body =
                        FormBody
                            .Builder()
                            .add("client_id", stored.clientId)
                            .add("client_secret", stored.clientSecret)
                            .add("refresh_token", stored.refreshToken)
                            .add("grant_type", "refresh_token")
                            .build()
                    val request =
                        Request
                            .Builder()
                            .url(TOKEN_URL)
                            .header("User-Agent", TV_USER_AGENT)
                            .post(body)
                            .build()
                    try {
                        httpClient.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                if (response.code == 400 || response.code == 401) tokenStore.clear()
                                return@withContext null
                            }
                            val refreshed = json.decodeFromString(OAuthTokenResponse.serializer(), response.body.string())
                            val updated =
                                stored.copy(
                                    accessToken = refreshed.accessToken,
                                    refreshToken = refreshed.refreshToken ?: stored.refreshToken,
                                    expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + refreshed.expiresInSeconds,
                                )
                            tokenStore.save(updated)
                            updated.accessToken
                        }
                    } catch (_: IOException) {
                        null
                    }
                }
            }

        private fun resolveClientCredentials(): TvClientCredentials? {
            cachedCredentials?.let { return it }
            runCatching {
                val appService = com.liskovsoft.youtubeapi.app.AppService.instance()
                val id = appService.clientId?.trim().orEmpty()
                val secret = appService.clientSecret?.trim().orEmpty()
                if (id.isNotBlank() && secret.isNotBlank()) {
                    return TvClientCredentials(clientId = id, clientSecret = secret).also {
                        cachedCredentials = it
                    }
                }
            }
            val pageHtml = fetchText(TV_HOME_URL) ?: return null
            extractCredentials(pageHtml)?.let {
                cachedCredentials = it
                return it
            }
            val scriptPath = TV_SCRIPT_REGEX.find(pageHtml)?.groupValues?.getOrNull(1) ?: return null
            val scriptUrl = if (scriptPath.startsWith("http")) scriptPath else "https://www.youtube.com$scriptPath"
            val scriptJs = fetchText(scriptUrl) ?: return null
            return extractCredentials(scriptJs)?.also { cachedCredentials = it }
        }

        private fun fetchText(url: String): String? =
            try {
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .header("User-Agent", TV_USER_AGENT)
                        .get()
                        .build()
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body.string() else null
                }
            } catch (_: IOException) {
                null
            }

        private fun extractCredentials(source: String): TvClientCredentials? {
            val match = CLIENT_PAIR_REGEX.find(source) ?: return null
            val id = match.groupValues[1]
            val secret = match.groupValues[2]
            if (id.isBlank() || secret.isBlank()) return null
            return TvClientCredentials(clientId = id, clientSecret = secret)
        }

        private companion object {
            const val TV_HOME_URL = "https://www.youtube.com/tv"
            const val DEVICE_CODE_URL = "https://www.youtube.com/o/oauth2/device/code"
            const val TOKEN_URL = "https://www.youtube.com/o/oauth2/token"
            const val DEVICE_GRANT_TYPE = "http://oauth.net/grant_type/device/1.0"
            const val YOUTUBE_SCOPE = "http://gdata.youtube.com https://www.googleapis.com/auth/youtube"
            const val TV_USER_AGENT = "Mozilla/5.0 (SMART-TV; LINUX; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/4.0 Chrome/76.0.3809.146 TV Safari/537.36"

            val TV_SCRIPT_REGEX = Regex("""src="(/s/tv/html5/[^"]+base\.js)"""")
            val CLIENT_PAIR_REGEX =
                Regex("""clientId\s*:\s*["']([^"']+\.apps\.googleusercontent\.com)["']\s*,\s*clientSecret\s*:\s*["']([^"']+)["']""")
        }
    }
