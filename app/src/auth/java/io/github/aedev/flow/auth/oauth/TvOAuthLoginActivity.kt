package io.github.aedev.flow.auth.oauth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import io.github.aedev.flow.auth.login.GoogleLoginActivity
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
 * NewTube/SmartTube-style YouTube TV OAuth 2.0 device-code sign-in.
 * Opens Google's device page in the user's browser instead of requiring a WebView login.
 */
@AndroidEntryPoint
class TvOAuthLoginActivity : ComponentActivity() {
    @Inject lateinit var oauthClient: TvDeviceOAuthClient

    @Inject lateinit var appFontPreferences: AppFontPreferences

    private var flowState by mutableStateOf<TvOAuthFlowState>(TvOAuthFlowState.RequestingCode)
    private var activeJob: Job? = null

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
                        onOpenGoogle = ::openVerificationUrl,
                        onRetry = ::startDeviceFlow,
                        onUseFullWebLogin = {
                            startActivity(Intent(this, GoogleLoginActivity::class.java))
                            finish()
                        },
                        onClose = ::finish,
                    )
                }
            }
        }
        startDeviceFlow()
    }

    private fun startDeviceFlow() {
        activeJob?.cancel()
        flowState = TvOAuthFlowState.RequestingCode
        activeJob =
            lifecycleScope.launch {
                val result = oauthClient.requestDeviceCode()
                val (creds, deviceCode) =
                    result.getOrElse {
                        flowState = TvOAuthFlowState.Failed(TvOAuthFailure.CONFIG_UNAVAILABLE)
                        return@launch
                    }
                flowState =
                    TvOAuthFlowState.WaitingForUser(
                        userCode = deviceCode.userCode,
                        verificationUrl = deviceCode.verificationUrl,
                    )
                val finalState = oauthClient.pollForToken(creds, deviceCode)
                flowState = finalState
                if (finalState == TvOAuthFlowState.SignedIn) {
                    Toast.makeText(this@TvOAuthLoginActivity, R.string.auth_tv_oauth_signed_in, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
    }

    private fun copyCode(code: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.auth_tv_oauth_code_label), code))
        Toast.makeText(this, R.string.auth_tv_oauth_code_copied, Toast.LENGTH_SHORT).show()
    }

    private fun openVerificationUrl(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    override fun onDestroy() {
        activeJob?.cancel()
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun TvOAuthScreen(
    state: TvOAuthFlowState,
    onCopyCode: (String) -> Unit,
    onOpenGoogle: (String) -> Unit,
    onRetry: () -> Unit,
    onUseFullWebLogin: () -> Unit,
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
                OutlinedCard(
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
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
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(onClick = { onCopyCode(state.userCode) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.padding(4.dp))
                            Text(stringResource(R.string.auth_tv_oauth_copy_code))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        onCopyCode(state.userCode)
                        onOpenGoogle(state.verificationUrl)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.auth_tv_oauth_continue_google))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.auth_tv_oauth_waiting),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

        Spacer(modifier = Modifier.height(24.dp))
        TextButton(onClick = onUseFullWebLogin) {
            Text(stringResource(R.string.auth_tv_oauth_use_web_login))
        }
        TextButton(onClick = onClose) {
            Text(stringResource(android.R.string.cancel))
        }
    }
}
