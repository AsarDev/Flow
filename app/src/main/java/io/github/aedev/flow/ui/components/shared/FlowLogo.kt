package io.github.aedev.flow.ui.components.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.util.AppIcons

private const val LOGO_ASPECT = 48f / 36f

/**
 * The app's badge, drawn in theme colours so it follows every palette AND matches the selected
 * launcher icon (renders the Fusion Kinetic Signal Play glyph when `.IconFusion` is active).
 */
@Composable
fun FlowLogo(
    modifier: Modifier = Modifier,
    shapeColor: Color = MaterialTheme.colorScheme.primary,
    glyphColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val context = LocalContext.current
    val preferences = remember(context) { PlayerPreferences(context.applicationContext) }
    val selectedIcon by preferences.selectedAppIcon.collectAsState(initial = AppIcons.DEFAULT_SUFFIX)
    val glyphRes =
        if (selectedIcon == ".IconFusion") {
            R.drawable.ic_fusion_badge_glyph
        } else {
            R.drawable.ic_flow_badge_glyph
        }
    Box(modifier.aspectRatio(LOGO_ASPECT)) {
        Icon(
            painter = painterResource(R.drawable.ic_flow_badge_shape),
            contentDescription = null,
            tint = shapeColor,
            modifier = Modifier.fillMaxSize(),
        )
        Icon(
            painter = painterResource(glyphRes),
            contentDescription = null,
            tint = glyphColor,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
