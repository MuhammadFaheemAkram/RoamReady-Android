package co.bitfuse.roamready.data.repository

import co.bitfuse.roamready.core.common.dispatcher.IoDispatcher
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import co.bitfuse.roamready.core.network.NetworkException
import co.bitfuse.roamready.core.network.NetworkMonitor
import co.bitfuse.roamready.core.network.RoamReadyApi
import co.bitfuse.roamready.core.network.apiCall
import co.bitfuse.roamready.domain.model.NearbyPlace
import co.bitfuse.roamready.domain.model.NearbyResult
import co.bitfuse.roamready.domain.model.PlaceCategory
import co.bitfuse.roamready.domain.planning.RoutePlanner
import co.bitfuse.roamready.domain.repository.NearbyRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * "Near me" (7B).
 *
 *   online   GET /places/nearby: PostGIS on the server, every place of the
 *            catalog (a GiST index: ~2 ms at a million places)
 *   offline  the same question asked of the DOWNLOADED cities, here: the
 *            haversine distance to each cached place. Fine for a few hundred
 *            places; the screen says the answer came from the downloads.
 */
class NearbyRepositoryImpl @Inject constructor(
    private val api: RoamReadyApi,
    private val json: Json,
    private val database: RoamReadyDatabase,
    private val networkMonitor: NetworkMonitor,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : NearbyRepository {

    override suspend fun nearby(latitude: Double, longitude: Double): NearbyResult = withContext(ioDispatcher) {
        if (networkMonitor.isOnline.first()) {
            try {
                val places = apiCall(json) { api.nearby(latitude, longitude, RADIUS_M, LIMIT) }
                return@withContext NearbyResult(
                    places = places.map {
                        NearbyPlace(it.id, it.name, it.cityName, it.category.toCategory(), it.distanceM)
                    },
                    fromDownloads = false,
                )
            } catch (offline: NetworkException) {
                // "Online" but the API can't be reached: the downloads still know the way.
            }
        }
        NearbyResult(places = fromDownloads(latitude, longitude), fromDownloads = true)
    }

    private suspend fun fromDownloads(latitude: Double, longitude: Double): List<NearbyPlace> {
        val cityNames = database.cityDao().observeCities().first().associate { it.id to it.name }
        val found = mutableListOf<NearbyPlace>()
        for (place in database.placeDao().observeAllPlaces().first()) {
            if (place.latitude == 0.0 && place.longitude == 0.0) continue // no position yet
            val metres = RoutePlanner.haversineM(latitude, longitude, place.latitude, place.longitude)
            if (metres <= RADIUS_M) {
                found += NearbyPlace(place.id, place.name, cityNames[place.cityId] ?: place.cityId, place.category.toCategory(), Math.rint(metres).toInt())
            }
        }
        return found.sortedBy { it.distanceM }.take(LIMIT)
    }

    private fun String.toCategory(): PlaceCategory =
        runCatching { PlaceCategory.valueOf(uppercase()) }.getOrDefault(PlaceCategory.CULTURE)

    private companion object {
        const val RADIUS_M = 5_000 // a walk
        const val LIMIT = 20
    }
}
