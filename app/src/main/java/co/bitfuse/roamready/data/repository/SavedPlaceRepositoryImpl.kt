package co.bitfuse.roamready.data.repository

import co.bitfuse.roamready.core.database.dao.PlaceDao
import co.bitfuse.roamready.core.database.dao.SavedPlaceDao
import co.bitfuse.roamready.core.sync.LocalWriter
import co.bitfuse.roamready.core.sync.Operations
import co.bitfuse.roamready.data.mapper.toDomain
import co.bitfuse.roamready.data.mapper.toSavedEntity
import co.bitfuse.roamready.domain.model.Place
import co.bitfuse.roamready.domain.repository.SavedPlaceRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Saved places (7A: synced). Saving = the snapshot row + SAVE_PLACE in one
 * transaction (LocalWriter); unsaving = delete + UNSAVE_PLACE. Both are
 * idempotent on the server ("save" twice is still one save).
 */
class SavedPlaceRepositoryImpl @Inject constructor(
    private val placeDao: PlaceDao,
    private val savedPlaceDao: SavedPlaceDao,
    private val localWriter: LocalWriter,
) : SavedPlaceRepository {
    override fun observeSavedPlaces(): Flow<List<Place>> =
        savedPlaceDao.observeSavedPlaces().map { places -> places.map { it.toDomain() } }

    override suspend fun savePlace(placeId: String) = localWriter.write {
        val place = requireNotNull(placeDao.getPlace(placeId)) {
            "Place must be cached before it can be saved: $placeId"
        }
        if (savedPlaceDao.getSavedPlace(placeId) != null) return@write // already saved
        savedPlaceDao.upsert(place.toSavedEntity(now))
        enqueue(Operations.savePlace(placeId))
    }

    override suspend fun unsavePlace(placeId: String) = localWriter.write {
        if (savedPlaceDao.getSavedPlace(placeId) == null) return@write
        savedPlaceDao.delete(placeId)
        enqueue(Operations.unsavePlace(placeId))
    }
}
