package co.bitfuse.roamready.domain.usecase.itinerary

import co.bitfuse.roamready.domain.repository.ItineraryRepository
import java.util.UUID
import javax.inject.Inject

class CreateItineraryUseCase @Inject constructor(
    private val repository: ItineraryRepository,
) {
    suspend operator fun invoke(title: String, cityId: String) {
        require(title.isNotBlank()) { "Trip title cannot be empty" }
        repository.createItinerary(
            id = UUID.randomUUID().toString(), // 7A: a plain UUID, the same id on the server
            title = title.trim(),
            cityId = cityId,
        )
    }
}
