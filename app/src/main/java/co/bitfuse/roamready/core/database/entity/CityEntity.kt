package co.bitfuse.roamready.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A city of the catalog, from its PACK (7A). v1's columns are unchanged; the
 * new ones come from the API. Their defaultValue is what MIGRATION_1_2 gives
 * the rows v1 left behind, until the first pack download replaces them.
 *
 * lastUpdated: when the server last CONFIRMED this city (a pack download,
 * or a manifest check that said "unchanged"). The cache-status chip
 * (FRESH / STALE / EXPIRED) is computed from it, as in v1.
 */
@Entity(tableName = "cities")
data class CityEntity(
    @PrimaryKey val id: String,
    val name: String,
    val country: String,
    val description: String,
    val imageUrl: String,
    val travelTips: List<String>,
    val lastUpdated: Long,
    @ColumnInfo(defaultValue = "0") val latitude: Double = 0.0,
    @ColumnInfo(defaultValue = "0") val longitude: Double = 0.0,
    @ColumnInfo(defaultValue = "UTC") val timeZone: String = "UTC",
    @ColumnInfo(defaultValue = "0") val placeCount: Int = 0,
    /** The server's content version of this city (the pack it came from). */
    @ColumnInfo(defaultValue = "0") val version: Int = 0,
)
