package co.bitfuse.roamready.domain.usecase.itinerary

import app.cash.turbine.test
import co.bitfuse.roamready.core.testing.FakeItineraryRepository
import co.bitfuse.roamready.core.testing.cachedPlace
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItineraryUseCasesTest {
    @Test
    fun `create add visit and remove update offline repository`() = runTest {
        val repository = FakeItineraryRepository()
        repository.placeCatalog["belem-tower"] = cachedPlace(isSaved = true)
        CreateItineraryUseCase(repository)("Lisbon weekend", "lisbon")
        val itineraryId = repository.createdIds.single()

        AddPlaceToItineraryUseCase(repository)(itineraryId, "belem-tower")
        val stopId = repository.itineraries.value.single().places.single().stopId
        MarkPlaceVisitedUseCase(repository)(stopId, true)
        assertTrue(repository.itineraries.value.single().places.single().isVisited)

        RemovePlaceFromItineraryUseCase(repository)(stopId)
        assertTrue(repository.itineraries.value.single().places.isEmpty())
    }

    @Test
    fun `new trip ids are plain UUIDs, as the API wants`() = runTest {
        val repository = FakeItineraryRepository()
        CreateItineraryUseCase(repository)("Lisbon weekend", "lisbon")
        val id = repository.createdIds.single()
        assertEquals(id, java.util.UUID.fromString(id).toString()) // v1 used "trip-<uuid>"
    }

    @Test
    fun `rename refuses a blank title, delete and move delegate`() = runTest {
        val repository = FakeItineraryRepository()
        val rename = RenameItineraryUseCase(repository)
        val failure = runCatching { rename("trip-1", "   ") }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        rename("trip-1", "  Porto  ")
        assertEquals(listOf("trip-1" to "Porto"), repository.renames)

        MoveStopUseCase(repository).up("stop-a")
        MoveStopUseCase(repository).down("stop-b")
        assertEquals(listOf("stop-a" to -1, "stop-b" to 1), repository.moves)

        DeleteItineraryUseCase(repository)("trip-1")
        assertEquals(listOf("trip-1"), repository.deletedIds)
    }

    @Test
    fun `observe itinerary emits local mutations`() = runTest {
        val repository = FakeItineraryRepository()
        val observe = ObserveItineraryUseCase(repository)

        observe().test {
            assertTrue(awaitItem().isEmpty())
            CreateItineraryUseCase(repository)("Offline trip", "lisbon")
            assertEquals("Offline trip", awaitItem().single().title)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
