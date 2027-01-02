package io.github.aedev.flow.ui.screens.subscriptions

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.data.innertube.SubscriptionRefreshStage
import io.github.aedev.flow.ui.components.shared.LocalDpadNavigation

private val StatusHorizontalPadding = 12.dp
private val ProgressVerticalPadding = 4.dp
private val TextVerticalPadding = 2.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SubscriptionsRefreshStatus(
    stage: SubscriptionRefreshStage,
    processedChannels: Int,
    totalChannels: Int,
    lastRefreshText: String?,
    lastRefreshVideoCount: Int,
    showLastRefreshVideoCount: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Refresh runs silently in the background; no visible status banner or video count text.
    // A remote can't pull. The button stays through a refresh, so it keeps the remote's focus.
    if (LocalDpadNavigation.current) {
        FilledTonalButton(
            onClick = onRefresh,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.padding(horizontal = StatusHorizontalPadding, vertical = ProgressVerticalPadding),
        ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.action_refresh))
        }
    }
}
