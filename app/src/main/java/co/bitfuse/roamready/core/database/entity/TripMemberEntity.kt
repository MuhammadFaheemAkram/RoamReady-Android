package co.bitfuse.roamready.core.database.entity

import androidx.room.Entity
import androidx.room.Index

/**
 * Who is in a trip (7B), from the pull's MEMBER changes (key "<tripId>:<userId>").
 * Names only: members never see each other's email.
 *
 * Read-only here: roles change through the API (owner only), and the next
 * pull brings the result. That's why members never have outbox operations.
 */
@Entity(
    tableName = "trip_members",
    primaryKeys = ["tripId", "userId"],
    indices = [Index("tripId")],
)
data class TripMemberEntity(
    val tripId: String,
    val userId: String,
    val name: String,
    /** OWNER, EDITOR or VIEWER. */
    val role: String,
    val joinedAt: Long,
)
