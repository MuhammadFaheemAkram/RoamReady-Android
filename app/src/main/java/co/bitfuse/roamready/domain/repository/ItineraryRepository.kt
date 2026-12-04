package co.bitfuse.roamready.domain.repository

import co.bitfuse.roamready.domain.model.Itinerary
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/**
 * Trips (7A: synced). Every change is saved on the phone at once and sent to
 * the server by the sync (it works the same offline).
 */
interface ItineraryRepository {
    fun observeItineraries(): Flow<List<Itinerary>>
    fun observeItinerary(itineraryId: String): Flow<Itinerary?>
    suspend fun createItinerary(id: String, title: String, cityId: String)
    suspend fun renameItinerary(itineraryId: String, title: String)
    suspend fun deleteItinerary(itineraryId: String)
    suspend fun addPlace(itineraryId: String, placeId: String)
    suspend fun removeStop(stopId: String)
    suspend fun markVisited(stopId: String, isVisited: Boolean)

    /** Move a stop one place up ([offset] -1) or down (+1) in its trip. */
    suspend fun moveStop(stopId: String, offset: Int)

    // 7B
    suspend fun setDates(itineraryId: String, startDate: String?, endDate: String?)
    suspend fun setStopDay(stopId: String, dayIndex: Int?)
    suspend fun setStopNote(stopId: String, note: String?)

    /** Apply the server's proposed operations (optimize / split into days). */
    suspend fun applyProposals(itineraryId: String, proposals: List<JsonObject>)
}
