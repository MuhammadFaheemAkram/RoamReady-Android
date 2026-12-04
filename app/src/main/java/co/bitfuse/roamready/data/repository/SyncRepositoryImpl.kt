package co.bitfuse.roamready.data.repository

import androidx.room.withTransaction
import co.bitfuse.roamready.core.common.dispatcher.IoDispatcher
import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import co.bitfuse.roamready.core.database.dao.CityDao
import co.bitfuse.roamready.core.database.dao.PendingOperationDao
import co.bitfuse.roamready.core.database.dao.PlaceDao
import co.bitfuse.roamready.core.database.dao.SavedPlaceDao
import co.bitfuse.roamready.core.database.dao.SyncDao
import co.bitfuse.roamready.core.database.dao.SyncStateDao
import co.bitfuse.roamready.core.database.entity.SyncLogEntity
import co.bitfuse.roamready.core.database.entity.SyncStateEntity
import co.bitfuse.roamready.core.datastore.RoamReadyPreferencesDataSource
import co.bitfuse.roamready.core.datastore.SyncPreferences
import co.bitfuse.roamready.core.network.NetworkMonitor
import co.bitfuse.roamready.core.network.OfflineException
import co.bitfuse.roamready.core.sync.SyncEngine
import co.bitfuse.roamready.core.sync.SyncResult
import co.bitfuse.roamready.data.mapper.toDomain
import co.bitfuse.roamready.domain.model.CachePolicy
import co.bitfuse.roamready.domain.model.SyncLog
import co.bitfuse.roamready.domain.model.SyncState
import co.bitfuse.roamready.domain.repository.SyncRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The Sync Center's view of things (7A).
 *
 * "Sync all now" runs THE sync (SyncEngine: push my changes, pull everyone
 * else's, then the city packs) right away, so the screen can show the
 * result; WorkManager runs the same thing in the background.
 */
class SyncRepositoryImpl @Inject constructor(
    private val database: RoamReadyDatabase,
    private val cityDao: CityDao,
    private val placeDao: PlaceDao,
    private val savedPlaceDao: SavedPlaceDao,
    private val syncDao: SyncDao,
    private val syncStateDao: SyncStateDao,
    private val pendingOperationDao: PendingOperationDao,
    private val syncEngine: SyncEngine,
    private val networkMonitor: NetworkMonitor,
    private val preferences: RoamReadyPreferencesDataSource,
    private val clock: Clock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SyncRepository {

    override fun observeSyncState(): Flow<SyncState> {
        val connection = combine(
            networkMonitor.isOnline,
            syncEngine.isSyncing,
            preferences.syncPreferences,
            syncStateDao.observe(),
            pendingOperationDao.observeCount(),
        ) { isOnline, syncing, metadata, state, pending ->
            ConnectionState(isOnline, syncing, metadata, state?.lastError, pending)
        }

        val cache = combine(
            cityDao.observeCount(),
            placeDao.observeCount(),
            savedPlaceDao.observeCount(),
            cityDao.observeLatestUpdate(),
            placeDao.observeLatestUpdate(),
        ) { cityCount, placeCount, savedCount, cityUpdated, placeUpdated ->
            CacheMetrics(
                cityCount = cityCount,
                placeCount = placeCount,
                savedCount = savedCount,
                latestUpdate = listOfNotNull(cityUpdated, placeUpdated).maxOrNull(),
            )
        }

        return combine(connection, cache, preferences.settings) { state, metrics, settings ->
            val hasCache = metrics.cityCount + metrics.placeCount > 0
            SyncState(
                isOnline = state.isOnline,
                isSyncing = state.isSyncing,
                lastSuccessfulSync = state.metadata.lastSuccessfulSync,
                lastFailedSync = state.metadata.lastFailedSync,
                cacheStatus = CachePolicy(settings.cacheExpirationMillis).statusFor(
                    lastUpdated = metrics.latestUpdate,
                    now = clock.currentTimeMillis(),
                    hasData = hasCache,
                ),
                cachedCitiesCount = metrics.cityCount,
                cachedPlacesCount = metrics.placeCount,
                savedPlacesCount = metrics.savedCount,
                pendingLocalChangesCount = state.pending,
                lastError = state.lastError,
            )
        }
    }

    override fun observeSyncLogs(): Flow<List<SyncLog>> =
        syncDao.observeLogs().map { logs -> logs.map { it.toDomain() } }

    override suspend fun syncAll(): Result<Unit> = withContext(ioDispatcher) {
        if (!networkMonitor.isOnline.first()) return@withContext Result.failure(OfflineException())
        when (val result = syncEngine.sync()) {
            SyncResult.Success -> Result.success(Unit)
            is SyncResult.Retry -> Result.failure(IllegalStateException(result.message))
            SyncResult.NotLoggedIn -> Result.failure(IllegalStateException("Sign in to sync."))
        }
    }

    /**
     * Forget the downloaded catalog (cities, places, which packs we hold, the
     * manifest's ETag): the next sync downloads every pack again. Saved
     * places and trips are MY data and stay.
     */
    override suspend fun clearCache() = withContext(ioDispatcher) {
        database.withTransaction {
            placeDao.deleteAll()
            cityDao.deleteAll()
            database.cityPackDao().deleteAll()
            val state = syncStateDao.get() ?: SyncStateEntity()
            syncStateDao.upsert(state.copy(manifestEtag = null))
        }
        syncDao.insertLog(
            SyncLogEntity(
                timestamp = clock.currentTimeMillis(),
                operation = "CLEAR_CACHE",
                isSuccess = true,
                message = "Cleared the city packs; kept your saved places and trips",
            ),
        )
    }

    private data class ConnectionState(
        val isOnline: Boolean,
        val isSyncing: Boolean,
        val metadata: SyncPreferences,
        val lastError: String?,
        val pending: Int,
    )

    private data class CacheMetrics(
        val cityCount: Int,
        val placeCount: Int,
        val savedCount: Int,
        val latestUpdate: Long?,
    )
}
