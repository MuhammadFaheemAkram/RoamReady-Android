package co.bitfuse.roamready.domain.model

/**
 * A trip (7A: synced). [role] is MY role in it: OWNER, EDITOR or VIEWER.
 * A trip someone shared with me can arrive by the pull (inviting is 7B).
 */
data class Itinerary(
    val id: String,
    val title: String,
    val cityId: String,
    val places: List<ItineraryPlace>,
    val role: String = ROLE_OWNER,
    /** 7B: calendar dates in the city ("2027-05-12"), both or neither. */
    val startDate: String? = null,
    val endDate: String? = null,
) {
    /** Owners and editors change the trip; viewers only look. */
    val canEdit: Boolean get() = role != ROLE_VIEWER

    /** Only the owner deletes a trip (the server says so too). */
    val isOwner: Boolean get() = role == ROLE_OWNER

    companion object {
        const val ROLE_OWNER = "OWNER"
        const val ROLE_VIEWER = "VIEWER"
    }
}

/**
 * One stop, in the trip's order (7A: ordered by [sortKey], not by a position).
 * [stopId] names THIS stop: the same place can't be twice in a trip, but the
 * server's operations always name the stop.
 */
data class ItineraryPlace(
    val stopId: String,
    val place: Place,
    val sortKey: String,
    val isVisited: Boolean,
    /** 7B: which day (1 = the first), null = not scheduled. */
    val dayIndex: Int? = null,
    val note: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
)

/** 7B: someone in a trip. */
data class TripMember(
    val userId: String,
    val name: String,
    /** OWNER, EDITOR or VIEWER. */
    val role: String,
)
