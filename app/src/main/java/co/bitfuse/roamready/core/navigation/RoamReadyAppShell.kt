package co.bitfuse.roamready.core.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.bitfuse.roamready.core.push.NotificationPermissionRequest
import co.bitfuse.roamready.feature.invite.InviteDialog
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import co.bitfuse.roamready.core.designsystem.component.RoamReadyBottomBar
import co.bitfuse.roamready.core.designsystem.component.RoamReadyTopBar

@Composable
fun RoamReadyAppShell() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: RoamReadyDestination.Explore.route
    val currentTopLevel = topLevelDestinations
        .firstOrNull { it.destination.route == route }
        ?.destination
    val title = when (route) {
        RoamReadyDestination.CityDetail.route -> RoamReadyDestination.CityDetail.title
        RoamReadyDestination.Places.route -> RoamReadyDestination.Places.title
        RoamReadyDestination.TripDetail.route -> RoamReadyDestination.TripDetail.title
        RoamReadyDestination.NearMe.route -> RoamReadyDestination.NearMe.title
        else -> currentTopLevel?.title ?: RoamReadyDestination.Explore.title
    }

    // 7B: links that open the app somewhere (an invite, a notification tap).
    // Acted on here, inside the session gate: a link tapped while signed out waits for the sign-in.
    val inviteToken by DeepLinks.inviteToken.collectAsStateWithLifecycle()
    val tripToOpen by DeepLinks.tripId.collectAsStateWithLifecycle()
    LaunchedEffect(tripToOpen) {
        val tripId = tripToOpen ?: return@LaunchedEffect
        navController.navigate(RoamReadyDestination.TripDetail.route(tripId))
        DeepLinks.consumeTrip()
    }
    inviteToken?.let { token ->
        InviteDialog(
            token = token,
            onJoined = { tripId ->
                DeepLinks.consumeInvite()
                navController.navigate(RoamReadyDestination.TripDetail.route(tripId))
            },
            onDismiss = DeepLinks::consumeInvite,
        )
    }
    NotificationPermissionRequest()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            RoamReadyTopBar(
                title = title,
                canNavigateBack = currentTopLevel == null,
                onNavigateBack = navController::navigateUp,
            )
        },
        bottomBar = {
            if (currentTopLevel != null) {
                RoamReadyBottomBar(
                    destinations = topLevelDestinations,
                    currentDestination = currentTopLevel,
                    onDestinationSelected = { destination ->
                        navController.navigate(destination.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        RoamReadyNavHost(
            navController = navController,
            modifier = Modifier.padding(innerPadding),
        )
    }
}
