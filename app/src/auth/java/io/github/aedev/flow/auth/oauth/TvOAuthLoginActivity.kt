package io.github.aedev.flow.auth.oauth

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.aedev.flow.R
import io.github.aedev.flow.auth.ui.AccountWindow
import io.github.aedev.flow.auth.ui.edgeToEdgeLikeMain
import io.github.aedev.flow.data.local.AppFontPreferences
import io.github.aedev.flow.data.local.LocalDataManager
import io.github.aedev.flow.ui.components.shared.FlowSpinner
import io.github.aedev.flow.ui.startup.FlowTheme
import io.github.aedev.flow.ui.startup.themeSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * MeeTube/SmartTube-style YouTube TV OAuth 2.0 device-code sign-in using
 * Chrome Custom Tabs (`androidx.browser.customtabs.CustomTabsIntent`) instead of an embedded WebView.
 *
 * Google's device page opens in the user's real in-app Chrome session (passkeys, 2FA, saved accounts
 * all work reliably without WebView blocks). While the user approves the code, we poll for the
 * OAuth token in the background, sync it into `TvOAuthTokenStore` and `MeeTubeAuthBridge`, and
 * persist account metadata across app restarts.
 */
@AndroidEntryPoint
class TvOAuthLoginActivity : ComponentActivity() {
    @Inject lateinit var oauthClient: TvDeviceOAuthClient

    @Inject lateinit var appFontPreferences: AppFontPreferences

    private var flowState by mutableStateOf<TvOAuthFlowState>(TvOAuthFlowState.RequestingCode)
    private var activeJob: Job? = null
    private var lastLaunchedCode: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdgeLikeMain()
        val theme = LocalDataManager(applicationContext).themeSettings(appFontPreferences)
        setContent {
            val settings = theme.collectAsState(initial = null).value ?: return@setContent
            FlowTheme(settings) {
                AccountWindow {
                    TvOAuthScreen(
                        state = flowState,
                        onCopyCode = ::copyCode,
                        onOpenGoogle = ::openInCustomTab,
                        onRetry = ::startDeviceFlow,
                        onClose = ::finish,
                    )
                }
            }
        }
        startDeviceFlow()
    }

    override fun onResume() {
        super.onResume()
        // If sign-in already completed while the user was approving in Chrome Custom Tabs,
        // ensure headers/profile are synced and close cleanly.
        if (flowState == TvOAuthFlowState.SignedIn) {
            finish()
        }
    }

    private fun startDeviceFlow() {
        activeJob?.cancel()
        lastLaunchedCode = null
        flowState = TvOAuthFlowState.RequestingCode
        activeJob =
            lifecycleScope.launch {
                val result = oauthClient.requestDeviceCode()
                val (creds, deviceCode) =
                    result.getOrElse {
                        flowState = TvOAuthFlowState.Failed(TvOAuthFailure.CONFIG_UNAVAILABLE)
                        return@launch
                    }
                val verificationUrl = buildPrefilledUrl(deviceCode.verificationUrl, deviceCode.userCode)
                copyCode(deviceCode.userCode, showToast = true)
                flowState =
                    TvOAuthFlowState.WaitingForUser(
                        userCode = deviceCode.userCode,
                        verificationUrl = verificationUrl,
                    )
                if (lastLaunchedCode != deviceCode.userCode) {
                    lastLaunchedCode = deviceCode.userCode
                    openInCustomTab(verificationUrl)
                }
                val finalState = oauthClient.pollForToken(creds, deviceCode)
                if (finalState == TvOAuthFlowState.SignedIn) {
                    oauthClient.ensureSyncedAndFresh()
                    flowState = finalState
                    Toast.makeText(this@TvOAuthLoginActivity, R.string.auth_tv_oauth_signed_in, Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    flowState = finalState
                }
            }
    }

    private fun buildPrefilledUrl(
        baseUrl: String,
        userCode: String,
    ): String {
        val uri = Uri.parse(baseUrl)
        return if (uri.getQueryParameter("user_code") != null) {
            baseUrl
        } else {
            uri.buildUpon().appendQueryParameter("user_code", userCode).build().toString()
        }
    }

    private fun copyCode(
        code: String,
        showToast: Boolean = true,
    ) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.auth_tv_oauth_code_label), code))
        if (showToast) {
            Toast.makeText(this, R.string.auth_tv_oauth_code_copied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openInCustomTab(url: String) {
        val uri = Uri.parse(url)
        try {
            val customTabsIntent =
                CustomTabsIntent
                    .Builder()
                    .setShowTitle(true)
                    .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                    .build()
            customTabsIntent.launchUrl(this, uri)
        } catch (_: ActivityNotFoundException) {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        }
    }

    override fun onDestroy() {
        activeJob?.cancel()
        super.onDestroy()
    }
}

@Composable
private fun TvOAuthScreen(
    state: TvOAuthFlowState,
    onCopyCode: (String) -> Unit,
    onOpenGoogle: (String) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.auth_tv_oauth_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.auth_tv_oauth_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))

        when (state) {
            TvOAuthFlowState.RequestingCode -> {
                FlowSpinner()
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.auth_tv_oauth_requesting),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is TvOAuthFlowState.WaitingForUser -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.auth_tv_oauth_code_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.userCode,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = { onOpenGoogle(state.verificationUrl) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text(stringResource(R.string.auth_tv_oauth_continue_google))
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onCopyCode(state.userCode) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                    Text(stringResource(R.string.auth_tv_oauth_copy_code))
                }
                Spacer(modifier = Modifier.height(16.dp))
                FlowSpinner()
            }

            TvOAuthFlowState.SignedIn -> {
                Text(
                    text = stringResource(R.string.auth_tv_oauth_signed_in),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            is TvOAuthFlowState.Failed -> {
                val messageRes =
                    when (state.reason) {
                        TvOAuthFailure.EXPIRED -> R.string.auth_tv_oauth_expired
                        TvOAuthFailure.DENIED -> R.string.auth_tv_oauth_denied
                        TvOAuthFailure.CONFIG_UNAVAILABLE, TvOAuthFailure.NETWORK -> R.string.auth_tv_oauth_failed
                    }
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.auth_tv_oauth_retry))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        TextButton(onClick = onClose) {
            Text(stringResource(R.string.cancel))
        }
    }
}
