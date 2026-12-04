package co.bitfuse.roamready.domain.usecase.itinerary

import co.bitfuse.roamready.domain.repository.ItineraryRepository
import javax.inject.Inject

class MarkPlaceVisitedUseCase @Inject constructor(
    private val repository: ItineraryRepository,
) {
    /** 7A: names the STOP (its own id), as the server's SET_STOP_VISITED does. */
    suspend operator fun invoke(stopId: String, isVisited: Boolean) = repository.markVisited(stopId, isVisited)
}
