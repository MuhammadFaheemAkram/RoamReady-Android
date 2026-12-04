package co.bitfuse.roamready.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One stop of a trip (7A), replacing v1's itinerary_places.
 *
 * WHAT CHANGED, AND WHY
 *   v1: key (itineraryId, placeId), order `position: Int`
 *   7A: its own id (a UUID, the same on the server) and a `sortKey`
 *
 *   - its own id: "tick THIS stop as visited" must name the stop, not the
 *     place: the server's operations are SET_STOP_VISITED {stopId}.
 *   - sortKey instead of position: moving a stop changes ONE row (a key
 *     between its new neighbours, domain/order/FractionalIndex.kt), so two
 *     people reordering offline never renumber each other's stops.
 *     Shown ORDER BY sortKey, id (byte order, the same as the server).
 *
 * The place's fields are a SNAPSHOT (as in v1): the trip stays readable
 * offline even if the place leaves the catalog.
 */
@Entity(
    tableName = "itinerary_stops",
    indices = [Index("itineraryId"), Index("placeId")],
)
data class ItineraryStopEntity(
    @PrimaryKey val id: String,
    val itineraryId: String,
    val placeId: String,
    val cityId: String,
    val name: String,
    val description: String,
    val category: String,
    val imageUrl: String,
    val rating: Double,
    val latitude: Double,
    val longitude: Double,
    val sortKey: String,
    val isVisited: Boolean,
    /** When it was ticked (epoch ms), null when not visited. */
    val visitedAt: Long?,
    val addedAt: Long,
    /** 7B: which day of the trip (1 = the first), null = not scheduled. */
    val dayIndex: Int? = null,
    /** 7B: the travellers' note ("Book tickets online"). */
    val note: String? = null,
)
