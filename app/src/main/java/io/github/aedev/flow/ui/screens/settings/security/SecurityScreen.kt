package io.github.aedev.flow.ui.screens.settings.security

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.settings.SettingsPage

/** Biometric AppLock was removed to reduce APK size. */
@Composable
internal fun SecurityScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
) {
    SettingsPage(
        title = stringResource(R.string.settings_security_title),
        onBack = onBack,
        highlight = highlight,
    ) {
        // AppLock removed.
    }
}
