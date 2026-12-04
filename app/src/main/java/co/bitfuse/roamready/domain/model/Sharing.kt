package co.bitfuse.roamready.domain.model

/** 7B: what an invite link opens: "Sara invites you to Lisbon weekend, as an editor". */
data class InvitePreview(
    val token: String,
    val tripId: String,
    val title: String,
    val cityName: String,
    val role: String,
    val invitedBy: String?,
    val memberCount: Int,
    val alreadyMember: Boolean,
)

/** 7B: one line of a trip's activity, ready to show ("Ali visited Gulbenkian Museum"). */
data class ActivityItem(val id: Long, val text: String, val createdAt: Long)

/** 7B: a proposal from the server, and what applying it would save. */
data class OptimizeProposal(
    val beforeWalkingM: Int,
    val afterWalkingM: Int,
    val afterMinutes: Int,
    val savedM: Int,
    /** The stops' names in the proposed order. */
    val orderNames: List<String>,
    val operations: List<kotlinx.serialization.json.JsonObject>,
)

data class SplitDaysProposal(
    /** Day 1, 2, ...: the stops' names in walking order. */
    val days: List<List<String>>,
    val operations: List<kotlinx.serialization.json.JsonObject>,
)

/** 7B: a place near me, and how far. */
data class NearbyPlace(
    val placeId: String,
    val name: String,
    val cityName: String,
    val category: PlaceCategory,
    val distanceM: Int,
)

data class NearbyResult(
    val places: List<NearbyPlace>,
    /** true: computed on the phone from the downloaded cities (offline). */
    val fromDownloads: Boolean,
)

/** 7B: the account's settings that live on the server. */
data class AccountSettings(
    val distanceUnit: String = "KM",
    val collaboratorAlerts: Boolean = true,
    val tripReminders: Boolean = true,
)
