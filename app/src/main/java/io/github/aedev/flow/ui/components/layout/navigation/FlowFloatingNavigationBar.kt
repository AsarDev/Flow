package io.github.aedev.flow.ui.components.layout.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.NavBarLabels
import io.github.aedev.flow.data.local.NavBarLook
import io.github.aedev.flow.ui.components.shared.MediaMiniBarDefaults
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

// Exact constants ported from shteeeb/NewTube_Plus LiquidNav.java
private const val LIQUID_BAR_HEIGHT_DP = 64f
private const val LIQUID_GROW_HEIGHT_DP = 9f
private const val LIQUID_INSET_X_DP = 6f
private const val LIQUID_INSET_Y_DP = 5f
private const val LIQUID_RIM_DP = 1.15f
private const val LIQUID_EDGE_RESISTANCE = 0.25f
private const val LIQUID_SNAP_THRESHOLD = 0.35f

private const val TRAVEL_STIFFNESS = 280.0
private const val TRAVEL_DAMPING = 31.4
private const val LIFT_STIFFNESS = 250.0
private const val LIFT_DAMPING_X = 19.0
private const val LIFT_DAMPING_Y = 22.1
private const val MATERIAL_STIFFNESS = 1000.0
private const val MATERIAL_DAMPING = 63.3
private const val HANDOVER_START = 0.92
private const val HANDOVER_TAU = 0.09
private const val GLASS_RETURN_TAU = 0.05
private const val FOLLOW_TAU = 0.05
private const val SIGN_TAU = 0.25
private const val SUBSTEP_DT = 1.0 / 240.0

private const val SQUASH_SAMPLE_WINDOW = 0.3
private const val SQUASH_SENSITIVITY = 0.00007
private const val SQUASH_MAX_DEFORMATION = 0.12
private const val SQUASH_RESPONSE_TIME = 0.18

/** One slot of the floating bar: a tab, or the "More" slot when [tab] is null. */
private data class FloatingNavSlot(
    val tab: FlowTab?,
    val name: String,
)

