package co.bitfuse.roamready.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Which pack of each city this phone holds (7A). "Sync all" compares
 * sha256 with the manifest's: equal = nothing to download.
 */
@Entity(tableName = "city_packs")
data class CityPackEntity(
    @PrimaryKey val cityId: String,
    val sha256: String,
    val version: Int,
    val gzipBytes: Long,
    val installedAt: Long,
)
