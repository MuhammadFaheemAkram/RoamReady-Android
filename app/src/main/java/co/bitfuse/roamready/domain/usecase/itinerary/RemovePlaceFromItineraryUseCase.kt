package co.bitfuse.roamready.domain.usecase.itinerary

import co.bitfuse.roamready.domain.repository.ItineraryRepository
import javax.inject.Inject

class RemovePlaceFromItineraryUseCase @Inject constructor(
    private val repository: ItineraryRepository,
) {
    /** 7A: names the STOP (its own id), as the server's REMOVE_STOP does. */
    suspend operator fun invoke(stopId: String) = repository.removeStop(stopId)
}
