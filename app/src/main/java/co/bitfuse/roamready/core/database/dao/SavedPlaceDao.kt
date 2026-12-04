package co.bitfuse.roamready.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import co.bitfuse.roamready.core.database.entity.SavedPlaceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY savedAt DESC")
    fun observeSavedPlaces(): Flow<List<SavedPlaceEntity>>

    @Query("SELECT placeId FROM saved_places")
    fun observeSavedPlaceIds(): Flow<List<String>>

    @Query("SELECT * FROM saved_places")
    suspend fun getAll(): List<SavedPlaceEntity>

    @Query("SELECT * FROM saved_places WHERE placeId = :placeId")
    suspend fun getSavedPlace(placeId: String): SavedPlaceEntity?

    @Query("SELECT COUNT(*) FROM saved_places")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(savedPlace: SavedPlaceEntity)

    @Query("DELETE FROM saved_places WHERE placeId = :placeId")
    suspend fun delete(placeId: String)

    @Query("DELETE FROM saved_places")
    suspend fun deleteAll()
}
