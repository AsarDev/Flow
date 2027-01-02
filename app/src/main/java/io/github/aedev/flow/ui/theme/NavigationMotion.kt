package io.github.aedev.flow.ui.theme

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset

/**
 * Motion for moving between screens. The theme's motion scheme has no spec that fits: its spatial
 * springs overshoot, and a page sliding the full width of the window overshoots into a strip of
 * the page beside it.
 */
object NavigationMotion {
    /** A page sliding in or out: critically damped, settling in about 250 ms. */
    val PageSlide: FiniteAnimationSpec<IntOffset> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = PAGE_SLIDE_STIFFNESS, visibilityThreshold = IntOffset(1, 1))

    /** The same slide on a low-RAM phone or with battery saver on: over in about 150 ms, so fewer frames are drawn. */
    val PageSlideBrisk: FiniteAnimationSpec<IntOffset> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = PAGE_SLIDE_BRISK_STIFFNESS, visibilityThreshold = IntOffset(1, 1))

    /** Artwork flying from a card to the cover of the page it opened, in step with the page slide. */
    val ArtworkBounds: FiniteAnimationSpec<Rect> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = PAGE_SLIDE_STIFFNESS, visibilityThreshold = Rect.VisibilityThreshold)

    /** Overlapping fade-out between top-level tabs: quick and crisp without a blank flash. */
    val TabFadeOut: FiniteAnimationSpec<Float> = tween(TAB_FADE_OUT_MS, easing = FastOutLinearInEasing)

    /** The new tab fading straight in so switching feels instant like YouTube. */
    val TabFadeIn: FiniteAnimationSpec<Float> = tween(TAB_FADE_IN_MS, easing = FastOutSlowInEasing)

    /** Critically-damped glide for the bottom navigation pill indicator (zero wobble/overshoot). */
    val TabIndicatorSlide: FiniteAnimationSpec<Float> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = TAB_INDICATOR_STIFFNESS, visibilityThreshold = 0.001f)

    /**
     * The bar's tab highlight when it bounces: about 12% past its tab and back over some 400 ms. The scheme's fast
     * spatial spring overshoots too, but settles in about 200 ms, too quickly to read as a bounce.
     */
    val TabHighlightBounce: FiniteAnimationSpec<Float> =
        spring(dampingRatio = TAB_BOUNCE_DAMPING, stiffness = TAB_BOUNCE_STIFFNESS)
}

private const val PAGE_SLIDE_STIFFNESS = 500f
private const val PAGE_SLIDE_BRISK_STIFFNESS = 1400f
private const val TAB_FADE_IN_MS = 120
private const val TAB_FADE_OUT_MS = 80
private const val TAB_INDICATOR_STIFFNESS = 480f
private const val TAB_BOUNCE_DAMPING = 0.55f
private const val TAB_BOUNCE_STIFFNESS = 380f
