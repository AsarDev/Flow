package io.github.aedev.flow.ui.screens.settings.profiles

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.data.profile.Profile
import io.github.aedev.flow.data.profile.ProfileRegistry
import io.github.aedev.flow.data.profile.displayName
import io.github.aedev.flow.ui.components.profiles.ProfileAvatar
import io.github.aedev.flow.ui.components.settings.SettingsDestination
import io.github.aedev.flow.ui.components.settings.SettingsPage
import io.github.aedev.flow.ui.components.settings.SettingsTarget
import io.github.aedev.flow.ui.components.settings.nav
import io.github.aedev.flow.ui.components.settings.notice
import io.github.aedev.flow.ui.components.settings.switch
import io.github.aedev.flow.ui.screens.settings.index.ProfilesIndex

/** Every profile on this device: open one's settings, or add another, up to [ProfileRegistry.MAX_PROFILES]. */
@Composable
internal fun ProfilesScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
    onNavigate: (SettingsTarget) -> Unit,
    viewModel: ProfilesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val synced by viewModel.synced.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    ProfilesMessageEffect(message, snackbarHostState, viewModel::consumeMessage)

    SettingsPage(
        title = stringResource(R.string.profiles_title),
        onBack = onBack,
        highlight = highlight,
        snackbarHostState = snackbarHostState,
    ) {
        val entry = viewModel.profileEntry
        if (entry != null) {
            group(key = "profiles.youtube", header = R.string.auth_sign_in_title) {
                row("profiles.youtube.account") { shape ->
                    entry.Row(shape = shape, closeSheet = {})
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProfileRow(
    profile: Profile,
    running: Boolean,
    syncs: Boolean,
    enabled: Boolean,
    shape: Shape,
    onEdit: () -> Unit,
) {
    val name = profile.displayName(LocalContext.current)
    val status =
        listOfNotNull(
            stringResource(R.string.profiles_in_use).takeIf { running },
            stringResource(R.string.profiles_default_syncs).takeIf { syncs },
        ).joinToString(" · ")

    SegmentedListItem(
        onClick = onEdit,
        enabled = enabled,
        selected = running,
        verticalAlignment = Alignment.CenterVertically,
        shapes = ListItemDefaults.shapes(shape = shape),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        leadingContent = { ProfileAvatar(profile) },
        supportingContent = status.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
        trailingContent = {
            IconButton(onClick = onEdit, enabled = enabled) {
                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.profiles_settings_for, name))
            }
        },
    ) {
        Text(name)
    }
}
