package io.github.aedev.flow.ui.components.shorts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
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
 * YouTube Shorts floating top bar:
 * - While playing: minimal right-aligned Search + horizontal 3-dots.
 * - While paused: "Shorts ⌄" on the left + Mute/Volume, Search, and horizontal 3-dots on the right.
 * No Google Lens button.
 */
@Composable
internal fun ShortsTopBar(
    visible: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    isPaused: Boolean = false,
    isMuted: Boolean = false,
    onToggleMute: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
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
        when {
            showBackButton -> {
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
            }

            isPaused -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.shorts),
                        style = MaterialTheme.typography.titleLarge.copy(shadow = ShortsOverlayDefaults.TextShadow),
                        fontWeight = FontWeight.Bold,
                        color = PlayerScrimContent,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = PlayerScrimContent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            else -> {
                Spacer(modifier = Modifier.width(1.dp))
            }
        }

        if (!showBackButton) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPaused && onToggleMute != null) {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.size(BackButtonSize),
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = PlayerScrimContent,
                            modifier = Modifier.size(BackIconSize),
                        )
                    }
                }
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
                if (onMoreClick != null) {
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier.size(BackButtonSize),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = PlayerScrimContent,
                            modifier = Modifier.size(BackIconSize),
                        )
                    }
                }
            }
        }
    }
}
