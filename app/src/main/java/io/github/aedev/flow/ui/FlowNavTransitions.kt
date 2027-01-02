package io.github.aedev.flow.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import androidx.navigation.NavBackStackEntry
import io.github.aedev.flow.ui.components.layout.navigation.FlowTab
import io.github.aedev.flow.ui.theme.NavigationMotion

// MeeTube MobileRecapActivity.java morph easing & durations
private val MeeTubeMorphEnterEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val MeeTubeMorphExitEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val SettingsButtonOrigin = TransformOrigin(0.92f, 0.06f)
private val NotificationsButtonOrigin = TransformOrigin(0.80f, 0.06f)
private val SearchButtonOrigin = TransformOrigin(0.68f, 0.06f)
private const val MORPH_ENTER_MS = 560
private const val MORPH_EXIT_MS = 500

/** How the screen changes between two back stack entries. */
internal enum class NavTransitionKind {
    /** A route that leaves on its first frame is involved: nothing moves. */
    NONE,

    /** Between two tabs' first screens: a fade-through, since neither is deeper than the other. */
    TAB,

    /** Into or out of a page: it slides in from the edge. */
    PAGE,

    /** Settings, Search & Notifications open/close: MeeTube Recap 2026 button-origin morph. */
    MORPH,
}

private val INSTANT_ROUTES =
    setOf(
        MUSIC_PLAYER_ROUTE_PATTERN,
        LINKED_PLAYLIST_ROUTE_PATTERN,
        LINKED_VIDEOS_ROUTE_PATTERN,
        PLAYER_ROUTE_PATTERN,
        ON_REPEAT_SHUFFLE_ROUTE,
        WIDGET_PLAYLIST_ROUTE,
    )

private fun isMorphRoute(route: String?): Boolean =
    route == "settings" ||
        route?.startsWith("settings?") == true ||
        route == "search" ||
        route?.startsWith("search?") == true ||
        route == "notifications" ||
        route?.startsWith("notifications?") == true

private fun morphOriginFor(
    fromRoute: String?,
    toRoute: String?,
): TransformOrigin {
    val route = listOfNotNull(toRoute, fromRoute).firstOrNull(::isMorphRoute)
    return when {
        route?.startsWith("search") == true -> SearchButtonOrigin
        route?.startsWith("notifications") == true -> NotificationsButtonOrigin
        else -> SettingsButtonOrigin
    }
}

/** Search counts as a tab only when the bar has a Search tab; otherwise it is a page over the tab it was opened from. */
internal fun navTransitionKind(
    fromRoute: String?,
    fromTab: FlowTab?,
    toRoute: String?,
    toTab: FlowTab?,
    searchIsTab: Boolean,
): NavTransitionKind {
    if (fromRoute in INSTANT_ROUTES || toRoute in INSTANT_ROUTES) return NavTransitionKind.NONE
    if (isMorphRoute(fromRoute) || isMorphRoute(toRoute)) return NavTransitionKind.MORPH
    val searchInvolved = fromTab == FlowTab.Search || toTab == FlowTab.Search
    val twoTabs = fromTab != null && toTab != null && fromTab != toTab
    return if (twoTabs && (!searchInvolved || searchIsTab)) NavTransitionKind.TAB else NavTransitionKind.PAGE
}

/**
 * The NavHost's transitions. A page slides in over the page it came from, which drifts a quarter
 * of the way out underneath. Only translation changes, so neither page needs an offscreen layer.
 * With [reducedMotion] (a low-RAM phone, battery saver) tabs swap at once and pages slide briskly.
 */
