package co.bitfuse.roamready.feature.itinerary

import co.bitfuse.roamready.core.testing.FakeCityRepository
import co.bitfuse.roamready.core.testing.FakeItineraryRepository
import co.bitfuse.roamready.core.testing.FakeSavedPlaceRepository
import co.bitfuse.roamready.core.testing.FakeSyncRepository
import co.bitfuse.roamready.core.testing.MainDispatcherRule
import co.bitfuse.roamready.core.testing.cachedCity
import co.bitfuse.roamready.core.testing.cachedPlace
import co.bitfuse.roamready.domain.usecase.city.ObserveCitiesUseCase
import co.bitfuse.roamready.domain.usecase.itinerary.AddPlaceToItineraryUseCase
import co.bitfuse.roamready.domain.usecase.itinerary.CreateItineraryUseCase
import co.bitfuse.roamready.domain.usecase.itinerary.DeleteItineraryUseCase
import co.bitfuse.roamready.domain.usecase.itinerary.MarkPlaceVisitedUseCase
import co.bitfuse.roamready.domain.usecase.itinerary.MoveStopUseCase
import co.bitfuse.roamready.domain.usecase.itinerary.ObserveItineraryUseCase
import co.bitfuse.roamready.domain.usecase.itinerary.RemovePlaceFromItineraryUseCase
import co.bitfuse.roamready.domain.usecase.itinerary.RenameItineraryUseCase
import co.bitfuse.roamready.domain.usecase.saved.ObserveSavedPlacesUseCase
import co.bitfuse.roamready.domain.usecase.sync.ObserveSyncStateUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ItineraryViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `create add visit and remove flow through state`() = runTest {
        val itineraryRepository = FakeItineraryRepository()
        val place = cachedPlace(isSaved = true)
        itineraryRepository.placeCatalog[place.id] = place
        val savedRepository = FakeSavedPlaceRepository().apply { places.value = listOf(place) }
        val cityRepository = FakeCityRepository().apply { cities.value = listOf(cachedCity()) }
        val viewModel = ItineraryViewModel(
            observeItineraries = ObserveItineraryUseCase(itineraryRepository),
            observeSavedPlaces = ObserveSavedPlacesUseCase(savedRepository),
            observeCities = ObserveCitiesUseCase(cityRepository),
            observeSyncState = ObserveSyncStateUseCase(FakeSyncRepository()),
            createItinerary = CreateItineraryUseCase(itineraryRepository),
            addPlace = AddPlaceToItineraryUseCase(itineraryRepository),
            removePlace = RemovePlaceFromItineraryUseCase(itineraryRepository),
            markVisited = MarkPlaceVisitedUseCase(itineraryRepository),
            renameItinerary = RenameItineraryUseCase(itineraryRepository),
            deleteItinerary = DeleteItineraryUseCase(itineraryRepository),
            moveStop = MoveStopUseCase(itineraryRepository),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onTitleChanged("Lisbon weekend")
        viewModel.onCitySelected("lisbon")
        viewModel.create()
        advanceUntilIdle()
        val itineraryId = viewModel.uiState.value.itineraries.single().id
        assertEquals("Lisbon weekend", viewModel.uiState.value.itineraries.single().title)

        viewModel.addPlace(itineraryId, place.id)
        advanceUntilIdle()
        assertEquals("Belém Tower", viewModel.uiState.value.itineraries.single().places.single().name)

        val stopId = viewModel.uiState.value.itineraries.single().places.single().stopId
        viewModel.markVisited(stopId, true)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.itineraries.single().places.single().isVisited)

        viewModel.removeStop(stopId)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.itineraries.single().places.isEmpty())
    }
}
