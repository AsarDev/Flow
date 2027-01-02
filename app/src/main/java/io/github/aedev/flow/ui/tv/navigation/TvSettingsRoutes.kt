package io.github.aedev.flow.ui.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.aedev.flow.ui.components.settings.SettingsDestination
import io.github.aedev.flow.ui.components.settings.SettingsTarget
import io.github.aedev.flow.ui.screens.settings.SettingsHost
import io.github.aedev.flow.ui.screens.settings.SettingsHostOptions
import io.github.aedev.flow.ui.screens.settings.about.DonationsScreen
import io.github.aedev.flow.ui.screens.sync.SyncScreen
import io.github.aedev.flow.ui.screens.update.UPDATE_ROUTE
import io.github.aedev.flow.ui.screens.update.UpdateScreen
import io.github.aedev.flow.ui.tv.components.TvScreenFrame
import io.github.aedev.flow.ui.tv.screens.TvRemoteGuideScreen

/** Settings, hosted from the phone with TV's own Sync and remote guide pages, and the screens it opens. */
internal fun NavGraphBuilder.tvSettingsRoutes(navController: NavHostController) {
    composable(TV_SETTINGS_ROUTE) { TvSettings(start = null, navController = navController) }
    composable(
        route = TvRoutes.SETTINGS_PAGE,
        arguments = listOf(navArgument(TvRoutes.SETTINGS_PAGE_ARG) { type = NavType.StringType }),
    ) { entry ->
        TvSettings(start = SettingsTarget.decode(entry.arguments?.getString(TvRoutes.SETTINGS_PAGE_ARG)), navController = navController)
    }
    composable(TvRoutes.DONATIONS) {
        TvScreenFrame { DonationsScreen(onNavigateBack = { navController.popBackStack() }) }
    }
    composable(UPDATE_ROUTE) {
        TvScreenFrame { UpdateScreen(onClose = { navController.popBackStack() }) }
    }
}

@Composable
private fun TvSettings(
    start: SettingsTarget?,
    navController: NavHostController,
) {
    val options =
        remember {
            SettingsHostOptions(
                pages =
                    mapOf(
                        SettingsDestination.SYNC to { onBack -> SyncScreen(onBack = onBack, hostOnly = true) },
                        SettingsDestination.REMOTE_GUIDE to { onBack -> TvRemoteGuideScreen(onBack = onBack) },
                    ),
            )
        }
    TvScreenFrame {
        SettingsHost(
            start = start,
            onExit = { navController.popBackStack() },
            onOpenDonations = { navController.navigate(TvRoutes.DONATIONS) },
            onOpenUpdate = { navController.navigate(UPDATE_ROUTE) },
            options = options,
        )
    }
}
