package co.bitfuse.roamready.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import co.bitfuse.roamready.core.database.entity.TripMemberEntity
import kotlinx.coroutines.flow.Flow

/** Trip members (7B): the owner first, then by joining date (as the API lists them). */
@Dao
interface TripMemberDao {
    @Query(
        "SELECT * FROM trip_members WHERE tripId = :tripId " +
            "ORDER BY CASE role WHEN 'OWNER' THEN 0 ELSE 1 END, joinedAt",
    )
    fun observeMembers(tripId: String): Flow<List<TripMemberEntity>>

    @Upsert
    suspend fun upsert(member: TripMemberEntity)

    @Query("DELETE FROM trip_members WHERE tripId = :tripId AND userId = :userId")
    suspend fun delete(tripId: String, userId: String)

    @Query("DELETE FROM trip_members WHERE tripId = :tripId")
    suspend fun deleteForTrip(tripId: String)

    @Query("DELETE FROM trip_members")
    suspend fun deleteAll()
}
