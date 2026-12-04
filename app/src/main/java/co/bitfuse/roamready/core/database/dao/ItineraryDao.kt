package co.bitfuse.roamready.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import co.bitfuse.roamready.core.database.entity.ItineraryEntity
import co.bitfuse.roamready.core.database.entity.ItineraryStopEntity
import kotlinx.coroutines.flow.Flow

/**
 * Trips and their stops (7A). Stops are always read ORDER BY sortKey, id:
 * the same order on every phone and on the server (SQLite's default BINARY
 * collation compares bytes, like the server's COLLATE "C").
 */
@Dao
interface ItineraryDao {
    @Query("SELECT * FROM itineraries ORDER BY createdAt DESC")
    fun observeItineraries(): Flow<List<ItineraryEntity>>

    @Query("SELECT * FROM itineraries WHERE id = :itineraryId")
    fun observeItinerary(itineraryId: String): Flow<ItineraryEntity?>

    @Query("SELECT * FROM itineraries WHERE id = :itineraryId")
    suspend fun getItinerary(itineraryId: String): ItineraryEntity?

    @Query("SELECT * FROM itineraries")
    suspend fun getAllItineraries(): List<ItineraryEntity>

    @Query("SELECT * FROM itinerary_stops")
    suspend fun getAllStops(): List<ItineraryStopEntity>

    @Query("SELECT * FROM itinerary_stops ORDER BY itineraryId, sortKey, id")
    fun observeAllStops(): Flow<List<ItineraryStopEntity>>

    @Query("SELECT * FROM itinerary_stops WHERE itineraryId = :itineraryId ORDER BY sortKey, id")
    fun observeStops(itineraryId: String): Flow<List<ItineraryStopEntity>>

    @Query("SELECT * FROM itinerary_stops WHERE itineraryId = :itineraryId ORDER BY sortKey, id")
    suspend fun getStops(itineraryId: String): List<ItineraryStopEntity>

    @Query("SELECT * FROM itinerary_stops WHERE id = :stopId")
    suspend fun getStop(stopId: String): ItineraryStopEntity?

    @Upsert
    suspend fun upsertItinerary(itinerary: ItineraryEntity)

    @Upsert
    suspend fun upsertStop(stop: ItineraryStopEntity)

    @Query("UPDATE itineraries SET title = :title WHERE id = :itineraryId")
    suspend fun rename(itineraryId: String, title: String)

    @Query("UPDATE itinerary_stops SET sortKey = :sortKey WHERE id = :stopId")
    suspend fun setSortKey(stopId: String, sortKey: String)

    @Query("UPDATE itinerary_stops SET isVisited = :isVisited, visitedAt = :visitedAt WHERE id = :stopId")
    suspend fun setVisited(stopId: String, isVisited: Boolean, visitedAt: Long?)

    /** 7B: both or neither (null + null = no dates). */
    @Query("UPDATE itineraries SET startDate = :startDate, endDate = :endDate WHERE id = :itineraryId")
    suspend fun setDates(itineraryId: String, startDate: String?, endDate: String?)

    @Query("UPDATE itinerary_stops SET dayIndex = :dayIndex WHERE id = :stopId")
    suspend fun setDay(stopId: String, dayIndex: Int?)

    @Query("UPDATE itinerary_stops SET note = :note WHERE id = :stopId")
    suspend fun setNote(stopId: String, note: String?)

    @Query("DELETE FROM itinerary_stops WHERE id = :stopId")
    suspend fun deleteStop(stopId: String)

    @Query("DELETE FROM itineraries WHERE id = :itineraryId")
    suspend fun deleteItinerary(itineraryId: String)

    @Query("DELETE FROM itinerary_stops WHERE itineraryId = :itineraryId")
    suspend fun deleteStopsOf(itineraryId: String)

    @Query("DELETE FROM itinerary_stops")
    suspend fun deleteAllStops()

    @Query("DELETE FROM itineraries")
    suspend fun deleteAllItineraries()
}
