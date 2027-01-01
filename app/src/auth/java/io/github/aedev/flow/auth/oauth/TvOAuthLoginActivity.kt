package io.github.aedev.flow.auth.oauth

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
 * MeeTube/SmartTube-style YouTube TV OAuth 2.0 device-code sign-in with an automatic
 * in-app WebView that opens Google's device page and auto-fills the TV code.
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
                copyCode(deviceCode.userCode, showToast = false)
                flowState =
                    TvOAuthFlowState.WaitingForUser(
                        userCode = deviceCode.userCode,
                        verificationUrl = buildPrefilledUrl(deviceCode.verificationUrl, deviceCode.userCode),
                    )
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

@Composable
private fun TvOAuthScreen(
    state: TvOAuthFlowState,
    onCopyCode: (String) -> Unit,
    onOpenGoogle: (String) -> Unit,
    onRetry: () -> Unit,
    onUseFullWebLogin: () -> Unit,
    onClose: () -> Unit,
) {
    when (state) {
        is TvOAuthFlowState.WaitingForUser -> {
            Column(
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            ) {
                Surface(
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.auth_tv_oauth_code_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = state.userCode,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(onClick = { onCopyCode(state.userCode) }) {
                            Icon(
                                Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.auth_tv_oauth_copy_code),
                            )
                        }
                        IconButton(onClick = { onOpenGoogle(state.verificationUrl) }) {
                            Icon(
                                Icons.Outlined.OpenInBrowser,
                                contentDescription = stringResource(R.string.auth_tv_oauth_continue_google),
                            )
                        }
                        IconButton(onClick = onClose) {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cancel),
                            )
                        }
                    }
                }
                TvOAuthInAppBrowser(
                    url = state.verificationUrl,
                    userCode = state.userCode,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }

        else -> {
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

                    is TvOAuthFlowState.WaitingForUser -> Unit
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(onClick = onUseFullWebLogin, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.auth_tv_oauth_use_web_login))
                }
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TvOAuthInAppBrowser(
    url: String,
    userCode: String,
    modifier: Modifier = Modifier,
) {
    val safeCode = remember(userCode) { userCode.replace("\\", "\\\\").replace("'", "\\'") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                webViewRef = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webChromeClient = WebChromeClient()
                webViewClient =
                    object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean = false

                        override fun onPageFinished(
                            view: WebView?,
                            loadedUrl: String?,
                        ) {
                            super.onPageFinished(view, loadedUrl)
                            if (loadedUrl != null && loadedUrl.contains("google.com/device")) {
                                val js =
                                    """
                                    (function() {
                                      var code = '$safeCode';
                                      var attempts = 0;
                                      function tryFill() {
                                        var input = document.querySelector('input[name="user_code"], input#user_code, input[type="text"]');
                                        if (input && !input.value) {
                                          input.focus();
                                          input.value = code;
                                          input.dispatchEvent(new Event('input', { bubbles: true }));
                                          input.dispatchEvent(new Event('change', { bubbles: true }));
                                          return true;
                                        }
                                        return !!(input && input.value);
                                      }
                                      if (!tryFill()) {
                                        var timer = setInterval(function() {
                                          attempts++;
                                          if (tryFill() || attempts >= 20) clearInterval(timer);
                                        }, 250);
                                      }
                                    })();
                                    """.trimIndent()
                                view?.evaluateJavascript(js, null)
                            }
                        }
                    }
                loadUrl(url)
            }
        },
    )
}
