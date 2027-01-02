package io.github.aedev.flow.ui.components.shared

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Mandatory sign-in gate shown on Home and Shorts when no YouTube account is signed in.
 * Launches the YouTube auth sign-in screen directly using the app's GoogleLoginActivity.
 */
@Composable
fun YouTubeLoginGate(
    modifier: Modifier = Modifier,
    onLoginClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Sign in with YouTube",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Sign in with your YouTube account to load your personalized Home feed, Shorts feed, subscriptions, watch history, liked videos, and playlists.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = {
                    if (onLoginClick != null) {
                        onLoginClick()
                    } else {
                        runCatching {
                            val intent =
                                Intent().setClassName(
                                    context,
                                    "io.github.aedev.flow.auth.login.GoogleLoginActivity",
                                )
                            context.startActivity(intent)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(0.75f).height(48.dp),
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Text(
                    text = "Login with YouTube",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
