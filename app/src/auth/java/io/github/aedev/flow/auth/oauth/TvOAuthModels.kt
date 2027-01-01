package io.github.aedev.flow.auth.oauth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Public YouTube TV OAuth client credentials extracted dynamically from youtube.com/tv. */
data class TvClientCredentials(
    val clientId: String,
    val clientSecret: String,
)

@Serializable
data class DeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_url") val verificationUrl: String,
    @SerialName("expires_in") val expiresInSeconds: Int = 1800,
    @SerialName("interval") val intervalSeconds: Int = 5,
)

@Serializable
data class OAuthTokenResponse(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresInSeconds: Long = 3600L,
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("scope") val scope: String = "",
    @SerialName("error") val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
)

@Serializable
data class OAuthErrorResponse(
    @SerialName("error") val error: String = "",
    @SerialName("error_description") val errorDescription: String = "",
)

@Serializable
data class StoredTvOAuthToken(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long,
    val clientId: String,
    val clientSecret: String,
    val accountName: String? = null,
    val accountHandle: String? = null,
    val accountEmail: String? = null,
    val accountAvatarUrl: String? = null,
    val pageIdToken: String? = null,
) {
    fun isExpired(
        nowEpochSeconds: Long,
        skewSeconds: Long = 60L,
    ): Boolean = nowEpochSeconds + skewSeconds >= expiresAtEpochSeconds

    override fun toString(): String = "StoredTvOAuthToken(expiresAt=$expiresAtEpochSeconds, hasProfile=${accountName != null})"
}

data class TvOAuthAccountInfo(
    val name: String,
    val handle: String?,
    val email: String?,
    val avatarUrl: String?,
    val pageIdToken: String?,
    val isSelected: Boolean,
)

sealed interface TvOAuthFlowState {
    data object RequestingCode : TvOAuthFlowState

    data class WaitingForUser(
        val userCode: String,
        val verificationUrl: String,
    ) : TvOAuthFlowState

    data object SignedIn : TvOAuthFlowState

    data class Failed(
        val reason: TvOAuthFailure,
    ) : TvOAuthFlowState
}

enum class TvOAuthFailure {
    EXPIRED,
    DENIED,
    NETWORK,
    CONFIG_UNAVAILABLE,
}
