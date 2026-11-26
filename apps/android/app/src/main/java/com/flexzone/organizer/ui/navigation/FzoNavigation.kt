package com.flexzone.organizer.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import com.flexzone.organizer.ui.stops.RulesRoute
import com.flexzone.organizer.ui.stops.StopDetailRoute
import com.flexzone.organizer.ui.stops.StopsRoute
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.flexzone.organizer.R
import com.flexzone.organizer.ui.checklist.ChecklistRoute
import com.flexzone.organizer.ui.dashboard.DashboardRoute
import com.flexzone.organizer.ui.schedule.ScheduleEditRoute
import com.flexzone.organizer.ui.schedule.ScheduleEditViewModel
import com.flexzone.organizer.ui.schedule.ScheduleListRoute
import com.flexzone.organizer.ui.settings.SettingsRoute
import com.flexzone.organizer.ui.references.ReferencesRoute

/** Top-level destinations. New modules add an entry here and a composable() below. */
enum class TopLevelDestination(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Filled.Home),
    SCHEDULE("schedule", R.string.nav_schedule, Icons.Filled.DateRange),
    CHECKLIST("checklist", R.string.nav_checklist, Icons.Filled.CheckCircle),
    STOPS("stops", R.string.nav_stops, Icons.Filled.Place),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings),
}

private const val RULES_ROUTE = "rules"
private const val REFERENCES_ROUTE = "settings/references"
private const val EDIT_ROUTE = "schedule/edit?${ScheduleEditViewModel.ARG_ID}={id}&${ScheduleEditViewModel.ARG_IMAGE_ID}={imageId}"

fun scheduleEditRoute(id: String? = null, imageId: String? = null): String =
    "schedule/edit?${ScheduleEditViewModel.ARG_ID}=${id.orEmpty()}&${ScheduleEditViewModel.ARG_IMAGE_ID}=${imageId.orEmpty()}"

/** One-shot UI events coming from outside the nav graph (e.g. a shared image). */
sealed interface AppEvent {
    data class OpenScheduleForImage(val imageId: String) : AppEvent
    data class Message(@StringRes val text: Int) : AppEvent
}

@Composable
fun FzoApp(
    event: AppEvent? = null,
    onEventHandled: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(event) {
        when (event) {
            is AppEvent.OpenScheduleForImage -> {
                onEventHandled()
                navController.navigate(scheduleEditRoute(imageId = event.imageId)) { launchSingleTop = true }
            }
            is AppEvent.Message -> {
                // Clear the event only AFTER the snackbar: clearing first changes the
                // LaunchedEffect key, which cancels this coroutine and hides the message.
                snackbar.showSnackbar(context.getString(event.text))
                onEventHandled()
            }
            null -> Unit
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { dest ->
                    val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(dest.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(dest.icon, contentDescription = null) },
                        label = { Text(stringResource(dest.label)) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.DASHBOARD.route,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            composable(TopLevelDestination.DASHBOARD.route) { DashboardRoute() }
            composable(TopLevelDestination.SCHEDULE.route) {
                ScheduleListRoute(onOpen = { id -> navController.navigate(scheduleEditRoute(id = id)) })
            }
            composable(
                EDIT_ROUTE,
                arguments = listOf(
                    navArgument(ScheduleEditViewModel.ARG_ID) { type = NavType.StringType; defaultValue = "" },
                    navArgument(ScheduleEditViewModel.ARG_IMAGE_ID) { type = NavType.StringType; defaultValue = "" },
                ),
            ) {
                ScheduleEditRoute(onDone = {
                    if (!navController.popBackStack()) navController.navigate(TopLevelDestination.SCHEDULE.route)
                })
            }
            composable(TopLevelDestination.CHECKLIST.route) { ChecklistRoute() }
            composable(TopLevelDestination.STOPS.route) {
                StopsRoute(onOpen = { navController.navigate("stops/$it") }, onOpenRules = { navController.navigate(RULES_ROUTE) })
            }
            composable("stops/{id}") { StopDetailRoute(onDone = { navController.popBackStack() }) }
            composable(RULES_ROUTE) { RulesRoute() }
            composable(TopLevelDestination.SETTINGS.route) { SettingsRoute(onOpenReferences = { navController.navigate(REFERENCES_ROUTE) }, onOpenSecureNotes = { navController.navigate("settings/secure-notes") }) }
            composable("settings/secure-notes") { com.flexzone.organizer.ui.settings.SecureNotesRoute() }
            composable(REFERENCES_ROUTE) { ReferencesRoute() }
        }
    }
}
