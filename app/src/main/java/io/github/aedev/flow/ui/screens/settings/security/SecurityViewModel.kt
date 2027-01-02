package io.github.aedev.flow.ui.screens.settings.security

import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.ui.screens.settings.SettingsViewModel
import javax.inject.Inject

/** Biometric AppLock was removed to reduce APK size. */
@HiltViewModel
class SecurityViewModel
    @Inject
    constructor(
        private val preferences: PlayerPreferences,
    ) : SettingsViewModel()
