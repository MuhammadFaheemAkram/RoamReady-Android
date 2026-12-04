package co.bitfuse.roamready.core.sync

import androidx.room.withTransaction
import co.bitfuse.roamready.core.common.dispatcher.IoDispatcher
import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import co.bitfuse.roamready.core.database.entity.PendingOperationEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * EVERY change to "my data" goes through here (7A):
 *
 *     localWriter.write {
 *         itineraryDao.rename(tripId, title)                // 1. the screen updates at once
 *         enqueue(Operations.renameTrip(tripId, title))     // 2. ...and the server will hear of it
 *     }
 *
 * Both in ONE Room transaction: there is never a change the outbox forgot,
 * or an operation for a change that didn't happen (an app killed in between).
 * Then a sync is requested (2 s later, and only when online: SyncScheduler).
 *
 * This is "optimistic UI": the traveller never waits for the network, and
 * the app works the same on a plane.
 */
@Singleton
class LocalWriter @Inject constructor(
    private val database: RoamReadyDatabase,
    private val syncScheduler: SyncScheduler,
    private val clock: Clock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    inner class Changes(val now: Long) {
        var queued = 0
            private set

        suspend fun enqueue(operation: Operations.Operation) {
            database.pendingOperationDao().insert(
                PendingOperationEntity(
                    opId = operation.opId,
                    type = operation.type,
                    entityId = operation.entityId,
                    payload = operation.json.toString(),
                    createdAt = now,
                ),
            )
            queued += 1
        }
    }

    suspend fun <T> write(block: suspend Changes.() -> T): T {
        val changes = Changes(now = clock.currentTimeMillis())
        val result = withContext(ioDispatcher) {
            database.withTransaction { changes.block() }
        }
        if (changes.queued > 0) syncScheduler.requestSync()
        return result
    }
}