/**
 * Exact Jetpack Compose port of `shteeeb/NewTube_Plus`'s `LiquidNav.java`.
 *
 * The selected tab sits on a soft pill inset inside its cell (`6dp x 5dp`). Selecting another tab
 * or dragging across the bar lifts it on two under-damped springs (X damping `0.6`, Y damping
 * `0.7`) up to `9dp` taller than the bar, travels on its own spring (`stiffness = 280`,
 * `damping = 31.4`), stretches/squashes from its smoothed acceleration (`SquashModel`, clamped to
 * `±12%`), sheds a luminous rim stroke on landing, and snaps back to the flat resting pill.
 *
 * The frame loop runs via [withFrameNanos] **only while animating or dragging** and suspends
 * completely once settled — zero idle frame cost.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FlowFloatingNavigationBar(
    tabs: List<FlowTab>,
    selectedTab: FlowTab?,
    onTabSelected: (FlowTab) -> Unit,
    look: NavBarLook,
    collapsed: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    blur: BarBackdrop? = null,
) {
    val (barTabs, overflowTabs) = splitTabsForOverflow(tabs, MAX_BAR_TABS)
    val moreName = stringResource(R.string.nav_more)
    val slots =
        barTabs.map { FloatingNavSlot(it, stringResource(it.labelRes)) } +
            listOfNotNull(FloatingNavSlot(null, moreName).takeIf { overflowTabs.isNotEmpty() })

    val open =
        when (selectedTab) {
            null -> -1
            in barTabs -> barTabs.indexOf(selectedTab)
            in overflowTabs -> slots.lastIndex
            else -> -1
        }
    val labels = if (open < 0 && look.labels == NavBarLabels.SELECTED) NavBarLabels.NEVER else look.labels
    val folded = collapsed && open >= 0
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val haptic = LocalHapticFeedback.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val colors = ShortNavigationBarItemDefaults.colors()
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val rimColor = MaterialTheme.colorScheme.onSurface
    val flatFillColor = colors.selectedIndicatorColor

    val metrics = rememberFloatingNavMetrics()
    val openNames = if (labels == NavBarLabels.ALWAYS) FloatingNavNames.BELOW else FloatingNavNames.NONE
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val maxRowWidth = with(density) { windowWidth - 2 * (MediaMiniBarDefaults.CompactMargin + openNames.edgeGap).toPx() }
    val measurer = rememberTextMeasurer()
    val besideStyle = MaterialTheme.typography.labelLarge
    val belowStyle = MaterialTheme.typography.labelMedium
    val nameWidths =
        remember(slots, labels, besideStyle, belowStyle, density) {
            val style = if (labels == NavBarLabels.ALWAYS) belowStyle else besideStyle
            slots.map {
                measurer
                    .measure(it.name, style, maxLines = 1, softWrap = false)
                    .size.width
                    .toFloat()
            }
        }
    val geometry =
        remember(nameWidths, open, labels, maxRowWidth, metrics, folded) {
            floatingNavGeometry(
                nameWidths,
                open.coerceAtLeast(0),
                labels,
                maxRowWidth,
                collapsed = folded,
                metrics = metrics,
            )
        }

    val motion = remember { LiquidNavMotion(initialIndex = open.coerceAtLeast(0)) }
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var menuOpen by remember { mutableStateOf(false) }

    val onSelectSlot by rememberUpdatedState<(Int) -> Unit> { index ->
        val tab = slots.getOrNull(index)?.tab
        when {
            folded -> onExpand()
            tab != null -> onTabSelected(tab)
            overflowTabs.isNotEmpty() -> menuOpen = true
        }
    }

    // Follow external selection changes (taps, swipes, back navigation).
    LaunchedEffect(open, slots.size) {
        if (open >= 0 && slots.isNotEmpty()) {
            if (!motion.placed) {
                motion.snapTo(open)
            } else if (!motion.isDragging && open != motion.index) {
                motion.animateTo(open)
            }
        }
    }

    // Run the semi-implicit Euler simulation only while the pill is moving/dragging.
    val stepDp =
        if (slots.size >= 2 && barSize.width > 0) {
            (barSize.width.toFloat() / slots.size) / density.density
        } else if (barSize.width > 0) {
            barSize.width.toFloat() / density.density
        } else {
            64f
        }
    LaunchedEffect(motion.runToken, stepDp) {
        if (!motion.running) return@LaunchedEffect
        var lastFrameNanos = -1L
        while (motion.running) {
            val frameNanos = withFrameNanos { it }
            val dt = if (lastFrameNanos < 0L) 0.0 else ((frameNanos - lastFrameNanos) / 1e9).coerceAtMost(0.1)
            lastFrameNanos = frameNanos
            motion.tick(dt, frameNanos / 1e9, stepDp.toDouble())
        }
    }

    val belowNames = geometry.names == FloatingNavNames.BELOW
    val pillInsetX = with(density) { LIQUID_INSET_X_DP.dp.toPx() }
    val pillInsetY = with(density) { LIQUID_INSET_Y_DP.dp.toPx() }
    val pillGrowH = with(density) { LIQUID_GROW_HEIGHT_DP.dp.toPx() }
    val rimWidthPx = with(density) { LIQUID_RIM_DP.dp.toPx() }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(ShortNavigationBarDefaults.windowInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = MediaMiniBarDefaults.CompactMargin)
                .padding(bottom = FloatingToolbarDefaults.ScreenOffset),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier =
                Modifier
                    .height(LIQUID_BAR_HEIGHT_DP.dp)
                    .onSizeChanged { barSize = it }
                    .pointerInput(slots.size, folded, look.scrub, layoutDirection, barSize.width) {
                        if (!look.scrub || folded || slots.isEmpty()) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val widthPx = size.width.toFloat()
                            if (widthPx <= 0f) return@awaitEachGesture
                            val cellWidth = widthPx / slots.size
                            val startIndex = open.coerceIn(0, slots.lastIndex)
                            val logicalX = if (layoutDirection == LayoutDirection.Rtl) widthPx - down.position.x else down.position.x
                            val downCell = (logicalX / cellWidth).toInt().coerceIn(0, slots.lastIndex)
                            val heldOnSelected = downCell == startIndex
                            if (heldOnSelected) {
                                motion.startDrag()
                            }

                            var dragging = false
                            var totalDragX = 0f
                            var lastTick = startIndex
                            var cancelled = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break

                                val delta = change.positionChange()
                                val logicalDeltaX = if (layoutDirection == LayoutDirection.Rtl) -delta.x else delta.x
                                totalDragX += logicalDeltaX

                                if (!dragging && abs(totalDragX) > touchSlop) {
                                    dragging = true
                                    if (!heldOnSelected) {
                                        motion.startDrag()
                                    }
                                }

                                if (dragging) {
                                    change.consume()
                                    val last = slots.lastIndex
                                    val resistedOffset =
                                        if ((totalDragX > 0f && startIndex == last) || (totalDragX < 0f && startIndex == 0)) {
                                            totalDragX * LIQUID_EDGE_RESISTANCE
                                        } else {
                                            totalDragX
                                        }
                                    val targetPos = startIndex + resistedOffset / cellWidth
                                    motion.dragTo(targetPos)
                                    val near = targetPos.roundToInt().coerceIn(0, last)
                                    if (near != lastTick) {
                                        lastTick = near
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }

                            if (cancelled || !dragging) {
                                if (heldOnSelected) {
                                    motion.release(startIndex)
                                }
                            } else {
                                val ratio = totalDragX / cellWidth
                                val shift =
                                    when {
                                        ratio > LIQUID_SNAP_THRESHOLD -> max(1, ratio.roundToInt())
                                        ratio < -LIQUID_SNAP_THRESHOLD -> min(-1, ratio.roundToInt())
                                        else -> 0
                                    }
                                val next = (startIndex + shift).coerceIn(0, slots.lastIndex)
                                motion.release(next)
                                if (next != startIndex) {
                                    onSelectSlot(next)
                                }
                            }
                        }
                    }.drawWithContent {
                        val widthPx = size.width
                        val heightPx = size.height
                        val count = slots.size
                        val pill =
                            if (open >= 0 && count > 0 && widthPx > 0f && heightPx > 0f) {
                                computeLiquidPillRect(
                                    cellWidth = widthPx / count,
                                    barHeight = heightPx,
                                    count = count,
                                    position = motion.position,
                                    liftX = motion.liftX,
                                    liftY = motion.liftY,
                                    deviation = motion.deviation,
                                    insetX = pillInsetX,
                                    insetY = pillInsetY,
                                    growHeight = pillGrowH,
                                    rtl = layoutDirection == LayoutDirection.Rtl,
                                )
                            } else {
                                null
                            }

                        // 1) Draw bar surface + content (tab icons/labels)
                        drawContent()

                        // 2) Draw lifted lens pill OVER the bar (so it can stand 9dp taller than the bar)
                        if (pill != null && !motion.isFlat) {
                            val radius = CornerRadius(min(pill.w, pill.h) / 2f)
                            val presence = motion.glassPresence
                            val mat = motion.material
                            val lensFillAlpha = (0.14f + 0.12f * (1f - mat)) * presence.coerceIn(0f, 1f)
                            val rimAlpha = mat * ((presence - 0.45f) / 0.55f).coerceIn(0f, 1f)
                            drawRoundRect(
                                color = flatFillColor.copy(alpha = lensFillAlpha.coerceIn(0f, 0.35f)),
                                topLeft = Offset(pill.left, pill.top),
                                size = Size(pill.w, pill.h),
                                cornerRadius = radius,
                            )
                            if (rimAlpha > 0.01f) {
                                drawRoundRect(
                                    color = rimColor.copy(alpha = 0.28f * rimAlpha),
                                    topLeft = Offset(pill.left, pill.top),
                                    size = Size(pill.w, pill.h),
                                    cornerRadius = radius,
                                    style = Stroke(width = rimWidthPx),
                                )
                            }
                        }
                    },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                tonalElevation = if (blur == null) FloatingToolbarDefaults.ContainerExpandedElevation else 0.dp,
                shadowElevation = if (blur == null) FloatingToolbarDefaults.ContainerExpandedElevation else 0.dp,
                modifier = Modifier.height(LIQUID_BAR_HEIGHT_DP.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .height(LIQUID_BAR_HEIGHT_DP.dp)
                            .drawBehind {
                                // Resting FlatPill: drawn under tabs while settled (LiquidNav.FlatPill).
                                if (!motion.isFlat || open < 0 || slots.isEmpty()) return@drawBehind
                                val pill =
                                    computeLiquidPillRect(
                                        cellWidth = size.width / slots.size,
                                        barHeight = size.height,
                                        count = slots.size,
                                        position = motion.position,
                                        liftX = 0f,
                                        liftY = 0f,
                                        deviation = 0f,
                                        insetX = pillInsetX,
                                        insetY = pillInsetY,
                                        growHeight = pillGrowH,
                                        rtl = layoutDirection == LayoutDirection.Rtl,
                                    )
                                val radius = CornerRadius(min(pill.w, pill.h) / 2f)
                                drawRoundRect(
                                    color = flatFillColor,
                                    topLeft = Offset(pill.left, pill.top),
                                    size = Size(pill.w, pill.h),
                                    cornerRadius = radius,
                                )
                            },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    slots.forEachIndexed { index, slot ->
                        key(slot.tab, slot.name) {
                            val selected = index == open
                            val targetWidth = geometry.widths.getOrElse(index) { metrics.iconItem }
                            val width = animateFloatAsState(targetWidth, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "liquidItemW")
                            FloatingNavItem(
                                icon = slot.tab?.icon(selected) ?: Icons.Filled.MoreHoriz,
                                name = slot.name,
                                selected = selected,
                                names = geometry.names,
                                width = width,
                                namedWidth = targetWidth,
                                contentColor =
                                    when {
                                        !selected -> colors.unselectedIconColor
                                        belowNames -> colors.selectedIconColor
                                        else -> colors.selectedTextColorStartIconPosition
                                    },
                                pop = look.iconPop,
                                hidden = folded && index != open,
                                onClick = { onSelectSlot(index) },
                            )
                        }
                    }
                }
            }

            if (overflowTabs.isNotEmpty()) {
                Box(modifier = Modifier.align(Alignment.BottomEnd)) {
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

private data class LiquidPillRect(
    val left: Float,
    val top: Float,
    val w: Float,
    val h: Float,
)

private fun computeLiquidPillRect(
    cellWidth: Float,
    barHeight: Float,
    count: Int,
    position: Float,
    liftX: Float,
    liftY: Float,
    deviation: Float,
    insetX: Float,
    insetY: Float,
    growHeight: Float,
    rtl: Boolean,
): LiquidPillRect {
    val restW = (cellWidth - 2f * insetX).coerceAtLeast(1f)
    val restH = (barHeight - 2f * insetY).coerceAtLeast(1f)
    val liftH = barHeight + growHeight
    val liftW = liftH * restW / restH
    val w = (restW + (liftW - restW) * liftX) * (1f + deviation)
    val h = (restH + (liftH - restH) * liftY) * (1f - deviation)
    val logicalCenter =
        if (count <= 1) {
            cellWidth / 2f
        } else {
            val low = floor(position).toInt().coerceIn(0, count - 2)
            val a = (low + 0.5f) * cellWidth
            val b = (low + 1.5f) * cellWidth
            a + (b - a) * (position - low)
        }
    val cx = if (rtl) (cellWidth * count) - logicalCenter else logicalCenter
    val cy = barHeight / 2f
    return LiquidPillRect(
        left = cx - w / 2f,
        top = cy - h / 2f,
        w = w,
        h = h,
    )
}

/**
 * Exact frame-by-frame physics engine ported from `shteeeb/NewTube_Plus`'s `LiquidNav.Motion`.
 */
