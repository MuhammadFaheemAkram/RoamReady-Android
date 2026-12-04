package co.bitfuse.roamready.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A trip (7A: synced with the server's trips).
 *
 * id: a UUID made on the phone ("9b2e…"), the SAME id on the server, so a
 * trip created offline needs no "temporary id -> real id" step. (v1 used
 * "trip-<uuid>"; MIGRATION_1_2 drops the prefix, because the API wants a
 * plain UUID.)
 *
 * role: MY role in it, from the server: OWNER, EDITOR or VIEWER. A trip
 * created here is OWNER. Shared trips arrive with the pull (inviting is 7B).
 */
@Entity(
    tableName = "itineraries",
    indices = [Index("cityId")],
)
data class ItineraryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val cityId: String,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "OWNER") val role: String = ROLE_OWNER,
) {
    companion object {
        const val ROLE_OWNER = "OWNER"
        const val ROLE_EDITOR = "EDITOR"
        const val ROLE_VIEWER = "VIEWER"
    }
}
