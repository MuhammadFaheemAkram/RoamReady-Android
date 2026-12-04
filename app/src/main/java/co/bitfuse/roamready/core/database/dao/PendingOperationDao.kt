package co.bitfuse.roamready.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import co.bitfuse.roamready.core.database.entity.PendingOperationEntity
import kotlinx.coroutines.flow.Flow

/** The outbox (7A): read oldest first, deleted once the server answered. */
@Dao
interface PendingOperationDao {
    @Insert
    suspend fun insert(operation: PendingOperationEntity)

    /** The next batch to push, in the order the traveller did things. */
    @Query("SELECT * FROM pending_operations ORDER BY seq LIMIT :limit")
    suspend fun oldest(limit: Int): List<PendingOperationEntity>

    @Query("SELECT * FROM pending_operations ORDER BY seq")
    suspend fun getAll(): List<PendingOperationEntity>

    @Query("DELETE FROM pending_operations WHERE opId IN (:opIds)")
    suspend fun deleteByOpIds(opIds: List<String>)

    /** "Pending" in the Sync Center, and the sign-out warning. */
    @Query("SELECT COUNT(*) FROM pending_operations")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_operations")
    suspend fun count(): Int

    @Query("DELETE FROM pending_operations")
    suspend fun deleteAll()
}
