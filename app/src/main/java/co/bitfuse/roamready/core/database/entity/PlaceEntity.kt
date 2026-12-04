package co.bitfuse.roamready.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A place of the catalog, from its city's PACK (7A adds coordinates and attribution). */
@Entity(
    tableName = "places",
    indices = [Index("cityId"), Index("category")],
)
data class PlaceEntity(
    @PrimaryKey val id: String,
    val cityId: String,
    val name: String,
    val description: String,
    val category: String,
    val imageUrl: String,
    val rating: Double,
    val lastUpdated: Long,
    @ColumnInfo(defaultValue = "0") val latitude: Double = 0.0,
    @ColumnInfo(defaultValue = "0") val longitude: Double = 0.0,
    /** "© OpenStreetMap contributors" for imported places: shown with the place. */
    val attribution: String? = null,
)
