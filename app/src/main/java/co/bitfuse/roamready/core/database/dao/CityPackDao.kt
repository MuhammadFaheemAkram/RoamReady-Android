package co.bitfuse.roamready.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import co.bitfuse.roamready.core.database.entity.CityPackEntity

/** Which pack of each city is installed (7A). */
@Dao
interface CityPackDao {
    @Query("SELECT * FROM city_packs")
    suspend fun getAll(): List<CityPackEntity>

    @Upsert
    suspend fun upsert(pack: CityPackEntity)

    @Query("DELETE FROM city_packs WHERE cityId = :cityId")
    suspend fun delete(cityId: String)

    @Query("DELETE FROM city_packs")
    suspend fun deleteAll()
}
