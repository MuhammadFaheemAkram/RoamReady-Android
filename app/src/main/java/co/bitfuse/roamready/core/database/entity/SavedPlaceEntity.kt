package co.bitfuse.roamready.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A denormalized snapshot keeps user-saved content available after normal cache eviction.
 *
 * 7A: MY data, synced. A save or unsave here writes the row AND an outbox
 * operation (SAVE_PLACE / UNSAVE_PLACE) in one transaction (LocalWriter);
 * the pull brings the saves made on my other phones.
 */
@Entity(
    tableName = "saved_places",
    indices = [Index("cityId")],
)
data class SavedPlaceEntity(
    @PrimaryKey val placeId: String,
    val cityId: String,
    val name: String,
    val description: String,
    val category: String,
    val imageUrl: String,
    val rating: Double,
    val savedAt: Long,
    @ColumnInfo(defaultValue = "0") val latitude: Double = 0.0,
    @ColumnInfo(defaultValue = "0") val longitude: Double = 0.0,
)