internal class FlowNavTransitions(
    private val searchIsTab: () -> Boolean,
    private val reducedMotion: () -> Boolean = { false },
) {
    private fun pageSlide() = if (reducedMotion()) NavigationMotion.PageSlideBrisk else NavigationMotion.PageSlide

    private var tabTapTargetId: String? = null

    /**
     * Called right after a tab tap navigates, with the entry it landed on. A tab can reopen on a
     * page deeper in its saved stack, and that switch still fades through like any other.
     */
    fun markTabTap(entryId: String?) {
        tabTapTargetId = entryId
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.kind(): NavTransitionKind {
        val tapTarget = tabTapTargetId
        if (tapTarget != targetState.id) tabTapTargetId = null
        val kind =
            navTransitionKind(
                fromRoute = initialState.destination.route,
                fromTab = initialState.flowTab(),
                toRoute = targetState.destination.route,
                toTab = targetState.flowTab(),
                searchIsTab = searchIsTab(),
            )
        val tabSwitch = kind == NavTransitionKind.TAB || (kind == NavTransitionKind.PAGE && tapTarget == targetState.id)
        return when {
            tabSwitch && reducedMotion() -> NavTransitionKind.NONE
            tabSwitch -> NavTransitionKind.TAB
            else -> kind
        }
    }

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> EnterTransition.None
            NavTransitionKind.TAB -> fadeIn(NavigationMotion.TabFadeIn)
            NavTransitionKind.PAGE -> slideIntoContainer(SlideDirection.Start, pageSlide())
            NavTransitionKind.MORPH ->
                scaleIn(
                    initialScale = 0.08f,
                    transformOrigin = morphOriginFor(initialState.destination.route, targetState.destination.route),
                    animationSpec = tween(MORPH_ENTER_MS, easing = MeeTubeMorphEnterEasing),
                ) + fadeIn(tween(240, easing = MeeTubeMorphEnterEasing))
        }
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> ExitTransition.None
            NavTransitionKind.TAB -> fadeOut(NavigationMotion.TabFadeOut)
            NavTransitionKind.PAGE -> slideOutOfContainer(SlideDirection.Start, pageSlide()) { it / UNDERNEATH_SHARE }
            NavTransitionKind.MORPH -> fadeOut(tween(220, easing = MeeTubeMorphExitEasing))
        }
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> EnterTransition.None
            NavTransitionKind.TAB -> fadeIn(NavigationMotion.TabFadeIn)
            NavTransitionKind.PAGE -> slideIntoContainer(SlideDirection.End, pageSlide()) { it / UNDERNEATH_SHARE }
            NavTransitionKind.MORPH -> fadeIn(tween(240, easing = MeeTubeMorphEnterEasing))
        }
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> ExitTransition.None
            NavTransitionKind.TAB -> fadeOut(NavigationMotion.TabFadeOut)
            NavTransitionKind.PAGE -> slideOutOfContainer(SlideDirection.End, pageSlide())
            NavTransitionKind.MORPH ->
                scaleOut(
                    targetScale = 0.08f,
                    transformOrigin = morphOriginFor(initialState.destination.route, targetState.destination.route),
                    animationSpec = tween(MORPH_EXIT_MS, easing = MeeTubeMorphExitEasing),
                ) + fadeOut(tween(180, delayMillis = 280, easing = MeeTubeMorphExitEasing))
        }
    }

    // A back gesture seeks these by its progress, so every part shares one linear duration and
    // follows the finger; a spring's open-ended duration let the fades finish a quarter of the way
    // in and left a cancelled gesture's state behind for the next one (#1069).
    val predictivePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> EnterTransition.None
            NavTransitionKind.TAB -> fadeIn(tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing))
            NavTransitionKind.PAGE -> slideIntoContainer(SlideDirection.End, predictiveBackSpec()) { it / UNDERNEATH_SHARE }
            NavTransitionKind.MORPH -> fadeIn(tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing))
        }
    }

    val predictivePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> ExitTransition.None
            NavTransitionKind.TAB -> fadeOut(tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing))
            NavTransitionKind.PAGE -> slideOutOfContainer(SlideDirection.End, predictiveBackSpec())
            NavTransitionKind.MORPH ->
                scaleOut(
                    targetScale = 0.08f,
                    transformOrigin = morphOriginFor(initialState.destination.route, targetState.destination.route),
                    animationSpec = tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing),
                ) + fadeOut(tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing))
        }
    }

    private fun <T> predictiveBackSpec() = tween<T>(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing)
}

private const val PREDICTIVE_BACK_DURATION_MS = 300
private const val UNDERNEATH_SHARE = 4