@Stable
private class LiquidNavMotion(
    initialIndex: Int,
) {
    var position by mutableFloatStateOf(initialIndex.toFloat())
        private set
    var liftX by mutableFloatStateOf(0f)
        private set
    var liftY by mutableFloatStateOf(0f)
        private set
    var material by mutableFloatStateOf(0f)
        private set
    var deviation by mutableFloatStateOf(0f)
        private set
    var glassPresence by mutableFloatStateOf(0f)
        private set
    var isFlat by mutableStateOf(true)
        private set
    var running by mutableStateOf(false)
        private set
    var runToken by mutableIntStateOf(0)
        private set
    var placed: Boolean = false
        private set
    var index: Int = initialIndex
        private set
    val isDragging: Boolean get() = dragging

    private var travelPos = initialIndex.toDouble()
    private var travelVel = 0.0
    private var travelTarget = initialIndex.toDouble()
    private var travelFrom = initialIndex.toDouble()
    private var travelActive = false
    private var lifted = false
    private var liftXPos = 0.0
    private var liftXVel = 0.0
    private var liftYPos = 0.0
    private var liftYVel = 0.0
    private var liftPos = 0.0
    private var liftVel = 0.0
    private var dragging = false
    private var dragTarget = initialIndex.toDouble()
    private var dragFollow = initialIndex.toDouble()
    private var travelSign = 0.0
    private var travelSignEased = 0.0
    private var handover = 1.0
    private var squash = 0.0
    private val squashModel = SquashModel()

    fun snapTo(target: Int) {
        placed = true
        index = target
        travelPos = target.toDouble()
        travelTarget = target.toDouble()
        travelFrom = target.toDouble()
        travelVel = 0.0
        travelActive = false
        dragging = false
        lifted = false
        liftXPos = 0.0
        liftXVel = 0.0
        liftYPos = 0.0
        liftYVel = 0.0
        liftPos = 0.0
        liftVel = 0.0
        handover = 1.0
        squash = 0.0
        squashModel.stop()
        travelSign = 0.0
        travelSignEased = 0.0
        publish()
        isFlat = true
        running = false
    }

    fun animateTo(next: Int) {
        placed = true
        if (next == index) return
        index = next
        travelActive = true
        lifted = true
        travelFrom = travelPos
        travelTarget = next.toDouble()
        travelSign = signOfTravel(travelTarget - travelFrom)
        isFlat = false
        ensureRunning()
    }

    fun startDrag() {
        dragging = true
        travelActive = false
        lifted = true
        travelSign = 0.0
        dragFollow = travelPos
        dragTarget = travelPos
        travelVel = 0.0
        isFlat = false
        ensureRunning()
    }

    fun dragTo(target: Float) {
        if (dragging) {
            dragTarget = target.toDouble()
        }
    }

    fun release(next: Int) {
        if (!dragging) return
        val from = dragFollow
        dragging = false
        index = next
        travelActive = true
        travelPos = from
        travelVel = 0.0
        travelFrom = from
        travelTarget = next.toDouble()
        travelSign = signOfTravel(travelTarget - travelFrom)
        ensureRunning()
    }

    private fun ensureRunning() {
        if (!running) {
            running = true
            runToken++
        }
    }

    fun tick(
        dt: Double,
        now: Double,
        stepDp: Double,
    ) {
        // 1) Travel spring.
        var travelSettled = true
        if (travelActive) {
            val (nextPos, nextVel) = springStep(travelPos, travelVel, travelTarget, dt, TRAVEL_STIFFNESS, TRAVEL_DAMPING)
            travelPos = nextPos
            travelVel = nextVel
            travelSettled = abs(travelPos - travelTarget) < 0.003 && abs(travelVel) < 0.05
            if (travelSettled) {
                travelPos = travelTarget
                travelVel = 0.0
            }
        }
        // 2) Smooth finger chase while dragging.
        if (dragging) {
            dragFollow += (dragTarget - dragFollow) * (1.0 - exp(-dt / FOLLOW_TAU))
        }
        // 3) Lift springs: held for the journey, released on landing.
        if (!dragging && (travelSettled || travelProgress() >= HANDOVER_START)) {
            lifted = false
        }
        val liftTarget = if (lifted) 1.0 else 0.0
        val (nx, nvx) = stepLift(liftXPos, liftXVel, liftTarget, dt, LIFT_STIFFNESS, LIFT_DAMPING_X)
        liftXPos = nx
        liftXVel = nvx
        val (ny, nvy) = stepLift(liftYPos, liftYVel, liftTarget, dt, LIFT_STIFFNESS, LIFT_DAMPING_Y)
        liftYPos = ny
        liftYVel = nvy
        val (nm, nvm) = stepLift(liftPos, liftVel, liftTarget, dt, MATERIAL_STIFFNESS, MATERIAL_DAMPING)
        liftPos = nm
        liftVel = nvm
        val liftSettled = !lifted && liftXPos == 0.0 && liftYPos == 0.0 && liftPos == 0.0

        // 4) Deflation outlives travel spring.
        if (travelActive && travelSettled && liftSettled && !dragging) {
            travelActive = false
        }
        // 5) Squash/stretch from acceleration.
        val frac = if (dragging) dragFollow else travelPos
        if (stepDp > 0.0) {
            if (!squashModel.tracking) squashModel.start()
            squash = squashModel.track(frac * stepDp, now, dt)
            if (travelSignEased == 0.0) {
                travelSignEased = travelSign
            } else if (travelSignEased != travelSign) {
                travelSignEased += (travelSign - travelSignEased) * (1.0 - exp(-dt / SIGN_TAU))
                if (abs(travelSign - travelSignEased) < 0.01) {
                    travelSignEased = travelSign
                }
            }
            val key = travelSignEased
            if (key != 0.0) {
                squash = squash * (1.0 - abs(key)) - key * abs(squash)
            }
        }
        // 6) Hand-off rides the landing with the deflation.
        val handoverTarget = if (lifted) 0.0 else 1.0
        val tau = if (handoverTarget > handover) HANDOVER_TAU else GLASS_RETURN_TAU
        handover += (handoverTarget - handover) * (1.0 - exp(-dt / tau))
        if (abs(handoverTarget - handover) < 0.002) {
            handover = handoverTarget
        }

        val settled = !travelActive && !dragging && liftSettled && abs(squash) < 0.0005 && handover >= 1.0
        if (settled) {
            squashModel.stop()
            squash = 0.0
            travelSign = 0.0
            travelSignEased = 0.0
        }
        publish()
        isFlat = settled
        if (settled) {
            running = false
        }
    }

    private fun publish() {
        position = (if (dragging) dragFollow else travelPos).toFloat()
        liftX = liftXPos.toFloat()
        liftY = liftYPos.toFloat()
        material = liftPos.coerceIn(0.0, 1.0).toFloat()
        deviation = squash.toFloat()
        glassPresence = (1.0 - handover).coerceIn(0.0, 1.0).toFloat()
    }

    private fun travelProgress(): Double {
        val span = abs(travelTarget - travelFrom)
        if (span < 1e-6) return 1.0
        return (1.0 - abs(travelTarget - travelPos) / span).coerceIn(0.0, 1.0)
    }

    private fun signOfTravel(span: Double): Double = if (abs(span) < 1e-6) 0.0 else sign(span)

    private fun springStep(
        x: Double,
        vel: Double,
        target: Double,
        dt: Double,
        stiffness: Double,
        damping: Double,
    ): Pair<Double, Double> {
        var t = dt
        var px = x
        var pv = vel
        while (t > 0.0) {
            val step = if (t > SUBSTEP_DT) SUBSTEP_DT else t
            val accel = -stiffness * (px - target) - damping * pv
            pv += accel * step
            px += pv * step
            t -= step
        }
        return px to pv
    }

    private fun stepLift(
        x: Double,
        vel: Double,
        target: Double,
        dt: Double,
        stiffness: Double,
        damping: Double,
    ): Pair<Double, Double> {
        val (nx, nv) = springStep(x, vel, target, dt, stiffness, damping)
        return if (abs(nx - target) < 0.0008 && abs(nv) < 0.01) target to 0.0 else nx to nv
    }

    private class SquashModel {
        private val history = ArrayList<Pair<Double, Double>>()
        var tracking = false
            private set
        private var value = 0.0

        fun start() {
            history.clear()
            value = 0.0
            tracking = true
        }

        fun stop() {
            tracking = false
            history.clear()
            value = 0.0
        }

        fun track(
            x: Double,
            now: Double,
            dt: Double,
        ): Double {
            if (!tracking) return value
            history.add(x to now)
            val cutoff = now - SQUASH_SAMPLE_WINDOW
            while (history.isNotEmpty() && history.first().second < cutoff) {
                history.removeAt(0)
            }
            val raw = (averageAcceleration() * SQUASH_SENSITIVITY).coerceIn(-SQUASH_MAX_DEFORMATION, SQUASH_MAX_DEFORMATION)
            val ease = (dt / SQUASH_RESPONSE_TIME).coerceIn(0.0, 1.0)
            value += (raw - value) * ease
            return value
        }

        private fun averageAcceleration(): Double {
            if (history.size < 3) return 0.0
            val velocities = ArrayList<Pair<Double, Double>>(history.size)
            for (i in 1 until history.size) {
                val dt = history[i].second - history[i - 1].second
                if (dt <= 0.0) continue
                velocities.add(
                    ((history[i].first - history[i - 1].first) / dt) to
                        ((history[i].second + history[i - 1].second) / 2.0),
                )
            }
            if (velocities.size < 2) return 0.0
            var total = 0.0
            var count = 0
            for (i in 1 until velocities.size) {
                val dt = velocities[i].second - velocities[i - 1].second
                if (dt <= 0.0) continue
                total += (velocities[i].first - velocities[i - 1].first) / dt
                count++
            }
            return if (count == 0) 0.0 else total / count
        }
    }
}
