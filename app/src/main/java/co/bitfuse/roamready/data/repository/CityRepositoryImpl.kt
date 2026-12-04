package co.bitfuse.roamready.data.repository

import co.bitfuse.roamready.core.common.dispatcher.IoDispatcher
import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.core.database.dao.CityDao
import co.bitfuse.roamready.core.datastore.RoamReadyPreferencesDataSource
import co.bitfuse.roamready.core.network.NetworkMonitor
import co.bitfuse.roamready.core.network.OfflineException
import co.bitfuse.roamready.core.sync.PackSync
import co.bitfuse.roamready.data.mapper.toDomain
import co.bitfuse.roamready.domain.model.CachePolicy
import co.bitfuse.roamready.domain.model.City
import co.bitfuse.roamready.domain.repository.CityRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The cities (7A). Reads come from Room, as in v1. A refresh no longer asks
 * a fake service: it checks the pack manifest and downloads only the packs
 * that changed (PackSync), the same path as "Sync all".
 */
class CityRepositoryImpl @Inject constructor(
    private val cityDao: CityDao,
    private val packSync: PackSync,
    private val networkMonitor: NetworkMonitor,
    private val preferences: RoamReadyPreferencesDataSource,
    private val clock: Clock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CityRepository {
    override fun observeCities(): Flow<List<City>> = combine(
        cityDao.observeCities(),
        preferences.settings,
    ) { entities, settings ->
        val now = clock.currentTimeMillis()
        val policy = CachePolicy(settings.cacheExpirationMillis)
        entities.map { it.toDomain(policy, now) }
    }

    override fun observeCity(cityId: String): Flow<City?> = combine(
        cityDao.observeCity(cityId),
        preferences.settings,
    ) { entity, settings ->
        entity?.toDomain(
            cachePolicy = CachePolicy(settings.cacheExpirationMillis),
            now = clock.currentTimeMillis(),
        )
    }

    override suspend fun refreshCities(): Result<Unit> = refresh { packSync.sync() }

    override suspend fun refreshCity(cityId: String): Result<Unit> = refresh { packSync.sync(onlyCityId = cityId) }

    private suspend fun refresh(block: suspend () -> Unit): Result<Unit> = withContext(ioDispatcher) {
        try {
            if (!networkMonitor.isOnline.first()) throw OfflineException()
            block()
            preferences.recordSuccessfulSync(clock.currentTimeMillis())
            Result.success(Unit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            preferences.recordFailedSync(clock.currentTimeMillis())
            Result.failure(throwable)
        }
    }
}
