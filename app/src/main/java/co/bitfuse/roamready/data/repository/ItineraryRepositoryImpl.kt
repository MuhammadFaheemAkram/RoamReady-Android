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
import co.bitfuse.roamready.domain.planning.TripDays
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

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
                startDate = itinerary.startDate,
                endDate = itinerary.endDate,
            )
        }
    }

    override fun observeItinerary(itineraryId: String): Flow<Itinerary?> = combine(
        itineraryDao.observeItinerary(itineraryId),
        itineraryDao.observeStops(itineraryId),
    ) { itinerary, stops ->
        itinerary?.let {
            Itinerary(it.id, it.title, it.cityId, stops.map { stop -> stop.toDomain() }, it.role, it.startDate, it.endDate)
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

    // ------------------------------------------------------------------ 7B: dates, days, notes

    /**
     * Calendar dates in the trip's city, both or neither. Shortening the trip
     * un-schedules the stops on days that no longer exist (the server does
     * the same, so phone and server agree before the next pull).
     */
    override suspend fun setDates(itineraryId: String, startDate: String?, endDate: String?) = localWriter.write {
        require((startDate == null) == (endDate == null)) { "Choose both a first and a last day." }
        var days = 0
        if (startDate != null && endDate != null) {
            val start = LocalDate.parse(startDate)
            val end = LocalDate.parse(endDate)
            require(!end.isBefore(start)) { "The last day is before the first." }
            days = TripDays.dayCount(start, end)
            require(days <= TripDays.MAX_TRIP_DAYS) { "A trip can be up to ${TripDays.MAX_TRIP_DAYS} days long." }
        }
        editableTrip(itineraryId)
        itineraryDao.setDates(itineraryId, startDate, endDate)
        for (stop in itineraryDao.getStops(itineraryId)) {
            val day = stop.dayIndex ?: continue
            if (day > days) itineraryDao.setDay(stop.id, null)
        }
        enqueue(Operations.setTripDates(itineraryId, startDate, endDate))
    }

    override suspend fun setStopDay(stopId: String, dayIndex: Int?) = localWriter.write {
        val stop = itineraryDao.getStop(stopId) ?: return@write
        val trip = editableTrip(stop.itineraryId)
        if (dayIndex != null) {
            val start = requireNotNull(trip.startDate) { "Give the trip dates before planning its days." }
            val days = TripDays.dayCount(LocalDate.parse(start), LocalDate.parse(trip.endDate))
            require(dayIndex in 1..days) { "This trip has $days day(s)." }
        }
        itineraryDao.setDay(stopId, dayIndex)
        enqueue(Operations.setStopDay(stopId, dayIndex))
    }

    override suspend fun setStopNote(stopId: String, note: String?) = localWriter.write {
        val stop = itineraryDao.getStop(stopId) ?: return@write
        editableTrip(stop.itineraryId)
        val clean = note?.trim()?.take(Operations.MAX_NOTE_LENGTH)?.takeIf { it.isNotEmpty() }
        itineraryDao.setNote(stopId, clean)
        enqueue(Operations.setStopNote(stopId, clean))
    }

    /**
     * The server's proposals (Optimize route, Split into days), APPLIED like
     * the traveller's own edits: locally at once, and each pushed with a new
     * opId. All in one transaction: never half an optimization.
     */
    override suspend fun applyProposals(itineraryId: String, proposals: List<JsonObject>) = localWriter.write {
        editableTrip(itineraryId)
        for (proposal in proposals) {
            val operation = Operations.fromProposal(proposal)
            val stopId = operation.entityId
            when (operation.type) {
                Operations.MOVE_STOP -> itineraryDao.setSortKey(stopId, proposal.getValue("sortKey").jsonPrimitive.content)
                Operations.SET_STOP_DAY -> itineraryDao.setDay(stopId, proposal["dayIndex"]?.jsonPrimitive?.intOrNull)
                else -> continue // a proposal this version doesn't know: not applied, not sent
            }
            enqueue(operation)
        }
    }

    /** A trip I may change: it exists, and I'm its owner or an editor. */
    private suspend fun editableTrip(itineraryId: String): ItineraryEntity {
        val trip = requireNotNull(itineraryDao.getItinerary(itineraryId)) { "That trip no longer exists." }
        require(trip.role != ItineraryEntity.ROLE_VIEWER) { "You can view this trip, but not change it." }
        return trip
    }
}
