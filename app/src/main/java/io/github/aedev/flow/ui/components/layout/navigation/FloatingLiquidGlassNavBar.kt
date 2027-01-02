package io.github.aedev.flow.ui.components.layout.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.NavBarLabels
import io.github.aedev.flow.ui.utils.backdropBlur
import kotlin.math.min

private val PillShape = RoundedCornerShape(percent = 50)
private val FloatingPillHeight = 60.dp
private val FloatingPillBottomMargin = 12.dp
private val FloatingPillHorizontalMargin = 16.dp
private val FloatingPillInnerPadding = 4.dp
private val FloatingItemMinWidth = 62.dp

/**
 * iOS 26 / YouTube iPhone-style "Liquid Glass" floating pill navigation bar.
 *
 * Uses the existing [backdropBlur] GPU RenderEffect pipeline on Android 12+ with a clean
 * translucent glass fallback on older devices, a crisp diagonal specular glass rim, and a
 * fluid inner glass indicator driven purely in [drawBehind] with continuous finger scrubbing.
 */
@Composable
internal fun FloatingLiquidGlassNavBar(
    tabs: List<FlowTab>,
    selectedTab: FlowTab?,
    onTabSelected: (FlowTab) -> Unit,
    modifier: Modifier = Modifier,
    labels: NavBarLabels = NavBarLabels.ALWAYS,
    scrub: Boolean = true,
    bouncy: Boolean = false,
    blur: BarBackdrop? = null,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f || isSystemInDarkTheme()
    val glassTint =
        if (isDark) {
            Color.Black.copy(alpha = 0.42f)
        } else {
            Color.White.copy(alpha = 0.58f)
        }
    val fallbackFill =
        if (isDark) {
            Color.Black.copy(alpha = 0.72f)
        } else {
            Color.White.copy(alpha = 0.82f)
        }
    val rimBrush =
        Brush.linearGradient(
            colors =
                listOf(
                    Color.White.copy(alpha = if (isDark) 0.34f else 0.75f),
                    Color.White.copy(alpha = if (isDark) 0.14f else 0.35f),
                    Color.White.copy(alpha = if (isDark) 0.08f else 0.22f),
                ),
        )
    val indicatorFill =
        if (isDark) {
            Color.White.copy(alpha = 0.18f)
        } else {
            Color.Black.copy(alpha = 0.10f)
        }
    val indicatorHighlight = Color.White.copy(alpha = if (isDark) 0.28f else 0.55f)
    val activeContentColor = if (isDark) Color.White else Color.Black
    val inactiveContentColor = activeContentColor.copy(alpha = 0.68f)

    val (barTabs, overflowTabs) = splitTabsForOverflow(tabs, MAX_BAR_TABS)
    val moreName = stringResource(R.string.nav_more)
    val slots =
        barTabs.map { BarSlot(it, stringResource(it.labelRes)) } +
            listOfNotNull(BarSlot(null, moreName).takeIf { overflowTabs.isNotEmpty() })
    val count = slots.size.coerceAtLeast(1)
    val open =
        when (selectedTab) {
            null -> -1
            in barTabs -> barTabs.indexOf(selectedTab)
            in overflowTabs -> slots.lastIndex
            else -> -1
        }

    val scrubState = remember { NavScrubState() }
    val lastOpen = remember { intArrayOf(open.coerceAtLeast(0)) }
    if (open >= 0) lastOpen[0] = open
    val target = if (scrubState.hover >= 0) scrubState.hover else lastOpen[0]
    val span = rememberTravellingSpan(target.toFloat(), bouncy)
    val currentSelect by rememberUpdatedState(onTabSelected)
    val scrubModifier =
        rememberNavScrubModifier(
            state = scrubState,
            enabled = scrub,
            itemAt = { x, width -> (x / (width.toFloat() / count)).toInt().coerceIn(0, count - 1) },
            onSelect = { idx -> slots.getOrNull(idx)?.tab?.let(currentSelect) },
        )
    var menuOpen by remember { mutableStateOf(false) }

    Box(
        modifier =
            modifier
                .windowInsetsPadding(
                    ShortNavigationBarDefaults.windowInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                ).padding(start = FloatingPillHorizontalMargin, end = FloatingPillHorizontalMargin, bottom = FloatingPillBottomMargin),
        contentAlignment = Alignment.Center,
    ) {
        val surfaceModifier =
            Modifier
                .shadow(elevation = 16.dp, shape = PillShape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.45f))
                .clip(PillShape)
                .then(
                    if (blur != null) {
                        Modifier.backdropBlur(
                            backdrop = blur.backdrop,
                            tint = glassTint,
                            fallback = fallbackFill,
                            shape = PillShape,
                            blurred = blur.inSight,
                        )
                    } else {
                        Modifier.background(fallbackFill, PillShape)
                    },
                ).border(width = 0.8.dp, brush = rimBrush, shape = PillShape)
                .height(FloatingPillHeight)
                .padding(FloatingPillInnerPadding)

        Box(modifier = surfaceModifier) {
            Row(
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .then(scrubModifier)
                        .drawBehind {
                            if (count <= 0) return@drawBehind
                            val slotWidth = size.width / count.toFloat()
                            val startIdx = min(span.start, span.end)
                            val endIdx = maxOf(span.start, span.end)
                            val baseLeft = startIdx * slotWidth
                            val baseRight = (endIdx + 1f) * slotWidth
                            val baseWidth = (baseRight - baseLeft).coerceAtLeast(slotWidth)
                            val width = baseWidth * span.widthScale
                            val centerX = (baseLeft + baseRight) / 2f
                            val left = (centerX - width / 2f).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
                            val height = size.height * span.heightScale
                            val top = (size.height - height) / 2f
                            val radius = CornerRadius(height / 2f, height / 2f)
                            drawRoundRect(
                                color = indicatorFill,
                                topLeft = Offset(left, top),
                                size = Size(width, height),
                                cornerRadius = radius,
                            )
                            // Faint top specular rim inside the active liquid pill.
                            drawLine(
                                color = indicatorHighlight,
                                start = Offset(left + height * 0.4f, top + 1.dp.toPx()),
                                end = Offset(left + width - height * 0.4f, top + 1.dp.toPx()),
                                strokeWidth = 0.8.dp.toPx(),
                            )
                        },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                slots.forEachIndexed { index, slot ->
                    val selected = index == open
                    val showsLabel = labels.shows(selected)
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .widthIn(min = FloatingItemMinWidth)
                                .fillMaxHeight()
                                .clip(PillShape)
                                .indication(interaction, ripple(color = activeContentColor))
                                .selectable(
                                    selected = selected,
                                    onClick = {
                                        if (slot.tab == null) menuOpen = true else currentSelect(slot.tab)
                                    },
                                    role = Role.Tab,
                                    interactionSource = interaction,
                                    indication = null,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            val libraryAvatarUrl = if (slot.tab == FlowTab.Library) LocalLibraryAvatarUrl.current else null
                            if (!libraryAvatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = libraryAvatarUrl,
                                    contentDescription = if (showsLabel) null else slot.name,
                                    contentScale = ContentScale.Crop,
                                    modifier =
                                        Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (selected) {
                                                    Modifier.border(1.5.dp, activeContentColor, CircleShape)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                )
                            } else {
                                Icon(
                                    imageVector = slot.tab?.icon(selected) ?: Icons.Filled.MoreHoriz,
                                    contentDescription = if (showsLabel) null else slot.name,
                                    tint = if (selected) activeContentColor else inactiveContentColor,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            if (showsLabel) {
                                Text(
                                    text = slot.name,
                                    color = if (selected) activeContentColor else inactiveContentColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (slot.tab == null) {
                            FlowTabOverflowMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                tabs = overflowTabs,
                                selectedTab = selectedTab,
                                onTabSelected = onTabSelected,
                            )
                        }
                    }
                }
            }
        }
    }
}
