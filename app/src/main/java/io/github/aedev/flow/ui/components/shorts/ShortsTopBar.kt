package io.github.aedev.flow.ui.components.shorts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.theme.PlayerScrimContent

private val TopBarHorizontalPadding = 12.dp
private val BackButtonSize = 40.dp
private val BackIconSize = 26.dp

/**
 * The floating strip over the top of the reel — crisp, borderless YouTube Shorts style.
 */
@Composable
internal fun ShortsTopBar(
    visible: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
) {
    if (!visible) return

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = TopBarHorizontalPadding, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBackButton) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(BackButtonSize),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.btn_back),
                    tint = PlayerScrimContent,
                    modifier = Modifier.size(BackIconSize),
                )
            }
        } else {
            Text(
                text = stringResource(R.string.shorts),
                style = MaterialTheme.typography.titleLarge.copy(shadow = ShortsOverlayDefaults.TextShadow),
                fontWeight = FontWeight.Bold,
                color = PlayerScrimContent,
            )
            if (onSearch != null) {
                IconButton(
                    onClick = onSearch,
                    modifier = Modifier.size(BackButtonSize),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search),
                        tint = PlayerScrimContent,
                        modifier = Modifier.size(BackIconSize),
                    )
                }
            }
        }
    }
}
