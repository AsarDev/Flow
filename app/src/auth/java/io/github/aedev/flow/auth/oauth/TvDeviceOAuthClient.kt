package io.github.aedev.flow.auth.oauth

import com.liskovsoft.youtubeapi.app.AppService
import com.liskovsoft.youtubeapi.auth.V2.AuthService
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData
import io.github.aedev.flow.player.stream.MeeTubeAuthBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MeeTube / SmartTube-compatible YouTube TV OAuth 2.0 device-code client.
 *
 * Uses the exact JSON request shapes, `device_id`, `model_name`, and scope from
 * `MediaServiceCore`'s `AuthApi` / `AuthApiHelper` so Google's device endpoint issues a code
 * reliably without HTML scraping failures.
 */
@Singleton
class TvDeviceOAuthClient
    @Inject
    constructor(
        private val tokenStore: TvOAuthTokenStore,
    ) {
        private val json = Json { ignoreUnknownKeys = true }
        private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        private val refreshMutex = Mutex()
        private val httpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()

        @Volatile
        private var cachedCredentials: TvClientCredentials? = null

        val tokenState: StateFlow<StoredTvOAuthToken?> get() = tokenStore.token

        val isSignedIn: Boolean get() = tokenStore.current() != null

        fun signOut() {
            tokenStore.clear()
            MeeTubeAuthBridge.syncBearerAuth(null, null)
        }

        suspend fun requestDeviceCode(): Result<Pair<TvClientCredentials, DeviceCodeResponse>> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val creds = resolveClientCredentials() ?: throw IOException("TV OAuth credentials unavailable")
                    val deviceId = resolveDeviceId()
                    val payload =
                        buildJsonObject {
                            put("client_id", creds.clientId)
                            put("device_id", deviceId)
                            put("model_name", MODEL_NAME)
                            put("scope", YOUTUBE_SCOPE)
                        }.toString()
                    val request =
                        Request
                            .Builder()
                            .url(DEVICE_CODE_URL)
                            .header("Content-Type", "application/json")
                            .header("User-Agent", TV_USER_AGENT)
                            .post(payload.toRequestBody(jsonMediaType))
                            .build()
                    httpClient.newCall(request).execute().use { response ->
                        val raw = response.body.string()
                        if (!response.isSuccessful) {
                            throw IOException("Device code request failed: HTTP ${response.code} $raw")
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
                    val payload =
                        buildJsonObject {
                            put("code", deviceCode.deviceCode)
                            put("client_id", credentials.clientId)
                            put("client_secret", credentials.clientSecret)
                            put("grant_type", DEVICE_GRANT_TYPE)
                        }.toString()
                    val request =
                        Request
                            .Builder()
                            .url(TOKEN_URL)
                            .header("Content-Type", "application/json")
                            .header("User-Agent", TV_USER_AGENT)
                            .post(payload.toRequestBody(jsonMediaType))
                            .build()
                    val outcome =
                        try {
                            httpClient.newCall(request).execute().use { response ->
                                val raw = response.body.string()
                                if (response.isSuccessful) {
                                    val token =
                                        runCatching { json.decodeFromString(OAuthTokenResponse.serializer(), raw) }
                                            .getOrNull()
                                    val accessToken = token?.accessToken?.takeIf { it.isNotBlank() }
                                    if (token != null && accessToken != null) {
                                        val nowSec = System.currentTimeMillis() / 1000L
                                        val stored =
                                            StoredTvOAuthToken(
                                                accessToken = accessToken,
                                                refreshToken = token.refreshToken.orEmpty(),
                                                expiresAtEpochSeconds = nowSec + token.expiresInSeconds,
                                                clientId = credentials.clientId,
                                                clientSecret = credentials.clientSecret,
                                            )
                                        tokenStore.save(stored)
                                        syncToMeeTubeEngine(stored)
                                        TvOAuthFlowState.SignedIn
                                    } else {
                                        when (token?.error) {
                                            "authorization_pending", null, "" -> null
                                            "slow_down" -> {
                                                intervalMs += 2000L
                                                null
                                            }
                                            "expired_token" -> TvOAuthFlowState.Failed(TvOAuthFailure.EXPIRED)
                                            "access_denied" -> TvOAuthFlowState.Failed(TvOAuthFailure.DENIED)
                                            else -> TvOAuthFlowState.Failed(TvOAuthFailure.NETWORK)
                                        }
                                    }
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
        fun currentCredentialsIfFresh(): StoredTvOAuthToken? {
            val stored = tokenStore.current() ?: return null
            val nowSec = System.currentTimeMillis() / 1000L
            return if (!stored.isExpired(nowSec)) stored else null
        }

        fun currentAccessTokenIfFresh(): String? = currentCredentialsIfFresh()?.accessToken

        /**
         * Ensures the persisted TV OAuth token is fresh, synced into MeeTube's
         * `RetrofitOkHttpHelper` auth headers, and enriched with account name/handle/avatar/pageId
         * via `MediaServiceCore`'s `AuthService.getAccounts()`.
         */
        suspend fun ensureSyncedAndFresh(): StoredTvOAuthToken? =
            withContext(Dispatchers.IO) {
                val initial = tokenStore.current() ?: run {
                    MeeTubeAuthBridge.syncBearerAuth(null, null)
                    return@withContext null
                }
                val freshToken =
                    if (initial.isExpired(System.currentTimeMillis() / 1000L, skewSeconds = 300L)) {
                        refreshIfNeeded() ?: return@withContext null
                        tokenStore.current() ?: return@withContext null
                    } else {
                        initial
                    }
                syncToMeeTubeEngine(freshToken)
                if (freshToken.accountName.isNullOrBlank()) {
                    val accounts = fetchAccounts()
                    val selected = accounts?.firstOrNull { it.isSelected } ?: accounts?.firstOrNull()
                    if (selected != null) {
                        val updated =
                            freshToken.copy(
                                accountName = selected.name,
                                accountHandle = selected.handle,
                                accountEmail = selected.email,
                                accountAvatarUrl = selected.avatarUrl,
                                pageIdToken = selected.pageIdToken,
                            )
                        tokenStore.save(updated)
                        syncToMeeTubeEngine(updated)
                        return@withContext updated
                    }
                }
                freshToken
            }

        /** Fetches the signed-in Google account and any brand channels using MeeTube's AuthService. */
        suspend fun fetchAccounts(): List<TvOAuthAccountInfo>? =
            withContext(Dispatchers.IO) {
                val stored = tokenStore.current() ?: return@withContext null
                if (stored.isExpired(System.currentTimeMillis() / 1000L)) {
                    refreshIfNeeded() ?: return@withContext null
                }
                val current = tokenStore.current() ?: return@withContext null
                syncToMeeTubeEngine(current)
                val rawAccounts =
                    runCatching { AuthService.instance().accounts }.getOrNull() ?: return@withContext null
                rawAccounts
                    .filter { !it.isDisabled }
                    .mapNotNull { account ->
                        val name = account.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val avatar =
                            account.thumbnails
                                ?.maxByOrNull { it.width }
                                ?.url
                                ?.takeIf { it.isNotBlank() }
                        val pageId = account.pageIdToken?.takeIf { it.isNotBlank() }
                        val selected =
                            if (!current.pageIdToken.isNullOrBlank()) {
                                pageId == current.pageIdToken
                            } else {
                                account.isSelected
                            }
                        TvOAuthAccountInfo(
                            name = name,
                            handle = account.channelName?.takeIf { it.isNotBlank() },
                            email = account.email?.takeIf { it.isNotBlank() },
                            avatarUrl = avatar,
                            pageIdToken = pageId,
                            isSelected = selected,
                        )
                    }.ifEmpty { null }
            }

        /** Switches the active TV OAuth brand account/channel and re-syncs MeeTube headers. */
        fun selectAccount(account: TvOAuthAccountInfo) {
            val stored = tokenStore.current() ?: return
            val updated =
                stored.copy(
                    accountName = account.name,
                    accountHandle = account.handle,
                    accountEmail = account.email,
                    accountAvatarUrl = account.avatarUrl,
                    pageIdToken = account.pageIdToken,
                )
            tokenStore.save(updated)
            syncToMeeTubeEngine(updated)
        }

        private fun syncToMeeTubeEngine(token: StoredTvOAuthToken?) {
            if (token == null || token.accessToken.isBlank()) {
                MeeTubeAuthBridge.syncBearerAuth(null, null)
            } else {
                MeeTubeAuthBridge.syncBearerAuth("Bearer ${token.accessToken}", token.pageIdToken)
            }
        }

        suspend fun refreshIfNeeded(): String? =
            refreshMutex.withLock {
                val stored = tokenStore.current() ?: return null
                val nowSec = System.currentTimeMillis() / 1000L
                if (!stored.isExpired(nowSec)) {
                    syncToMeeTubeEngine(stored)
                    return stored.accessToken
                }
                if (stored.refreshToken.isBlank()) return null
                withContext(Dispatchers.IO) {
                    val payload =
                        buildJsonObject {
                            put("refresh_token", stored.refreshToken)
                            put("client_id", stored.clientId)
                            put("client_secret", stored.clientSecret)
                            put("grant_type", "refresh_token")
                        }.toString()
                    val request =
                        Request
                            .Builder()
                            .url(TOKEN_URL)
                            .header("Content-Type", "application/json")
                            .header("User-Agent", TV_USER_AGENT)
                            .post(payload.toRequestBody(jsonMediaType))
                            .build()
                    try {
                        httpClient.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                if (response.code == 400 || response.code == 401) {
                                    tokenStore.clear()
                                    MeeTubeAuthBridge.syncBearerAuth(null, null)
                                }
                                return@withContext null
                            }
                            val refreshed =
                                runCatching { json.decodeFromString(OAuthTokenResponse.serializer(), response.body.string()) }
                                    .getOrNull()
                            val newAccessToken = refreshed?.accessToken?.takeIf { it.isNotBlank() } ?: return@withContext null
                            val updated =
                                stored.copy(
                                    accessToken = newAccessToken,
                                    refreshToken = refreshed.refreshToken ?: stored.refreshToken,
                                    expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + refreshed.expiresInSeconds,
                                )
                            tokenStore.save(updated)
                            syncToMeeTubeEngine(updated)
                            updated.accessToken
                        }
                    } catch (_: IOException) {
                        null
                    }
                }
            }

        private fun resolveDeviceId(): String =
            runCatching { MediaServiceData.instance().deviceId?.takeIf { it.isNotBlank() } }
                .getOrNull()
                ?: UUID.randomUUID().toString()

        private fun resolveClientCredentials(): TvClientCredentials? {
            cachedCredentials?.let { return it }
            runCatching {
                val appService = AppService.instance()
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
            const val YOUTUBE_SCOPE = "http://gdata.youtube.com https://www.googleapis.com/auth/youtube-paid-content"
            const val MODEL_NAME = "ytlr::"
            const val TV_USER_AGENT = "Mozilla/5.0 (SMART-TV; LINUX; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/4.0 Chrome/76.0.3809.146 TV Safari/537.36"

            val TV_SCRIPT_REGEX = Regex("""src="(/s/tv/html5/[^"]+base\.js)"""")
            val CLIENT_PAIR_REGEX =
                Regex("""clientId\s*:\s*["']([^"']+\.apps\.googleusercontent\.com)["']\s*,\s*clientSecret\s*:\s*["']([^"']+)["']""")
        }
    }
