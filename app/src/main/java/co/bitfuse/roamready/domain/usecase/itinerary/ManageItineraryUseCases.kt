package co.bitfuse.roamready.domain.usecase.itinerary

import co.bitfuse.roamready.domain.repository.ItineraryRepository
import javax.inject.Inject

/** 7A: rename, delete and reorder (v1 couldn't). */
class RenameItineraryUseCase @Inject constructor(
    private val repository: ItineraryRepository,
) {
    suspend operator fun invoke(itineraryId: String, title: String) {
        require(title.isNotBlank()) { "Trip title cannot be empty" }
        repository.renameItinerary(itineraryId, title.trim())
    }
}

class DeleteItineraryUseCase @Inject constructor(
    private val repository: ItineraryRepository,
) {
    suspend operator fun invoke(itineraryId: String) = repository.deleteItinerary(itineraryId)
}

class MoveStopUseCase @Inject constructor(
    private val repository: ItineraryRepository,
) {
    suspend fun up(stopId: String) = repository.moveStop(stopId, offset = -1)

    suspend fun down(stopId: String) = repository.moveStop(stopId, offset = 1)
}
