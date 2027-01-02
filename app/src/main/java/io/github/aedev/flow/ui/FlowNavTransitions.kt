package io.github.aedev.flow.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.navigation.NavBackStackEntry
import io.github.aedev.flow.ui.components.layout.navigation.FlowTab
import io.github.aedev.flow.ui.theme.NavigationMotion

/** How the screen changes between two back stack entries. */
internal enum class NavTransitionKind {
    /** A route that leaves on its first frame (or Shorts tab) is involved: nothing moves. */
    NONE,

    /** Between two tabs' first screens: a clean fade-through. */
    TAB,

    /** Into or out of a page/settings: AsarTube's crisp zoom-fade transition. */
    PAGE,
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

/** Search counts as a tab only when the bar has a Search tab; otherwise it is a page over the tab it was opened from. */
internal fun navTransitionKind(
    fromRoute: String?,
    fromTab: FlowTab?,
    toRoute: String?,
    toTab: FlowTab?,
    searchIsTab: Boolean,
): NavTransitionKind {
    if (fromRoute in INSTANT_ROUTES || toRoute in INSTANT_ROUTES) return NavTransitionKind.NONE
    val searchInvolved = fromTab == FlowTab.Search || toTab == FlowTab.Search
    val twoTabs = fromTab != null && toTab != null && fromTab != toTab
    return if (twoTabs && (!searchInvolved || searchIsTab)) NavTransitionKind.TAB else NavTransitionKind.PAGE
}

/**
 * The NavHost's transitions using AsarTube's exact settings/page click & back animations:
 * - enter (`settings_enter.xml`): alpha 0->1 (240ms), scale 0.95->1.0 (260ms), FastOutSlowIn
 * - exit (`settings_exit.xml`): alpha 1->0 (200ms), scale 1.0->0.97 (220ms), FastOutSlowIn
 * - popEnter (`settings_pop_enter.xml`): alpha 0->1 (220ms), scale 0.97->1.0 (240ms), FastOutSlowIn
 * - popExit (`settings_pop_exit.xml`): alpha 1->0 (220ms), scale 1.0->0.95 (240ms), FastOutSlowIn
 * Shorts switches instantaneously (`NONE`) to eliminate any pager/surface shake.
 */
internal class FlowNavTransitions(
    private val searchIsTab: () -> Boolean,
    private val reducedMotion: () -> Boolean = { false },
) {
    private var tabTapTargetId: String? = null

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
        val involvesShorts = initialState.flowTab() == FlowTab.Shorts || targetState.flowTab() == FlowTab.Shorts
        return when {
            tabSwitch && (reducedMotion() || involvesShorts) -> NavTransitionKind.NONE
            tabSwitch -> NavTransitionKind.TAB
            else -> kind
        }
    }

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> EnterTransition.None
            NavTransitionKind.TAB -> fadeIn(NavigationMotion.TabFadeIn)
            NavTransitionKind.PAGE ->
                fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.95f, animationSpec = tween(260, easing = FastOutSlowInEasing))
        }
    }

    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> ExitTransition.None
            NavTransitionKind.TAB -> fadeOut(NavigationMotion.TabFadeOut)
            NavTransitionKind.PAGE ->
                fadeOut(tween(200, easing = FastOutSlowInEasing)) +
                    scaleOut(targetScale = 0.97f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        }
    }

    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> EnterTransition.None
            NavTransitionKind.TAB -> fadeIn(NavigationMotion.TabFadeIn)
            NavTransitionKind.PAGE ->
                fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.97f, animationSpec = tween(240, easing = FastOutSlowInEasing))
        }
    }

    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> ExitTransition.None
            NavTransitionKind.TAB -> fadeOut(NavigationMotion.TabFadeOut)
            NavTransitionKind.PAGE ->
                fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                    scaleOut(targetScale = 0.95f, animationSpec = tween(240, easing = FastOutSlowInEasing))
        }
    }

    val predictivePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> EnterTransition.None
            NavTransitionKind.TAB -> fadeIn(tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing))
            NavTransitionKind.PAGE ->
                fadeIn(tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing)) +
                    scaleIn(initialScale = 0.97f, animationSpec = tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing))
        }
    }

    val predictivePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = {
        when (kind()) {
            NavTransitionKind.NONE -> ExitTransition.None
            NavTransitionKind.TAB -> fadeOut(tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing))
            NavTransitionKind.PAGE ->
                fadeOut(tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing)) +
                    scaleOut(targetScale = 0.95f, animationSpec = tween(PREDICTIVE_BACK_DURATION_MS, easing = LinearEasing))
        }
    }
}

private const val PREDICTIVE_BACK_DURATION_MS = 240
