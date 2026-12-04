package co.bitfuse.roamready.data.repository

import co.bitfuse.roamready.core.database.dao.ItineraryDao
import co.bitfuse.roamready.core.database.dao.SavedPlaceDao
import co.bitfuse.roamready.core.database.entity.ItineraryEntity
import co.bitfuse.roamready.core.sync.LocalWriter
import co.bitfuse.roamready.core.sync.Operations
import co.bitfuse.roamready.data.mapper.toDomain
import co.bitfuse.roamready.data.mapper.toStopEntity
import co.bitfuse.roamready.domain.model.Itinerary
import co.bitfuse.roamready.domain.order.FractionalIndex
import co.bitfuse.roamready.domain.repository.ItineraryRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Trips and stops (7A). Each change = the Room row(s) + ONE sync operation,
 * in one transaction (LocalWriter). The screens observe Room, so they update
 * at once, online or not; the sync sends the operations later.
 *
 *   create   CREATE_TRIP      (the id is a UUID made here: the server keeps it)
 *   rename   RENAME_TRIP
 *   delete   DELETE_TRIP      (the trip and its stops go here at once)
 *   add      ADD_STOP         (a new stop id, the key after the last stop)
 *   remove   REMOVE_STOP
 *   visited  SET_STOP_VISITED (with the time it was ticked)
 *   move     MOVE_STOP        (a key between the new neighbours: ONE row changes)
 */
class ItineraryRepositoryImpl @Inject constructor(
    private val itineraryDao: ItineraryDao,
    private val savedPlaceDao: SavedPlaceDao,
    private val localWriter: LocalWriter,
) : ItineraryRepository {
    override fun observeItineraries(): Flow<List<Itinerary>> = combine(
        itineraryDao.observeItineraries(),
        itineraryDao.observeAllStops(),
    ) { itineraries, stops ->
        itineraries.map { itinerary ->
            Itinerary(
                id = itinerary.id,
                title = itinerary.title,
                cityId = itinerary.cityId,
                places = stops.filter { it.itineraryId == itinerary.id }.map { it.toDomain() },
                role = itinerary.role,
            )
        }
    }

    override fun observeItinerary(itineraryId: String): Flow<Itinerary?> = combine(
        itineraryDao.observeItinerary(itineraryId),
        itineraryDao.observeStops(itineraryId),
    ) { itinerary, stops ->
        itinerary?.let {
            Itinerary(it.id, it.title, it.cityId, stops.map { stop -> stop.toDomain() }, it.role)
        }
    }

    override suspend fun createItinerary(id: String, title: String, cityId: String) = localWriter.write {
        val clean = Operations.cleanTitle(title)
        require(clean.isNotEmpty()) { "Trip title cannot be empty" }
        itineraryDao.upsertItinerary(ItineraryEntity(id, clean, cityId, now, ItineraryEntity.ROLE_OWNER))
        enqueue(Operations.createTrip(id, cityId, clean))
    }

    override suspend fun renameItinerary(itineraryId: String, title: String) = localWriter.write {
        val clean = Operations.cleanTitle(title)
        require(clean.isNotEmpty()) { "Trip title cannot be empty" }
        editableTrip(itineraryId)
        itineraryDao.rename(itineraryId, clean)
        enqueue(Operations.renameTrip(itineraryId, clean))
    }

    override suspend fun deleteItinerary(itineraryId: String) = localWriter.write {
        val trip = requireNotNull(itineraryDao.getItinerary(itineraryId)) { "That trip no longer exists." }
        require(trip.role == ItineraryEntity.ROLE_OWNER) { "Only the trip's owner can delete it." }
        itineraryDao.deleteStopsOf(itineraryId)
        itineraryDao.deleteItinerary(itineraryId)
        enqueue(Operations.deleteTrip(itineraryId))
    }

    override suspend fun addPlace(itineraryId: String, placeId: String) = localWriter.write {
        editableTrip(itineraryId)
        val savedPlace = requireNotNull(savedPlaceDao.getSavedPlace(placeId)) {
            "Only saved places can be added to an itinerary: $placeId"
        }
        val stops = itineraryDao.getStops(itineraryId)
        require(stops.none { it.placeId == placeId }) { "${savedPlace.name} is already in this trip." }
        val stopId = UUID.randomUUID().toString()
        val sortKey = FractionalIndex.keyBetween(stops.lastOrNull()?.sortKey, null) // at the end
        itineraryDao.upsertStop(savedPlace.toStopEntity(stopId, itineraryId, sortKey, now))
        enqueue(Operations.addStop(stopId, itineraryId, placeId, sortKey))
    }

    override suspend fun removeStop(stopId: String) = localWriter.write {
        val stop = itineraryDao.getStop(stopId) ?: return@write // already gone (a pull removed it)
        editableTrip(stop.itineraryId)
        itineraryDao.deleteStop(stopId)
        enqueue(Operations.removeStop(stopId))
    }

    override suspend fun markVisited(stopId: String, isVisited: Boolean) = localWriter.write {
        val stop = itineraryDao.getStop(stopId) ?: return@write
        editableTrip(stop.itineraryId)
        val visitedAt = if (isVisited) now else null
        itineraryDao.setVisited(stopId, isVisited, visitedAt)
        enqueue(Operations.setStopVisited(stopId, isVisited, visitedAt))
    }

    /**
     * Up or down by one. The new key goes BETWEEN the new neighbours:
     *
     *     V Belém   W Gulbenkian   X Time Out      move Time Out up:
     *     V Belém   WV Time Out    W Gulbenkian    (only Time Out changed)
     */
    override suspend fun moveStop(stopId: String, offset: Int) = localWriter.write {
        val stop = itineraryDao.getStop(stopId) ?: return@write
        editableTrip(stop.itineraryId)
        val stops = itineraryDao.getStops(stop.itineraryId)
        val from = stops.indexOfFirst { it.id == stopId }
        val to = from + offset
        if (from < 0 || to < 0 || to >= stops.size || offset == 0) return@write

        val others = stops.filterNot { it.id == stopId } // the list without the moved stop
        val before = others.getOrNull(to - 1)?.sortKey
        val after = others.getOrNull(to)?.sortKey
        // Two stops with the SAME key (two phones put stops in the same gap):
        // no key fits between them, so the moved one goes just after `before`.
        val sortKey = if (before != null && after != null && before >= after) {
            FractionalIndex.keyBetween(before, null)
        } else {
            FractionalIndex.keyBetween(before, after)
        }
        itineraryDao.setSortKey(stopId, sortKey)
        enqueue(Operations.moveStop(stopId, sortKey))
    }

    /** A trip I may change: it exists, and I'm its owner or an editor. */
    private suspend fun editableTrip(itineraryId: String): ItineraryEntity {
        val trip = requireNotNull(itineraryDao.getItinerary(itineraryId)) { "That trip no longer exists." }
        require(trip.role != ItineraryEntity.ROLE_VIEWER) { "You can view this trip, but not change it." }
        return trip
    }
}
