package co.bitfuse.roamready.core.sync

import co.bitfuse.roamready.core.network.IsoTime
import java.util.UUID
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * The sync operations the API understands (7A), built as JSON in ONE place.
 * Field names are the API's (app/schemas/sync.py on the server):
 *
 *   SAVE_PLACE        {placeId}
 *   UNSAVE_PLACE      {placeId}
 *   CREATE_TRIP       {tripId, cityId, title}
 *   RENAME_TRIP       {tripId, title}
 *   DELETE_TRIP       {tripId}                        (owner only)
 *   ADD_STOP          {stopId, tripId, placeId, sortKey}
 *   MOVE_STOP         {stopId, sortKey}
 *   SET_STOP_VISITED  {stopId, visited, visitedAt?}
 *   REMOVE_STOP       {stopId}
 *   SET_TRIP_DATES    {tripId, startDate, endDate}     (7B; both null = no dates)
 *   SET_STOP_DAY      {stopId, dayIndex}               (7B; null = not scheduled)
 *   SET_STOP_NOTE     {stopId, note}                   (7B; null = no note)
 *
 * Each gets a NEW opId (a UUID) here, once. A push retried after a timeout
 * sends the same opId, and the server answers "already done" instead of
 * doing it twice: that's what makes retries safe.
 *
 * Pure functions (no Android, no database): unit-tested, and also used by
 * MIGRATION_1_2 to queue v1's trips and saved places.
 */
object Operations {
    const val SAVE_PLACE = "SAVE_PLACE"
    const val UNSAVE_PLACE = "UNSAVE_PLACE"
    const val CREATE_TRIP = "CREATE_TRIP"
    const val RENAME_TRIP = "RENAME_TRIP"
    const val DELETE_TRIP = "DELETE_TRIP"
    const val ADD_STOP = "ADD_STOP"
    const val MOVE_STOP = "MOVE_STOP"
    const val SET_STOP_VISITED = "SET_STOP_VISITED"
    const val REMOVE_STOP = "REMOVE_STOP"
    const val SET_TRIP_DATES = "SET_TRIP_DATES"
    const val SET_STOP_DAY = "SET_STOP_DAY"
    const val SET_STOP_NOTE = "SET_STOP_NOTE"

    /** The API's limit for a stop note. */
    const val MAX_NOTE_LENGTH = 500

    /** The API's limit for a trip title (1..80 after trimming). */
    const val MAX_TITLE_LENGTH = 80

    /** One operation: its type, the row it's about, and the JSON to push. */
    data class Operation(
        val opId: String,
        val type: String,
        val entityId: String,
        val json: JsonObject,
    )

    fun savePlace(placeId: String) = build(SAVE_PLACE, placeId) { put("placeId", placeId) }

    fun unsavePlace(placeId: String) = build(UNSAVE_PLACE, placeId) { put("placeId", placeId) }

    fun createTrip(tripId: String, cityId: String, title: String) = build(CREATE_TRIP, tripId) {
        put("tripId", tripId)
        put("cityId", cityId)
        put("title", title)
    }

    fun renameTrip(tripId: String, title: String) = build(RENAME_TRIP, tripId) {
        put("tripId", tripId)
        put("title", title)
    }

    fun deleteTrip(tripId: String) = build(DELETE_TRIP, tripId) { put("tripId", tripId) }

    fun addStop(stopId: String, tripId: String, placeId: String, sortKey: String) = build(ADD_STOP, stopId) {
        put("stopId", stopId)
        put("tripId", tripId)
        put("placeId", placeId)
        put("sortKey", sortKey)
    }

    fun moveStop(stopId: String, sortKey: String) = build(MOVE_STOP, stopId) {
        put("stopId", stopId)
        put("sortKey", sortKey)
    }

    /**
     * [visitedAt]: when the traveller ticked it (epoch ms). Ticked offline at
     * 10:00 and pushed at 20:00 is still "visited at 10:00" on the server.
     */
    fun setStopVisited(stopId: String, visited: Boolean, visitedAt: Long?) = build(SET_STOP_VISITED, stopId) {
        put("stopId", stopId)
        put("visited", visited)
        if (visited && visitedAt != null) put("visitedAt", IsoTime.fromEpochMillis(visitedAt))
    }

    fun removeStop(stopId: String) = build(REMOVE_STOP, stopId) { put("stopId", stopId) }

    /**
     * 7B. Plain dates ("2027-05-12"), in the trip's CITY. The server wants
     * both or neither, so null is SENT as null (not left out).
     */
    fun setTripDates(tripId: String, startDate: String?, endDate: String?) = build(SET_TRIP_DATES, tripId) {
        put("tripId", tripId)
        put("startDate", startDate?.let { JsonPrimitive(it) } ?: JsonNull)
        put("endDate", endDate?.let { JsonPrimitive(it) } ?: JsonNull)
    }

    fun setStopDay(stopId: String, dayIndex: Int?) = build(SET_STOP_DAY, stopId) {
        put("stopId", stopId)
        put("dayIndex", dayIndex?.let { JsonPrimitive(it) } ?: JsonNull)
    }

    fun setStopNote(stopId: String, note: String?) = build(SET_STOP_NOTE, stopId) {
        put("stopId", stopId)
        put("note", note?.let { JsonPrimitive(it) } ?: JsonNull)
    }

    /**
     * 7B: an operation the SERVER proposed (/optimize, /split-days answer
     * MOVE_STOP / SET_STOP_DAY without an opId). We give it a fresh opId and
     * push it like our own: the server only suggests, the traveller decides.
     */
    fun fromProposal(proposal: JsonObject): Operation {
        val opId = UUID.randomUUID().toString()
        val type = proposal.getValue("type").jsonPrimitive.content
        val entityId = proposal.getValue("stopId").jsonPrimitive.content
        val json = JsonObject(mapOf("opId" to JsonPrimitive(opId)) + proposal)
        return Operation(opId = opId, type = type, entityId = entityId, json = json)
    }

    /** A trip title as the API accepts it: trimmed, at most 80 characters. */
    fun cleanTitle(title: String): String = title.trim().take(MAX_TITLE_LENGTH).trim()

    private inline fun build(
        type: String,
        entityId: String,
        fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): Operation {
        val opId = UUID.randomUUID().toString()
        val json = buildJsonObject {
            put("opId", opId)
            put("type", type)
            fields()
        }
        return Operation(opId = opId, type = type, entityId = entityId, json = json)
    }
}
