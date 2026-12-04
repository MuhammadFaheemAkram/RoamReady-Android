package co.bitfuse.roamready.core.network.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * The sync API (7A): the phone PUSHES operations, then PULLS changes.
 *
 * PUSH  POST /me/sync/push
 *       {"operations": [{"opId": "6f1c…", "type": "CREATE_TRIP", "tripId": "9b2e…", ...}, ...]}
 *    -> {"results": [{"opId": "6f1c…", "status": "APPLIED"}, {"opId": …, "status": "REJECTED",
 *                     "reason": "DUPLICATE_PLACE", "message": "Belém Tower is already in this trip."}]}
 *
 *    Each operation is built ONCE, when the traveller acts (core/sync/Operations.kt),
 *    and stored in the outbox as its JSON text; here it's just a JsonObject.
 *
 * PULL  GET /me/sync/pull?cursor=…
 *    -> {"changes": [{"entity": "TRIP", "id": "9b2e…", "deleted": false, "record": {...}}],
 *        "cursor": "8812.40", "hasMore": false}
 */
@Serializable
data class PushRequestDto(
    val operations: List<JsonObject>,
)

@Serializable
data class PushResponseDto(
    val results: List<PushResultDto>,
)

@Serializable
data class PushResultDto(
    val opId: String,
    /** APPLIED or REJECTED. */
    val status: String,
    /** Why it was rejected: a code to switch on (TRIP_NOT_FOUND, DUPLICATE_PLACE, ...). */
    val reason: String? = null,
    /** The same, for a person (shown in the Sync Center). */
    val message: String? = null,
)

@Serializable
data class PullResponseDto(
    val changes: List<ChangeDto>,
    /** Opaque: sent back as ?cursor= next time. Never parsed. */
    val cursor: String,
    val hasMore: Boolean,
)

/**
 * "This row is now like this" (or "this row is gone"). The record's shape
 * depends on `entity`, so it's read as a JsonObject first and decoded by
 * the sync engine (SAVED_PLACE, TRIP, STOP; MEMBER is stored from 7B).
 */
@Serializable
data class ChangeDto(
    /** SAVED_PLACE, TRIP, STOP or MEMBER. */
    val entity: String,
    /** placeId for SAVED_PLACE, a UUID for TRIP and STOP, "<tripId>:<userId>" for MEMBER. */
    val id: String,
    /** Delete the row here. A deleted TRIP takes its stops with it. */
    val deleted: Boolean,
    val record: JsonObject? = null,
)

/** A saved place: a SNAPSHOT of the place, so it stays readable if the catalog drops it. */
@Serializable
data class SavedPlaceRecordDto(
    val placeId: String,
    val cityId: String,
    val name: String,
    val description: String,
    val category: String,
    val imageUrl: String,
    val rating: Double,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val savedAt: String,
)

@Serializable
data class TripRecordDto(
    val id: String,
    val cityId: String,
    val title: String,
    val ownerId: String,
    /** MY role in this trip: OWNER, EDITOR or VIEWER. */
    val role: String,
    /** 7B: plain dates in the city ("2027-05-12"), or null. */
    val startDate: String? = null,
    val endDate: String? = null,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class StopRecordDto(
    val id: String,
    val tripId: String,
    val placeId: String,
    val cityId: String,
    val name: String,
    val description: String,
    val category: String,
    val imageUrl: String,
    val rating: Double,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    /** Order the stops by sortKey, then id, in byte order. */
    val sortKey: String,
    val visited: Boolean,
    val visitedAt: String? = null,
    /** 7B: the day of the trip (1 = the first), and a note. */
    val dayIndex: Int? = null,
    val note: String? = null,
    val addedAt: String,
    val updatedAt: String,
)

/** 7B: one person in a trip. The change's id is "<tripId>:<userId>". */
@Serializable
data class MemberRecordDto(
    val tripId: String,
    val userId: String,
    val name: String,
    val role: String,
    val joinedAt: String,
)
