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
)
