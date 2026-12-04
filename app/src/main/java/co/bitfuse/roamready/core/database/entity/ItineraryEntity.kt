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
 * created here is OWNER. Shared trips arrive with the pull.
 *
 * 7B: startDate / endDate are plain CALENDAR dates ("2027-05-12") in the
 * CITY's time zone, as the server keeps them: "12 to 13 May in Lisbon" is
 * the same two days for a traveller in Karachi. Both or neither.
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
    val startDate: String? = null,
    val endDate: String? = null,
) {
    companion object {
        const val ROLE_OWNER = "OWNER"
        const val ROLE_EDITOR = "EDITOR"
        const val ROLE_VIEWER = "VIEWER"
    }
}
