package co.bitfuse.roamready.core.sync

import androidx.room.withTransaction
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import co.bitfuse.roamready.core.database.entity.SyncStateEntity
import co.bitfuse.roamready.core.datastore.RoamReadyPreferencesDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sign-out (7A): forget everything that belongs to the ACCOUNT, keep what
 * belongs to everyone.
 *
 *   deleted  saved places, trips and stops, the outbox, the pull cursor,
 *            the sync log (it describes this account's changes)
 *   kept     the catalog and its packs: the next person to sign in on this
 *            phone doesn't download them again
 *
 * Unsent changes are lost: Settings warns before signing out.
 */
@Singleton
class LocalUserData @Inject constructor(
    private val database: RoamReadyDatabase,
    private val syncScheduler: SyncScheduler,
    private val preferences: RoamReadyPreferencesDataSource,
) {
    suspend fun clear() {
        syncScheduler.cancelAll()
        database.withTransaction {
            database.savedPlaceDao().deleteAll()
            database.itineraryDao().deleteAllStops()
            database.itineraryDao().deleteAllItineraries()
            database.pendingOperationDao().deleteAll()
            database.syncDao().deleteLogs()
            // The catalog's ETag stays (the packs stay); the cursor goes: the
            // next account's first pull starts from the beginning.
            val state = database.syncStateDao().get() ?: SyncStateEntity()
            database.syncStateDao().upsert(state.copy(pullCursor = null, lastSyncedAt = null, lastError = null))
        }
        preferences.clearSyncMetadata()
    }
}
