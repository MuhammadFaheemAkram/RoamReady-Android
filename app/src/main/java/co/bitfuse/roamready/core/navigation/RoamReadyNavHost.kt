package co.bitfuse.roamready.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import co.bitfuse.roamready.feature.citydetail.CityDetailRoute
import co.bitfuse.roamready.feature.explore.ExploreRoute
import co.bitfuse.roamready.feature.itinerary.ItineraryRoute
import co.bitfuse.roamready.feature.nearme.NearMeRoute
import co.bitfuse.roamready.feature.places.PlacesRoute
import co.bitfuse.roamready.feature.saved.SavedRoute
import co.bitfuse.roamready.feature.settings.SettingsRoute
import co.bitfuse.roamready.feature.synccenter.SyncCenterRoute
import co.bitfuse.roamready.feature.tripdetail.TripDetailRoute

@Composable
fun RoamReadyNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = RoamReadyDestination.Explore.route,
        modifier = modifier,
    ) {
        composable(RoamReadyDestination.Explore.route) {
            ExploreRoute(
                onOpenCity = { cityId ->
                    navController.navigate(RoamReadyDestination.CityDetail.route(cityId))
                },
                onNearMe = { navController.navigate(RoamReadyDestination.NearMe.route) },
            )
        }
        composable(RoamReadyDestination.NearMe.route) { NearMeRoute() }
        composable(RoamReadyDestination.TripDetail.route) {
            TripDetailRoute(onClosed = { navController.popBackStack() })
        }
        composable(RoamReadyDestination.CityDetail.route) { backStackEntry ->
            val cityId = backStackEntry.arguments?.getString("cityId").orEmpty()
            CityDetailRoute(
                onOpenPlaces = {
                    navController.navigate(RoamReadyDestination.Places.route(cityId))
                },
            )
        }
        composable(RoamReadyDestination.Places.route) {
            PlacesRoute()
        }
        composable(RoamReadyDestination.Saved.route) {
            SavedRoute(
                onOpenCity = { cityId ->
                    navController.navigate(RoamReadyDestination.CityDetail.route(cityId))
                },
            )
        }
        composable(RoamReadyDestination.Itinerary.route) {
            ItineraryRoute(onOpenTrip = { tripId -> navController.navigate(RoamReadyDestination.TripDetail.route(tripId)) })
        }
        composable(RoamReadyDestination.SyncCenter.route) { SyncCenterRoute() }
        composable(RoamReadyDestination.Settings.route) { SettingsRoute() }
    }
}
