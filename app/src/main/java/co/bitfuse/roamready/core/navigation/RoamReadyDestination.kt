package co.bitfuse.roamready.core.navigation

sealed class RoamReadyDestination(
    val route: String,
    val title: String,
) {
    data object Explore : RoamReadyDestination("explore", "Explore")
    data object Saved : RoamReadyDestination("saved", "Saved")
    data object Itinerary : RoamReadyDestination("itinerary", "Itinerary")
    data object SyncCenter : RoamReadyDestination("sync_center", "Sync Center")
    data object Settings : RoamReadyDestination("settings", "Settings")
    data object CityDetail : RoamReadyDestination("city_detail/{cityId}", "City Details") {
        fun route(cityId: String) = "city_detail/$cityId"
    }
    data object Places : RoamReadyDestination("places/{cityId}", "Places") {
        fun route(cityId: String) = "places/$cityId"
    }
    // 7B
    data object TripDetail : RoamReadyDestination("trip/{tripId}", "Trip") {
        fun route(tripId: String) = "trip/$tripId"
    }
    data object NearMe : RoamReadyDestination("near_me", "Near me")
}

data class TopLevelDestination(
    val destination: RoamReadyDestination,
    val iconText: String,
)

val topLevelDestinations = listOf(
    TopLevelDestination(RoamReadyDestination.Explore, "⌂"),
    TopLevelDestination(RoamReadyDestination.Saved, "★"),
    TopLevelDestination(RoamReadyDestination.Itinerary, "▤"),
    TopLevelDestination(RoamReadyDestination.SyncCenter, "↻"),
    TopLevelDestination(RoamReadyDestination.Settings, "⚙"),
)
