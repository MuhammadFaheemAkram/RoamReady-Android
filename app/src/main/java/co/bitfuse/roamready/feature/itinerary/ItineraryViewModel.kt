package co.bitfuse.roamready.feature.itinerary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.bitfuse.roamready.domain.model.City
import co.bitfuse.roamready.domain.model.Itinerary
import co.bitfuse.roamready.domain.model.Place
import co.bitfuse.roamready.domain.model.SyncState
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
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ItineraryViewModel @Inject constructor(
    observeItineraries: ObserveItineraryUseCase,
    observeSavedPlaces: ObserveSavedPlacesUseCase,
    observeCities: ObserveCitiesUseCase,
    observeSyncState: ObserveSyncStateUseCase,
    private val createItinerary: CreateItineraryUseCase,
    private val addPlace: AddPlaceToItineraryUseCase,
    private val removePlace: RemovePlaceFromItineraryUseCase,
    private val markVisited: MarkPlaceVisitedUseCase,
    private val renameItinerary: RenameItineraryUseCase,
    private val deleteItinerary: DeleteItineraryUseCase,
    private val moveStop: MoveStopUseCase,
) : ViewModel() {
    private val tripTitle = MutableStateFlow("")
    private val selectedCityId = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val renaming = MutableStateFlow<RenameUiModel?>(null)
    private val deletingId = MutableStateFlow<String?>(null)

    private val content = combine(
        observeItineraries(),
        observeSavedPlaces(),
        observeCities(),
        observeSyncState(),
    ) { itineraries, saved, cities, sync -> Content(itineraries, saved, cities, sync) }

    private val controls = combine(
        tripTitle,
        selectedCityId,
        errorMessage,
        renaming,
        deletingId,
    ) { title, cityId, error, rename, deleting -> Controls(title, cityId, error, rename, deleting) }

    val uiState: StateFlow<ItineraryUiState> = combine(content, controls) { data, control ->
        val cityNames = data.cities.associate { it.id to it.name }
        val cityOptions = data.savedPlaces
            .map(Place::cityId)
            .distinct()
            .map { cityId -> ItineraryCityOptionUiModel(cityId, cityNames[cityId] ?: cityId.toDisplayName()) }
            .sortedBy(ItineraryCityOptionUiModel::cityName)
        val itineraries = data.itineraries.map { itinerary ->
            val itineraryPlaceIds = itinerary.places.map { it.place.id }.toSet()
            val lastIndex = itinerary.places.lastIndex
            ItineraryUiModel(
                id = itinerary.id,
                title = itinerary.title,
                cityName = cityNames[itinerary.cityId] ?: itinerary.cityId.toDisplayName(),
                places = itinerary.places.mapIndexed { index, item ->
                    ItineraryPlaceUiModel(
                        stopId = item.stopId,
                        name = item.place.name,
                        categoryText = item.place.category.name.lowercase().replaceFirstChar(Char::uppercase),
                        isVisited = item.isVisited,
                        canMoveUp = itinerary.canEdit && index > 0,
                        canMoveDown = itinerary.canEdit && index < lastIndex,
                    )
                },
                availablePlaces = if (!itinerary.canEdit) emptyList() else data.savedPlaces
                    .filter { it.cityId == itinerary.cityId && it.id !in itineraryPlaceIds }
                    .map { ItineraryPlaceOptionUiModel(it.id, it.name) },
                visitedCount = itinerary.places.count { it.isVisited },
                canEdit = itinerary.canEdit,
                canDelete = itinerary.isOwner,
                roleText = if (itinerary.isOwner) null else "Shared with you · ${itinerary.role.lowercase()}",
            )
        }
        ItineraryUiState(
            isLoading = false,
            isOnline = data.sync.isOnline,
            tripTitle = control.title,
            selectedCityId = control.cityId,
            cityOptions = cityOptions,
            itineraries = itineraries,
            errorMessage = control.error,
            renaming = control.renaming,
            deleting = itineraries.firstOrNull { it.id == control.deletingId },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ItineraryUiState(),
    )

    fun onTitleChanged(value: String) {
        tripTitle.value = value
    }

    fun onCitySelected(cityId: String) {
        selectedCityId.value = cityId
    }

    fun create() {
        val cityId = selectedCityId.value
        if (tripTitle.value.isBlank() || cityId == null) {
            errorMessage.value = "Enter a trip title and choose a city with saved places."
            return
        }
        mutate {
            createItinerary(tripTitle.value, cityId)
            tripTitle.value = ""
        }
    }

    fun addPlace(itineraryId: String, placeId: String) = mutate {
        addPlace.invoke(itineraryId, placeId)
    }

    fun removeStop(stopId: String) = mutate {
        removePlace.invoke(stopId)
    }

    fun markVisited(stopId: String, isVisited: Boolean) = mutate {
        markVisited.invoke(stopId, isVisited)
    }

    fun moveUp(stopId: String) = mutate { moveStop.up(stopId) }

    fun moveDown(stopId: String) = mutate { moveStop.down(stopId) }

    // ---- 7A: rename (a dialog) and delete (a confirmation)

    fun startRename(itineraryId: String) {
        val current = uiState.value.itineraries.firstOrNull { it.id == itineraryId } ?: return
        renaming.value = RenameUiModel(itineraryId, current.title)
    }

    fun onRenameTitleChanged(title: String) {
        renaming.value = renaming.value?.copy(title = title)
    }

    fun confirmRename() {
        val rename = renaming.value ?: return
        renaming.value = null
        mutate { renameItinerary(rename.itineraryId, rename.title) }
    }

    fun cancelRename() {
        renaming.value = null
    }

    fun requestDelete(itineraryId: String) {
        deletingId.value = itineraryId
    }

    fun confirmDelete() {
        val itineraryId = deletingId.value ?: return
        deletingId.value = null
        mutate { deleteItinerary(itineraryId) }
    }

    fun cancelDelete() {
        deletingId.value = null
    }

    fun dismissError() {
        errorMessage.value = null
    }

    private fun mutate(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                errorMessage.value = null
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                errorMessage.value = throwable.message ?: "Unable to update itinerary."
            }
        }
    }

    private fun String.toDisplayName(): String =
        split('-').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

    private data class Content(
        val itineraries: List<Itinerary>,
        val savedPlaces: List<Place>,
        val cities: List<City>,
        val sync: SyncState,
    )

    private data class Controls(
        val title: String,
        val cityId: String?,
        val error: String?,
        val renaming: RenameUiModel?,
        val deletingId: String?,
    )
}
