package io.github.aedev.flow.auth.ui

import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.auth.account.YouTubeAccounts
import io.github.aedev.flow.auth.oauth.TvDeviceOAuthClient
import io.github.aedev.flow.auth.oauth.TvOAuthLoginActivity
import io.github.aedev.flow.auth.oauth.TvOAuthTokenStore
import io.github.aedev.flow.auth.session.SessionState
import io.github.aedev.flow.ui.components.profiles.ProfileSheetEntry
import io.github.aedev.flow.ui.components.shared.FlowNavRow
import javax.inject.Inject

/** The profile sheet's YouTube row: sign in when signed out, the account page otherwise. */
class YouTubeProfileEntry
    @Inject
    constructor(
        private val accounts: YouTubeAccounts,
        private val tvOAuthTokenStore: TvOAuthTokenStore,
        private val tvOAuthClient: TvDeviceOAuthClient,
    ) : ProfileSheetEntry {
        @Composable
        override fun Row(
            shape: Shape,
            closeSheet: () -> Unit,
        ) {
            LaunchedEffect(Unit) {
                accounts.awaitRestored()
                if (tvOAuthTokenStore.current() != null) {
                    tvOAuthClient.ensureSyncedAndFresh()
                }
            }
            val context = LocalContext.current
            val state by accounts.state.collectAsStateWithLifecycle()
            val tvToken by tvOAuthTokenStore.token.collectAsStateWithLifecycle()
            val signedIn = state as? SessionState.Active
            val tvSignedIn = signedIn == null && tvToken != null
            val effectiveAvatar = signedIn?.session?.display?.avatarUrl ?: tvToken?.accountAvatarUrl
            val hasActiveAccount = signedIn != null || tvSignedIn
            FlowNavRow(
                title =
                    signedIn?.session?.display?.name
                        ?: tvToken?.accountName?.takeIf { it.isNotBlank() }
                        ?: if (tvSignedIn) {
                            stringResource(R.string.auth_tv_oauth_connected_title)
                        } else {
                            stringResource(R.string.auth_sign_in_title)
                        },
                supportingText =
                    when {
                        state is SessionState.Active -> {
                            signedIn?.session?.display?.handle?.let {
                                stringResource(
                                    R.string.auth_account_handle,
                                    it,
                                )
                            }
                        }

                        state is SessionState.Expired -> {
                            stringResource(R.string.auth_account_signed_out_by_youtube)
                        }

                        tvSignedIn -> {
                            tvToken?.accountHandle?.takeIf { it.isNotBlank() }?.let {
                                stringResource(R.string.auth_account_handle, it)
                            } ?: tvToken?.accountEmail?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.auth_tv_oauth_connected_summary)
                        }

                        else -> {
                            stringResource(R.string.auth_sign_in_summary)
                        }
                    },
                leadingIcon =
                    Icons.AutoMirrored.Outlined.Login
                        .takeIf { !hasActiveAccount },
                leadingContent =
                    if (hasActiveAccount && effectiveAvatar != null) {
                        { AccountAvatar(effectiveAvatar, RowAvatarSize) }
                    } else {
                        null
                    },
                showChevron = hasActiveAccount,
                shape = shape,
                onClick = {
                    closeSheet()
                    val target =
                        if (state == SessionState.SignedOut && tvToken == null) {
                            io.github.aedev.flow.auth.login.GoogleLoginActivity::class.java
                        } else {
                            YouTubeAccountActivity::class.java
                        }
                    context.startActivity(Intent(context, target))
                },
            )
        }

        @Composable
        override fun avatarUrl(): String? {
            LaunchedEffect(Unit) {
                accounts.awaitRestored()
                tvOAuthTokenStore.current()
            }
            val state by accounts.state.collectAsStateWithLifecycle()
            val tvToken by tvOAuthTokenStore.token.collectAsStateWithLifecycle()
            return (state as? SessionState.Active)?.session?.display?.avatarUrl ?: tvToken?.accountAvatarUrl
        }
    }

private val RowAvatarSize = 24.dp
