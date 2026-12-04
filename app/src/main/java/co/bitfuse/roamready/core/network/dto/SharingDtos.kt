package co.bitfuse.roamready.core.network.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * Shared trips (7B): invites, members, activity. Phase 4 of the API.
 *
 *   owner:   POST /me/trips/{id}/invites  -> {token, url: "roamready://invite/<token>"}  (shown once)
 *   friend:  opens the link -> POST /invites/preview {token} -> "Sara invites you to Lisbon weekend"
 *            -> POST /invites/accept {token} -> a member; the next pull brings the trip
 */
@Serializable
data class InviteCreateDto(
    /** EDITOR or VIEWER: what people who join with this link can do. */
    val role: String,
    val maxUses: Int = 5,
    val expiresInDays: Int = 7,
)

@Serializable
data class InviteCreatedDto(
    val id: String,
    val tripId: String,
    val role: String,
    val maxUses: Int,
    val uses: Int,
    val expiresAt: String,
    /** The link to share. Only its hash is kept on the server: this is the only chance to see it. */
    val url: String,
)

@Serializable
data class InviteTokenDto(val token: String)

@Serializable
data class InvitePreviewDto(
    val tripId: String,
    val title: String,
    val cityId: String,
    val cityName: String,
    val role: String,
    /** The inviter's name; null if their account was deleted. */
    val invitedBy: String? = null,
    val memberCount: Int,
    val expiresAt: String,
    val alreadyMember: Boolean,
)

@Serializable
data class InviteAcceptedDto(
    val tripId: String,
    val role: String,
    val alreadyMember: Boolean,
)

@Serializable
data class MemberDto(
    val tripId: String,
    val userId: String,
    val name: String,
    val role: String,
    val joinedAt: String,
)

@Serializable
data class MemberRoleDto(val role: String)

@Serializable
data class ActivityActorDto(val userId: String, val name: String)

@Serializable
data class ActivityItemDto(
    val id: Long,
    val kind: String,
    /** null when the account was deleted. */
    val actor: ActivityActorDto? = null,
    /** Ready to show: "Ali visited Gulbenkian Museum". */
    val text: String,
    val createdAt: String,
)

@Serializable
data class ActivityPageDto(
    /** Newest first. */
    val items: List<ActivityItemDto>,
    /** ?before= for older items; null at the end. */
    val nextBefore: Long? = null,
)

// ---------------------------------------------------------------- planning (Phase 5 of the API)

@Serializable
data class RouteTotalsDto(
    val distanceM: Int,
    val walkingM: Int,
    val walkingMinutes: Int,
)

@Serializable
data class OptimizeRequestDto(
    /** One day (1 = the first), or null for the whole trip. */
    val dayIndex: Int? = null,
)

/**
 * /optimize: a shorter order, as ready-made MOVE_STOP operations (no opId:
 * the app adds one to each if the traveller applies them).
 */
@Serializable
data class OptimizeResponseDto(
    val tripId: String,
    val dayIndex: Int? = null,
    val order: List<String>,
    val before: RouteTotalsDto,
    val after: RouteTotalsDto,
    /** 0: the current order is already the best found. */
    val savedM: Int,
    val operations: List<JsonObject>,
)

@Serializable
data class ProposedDayDto(
    val dayIndex: Int,
    val stopIds: List<String>,
    val totals: RouteTotalsDto,
)

/** /split-days: nearby stops on the same day, as SET_STOP_DAY (+ MOVE_STOP) operations. */
@Serializable
data class SplitDaysResponseDto(
    val tripId: String,
    val dayCount: Int,
    val days: List<ProposedDayDto>,
    val operations: List<JsonObject>,
)
