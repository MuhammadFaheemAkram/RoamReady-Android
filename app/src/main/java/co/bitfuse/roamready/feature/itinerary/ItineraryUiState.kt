package co.bitfuse.roamready.feature.itinerary

data class ItineraryUiState(
    val isLoading: Boolean = true,
    val isOnline: Boolean = true,
    val tripTitle: String = "",
    val selectedCityId: String? = null,
    val cityOptions: List<ItineraryCityOptionUiModel> = emptyList(),
    val itineraries: List<ItineraryUiModel> = emptyList(),
    val errorMessage: String? = null,
    /** 7A: the trip being renamed (a dialog), or null. */
    val renaming: RenameUiModel? = null,
    /** 7A: the trip about to be deleted (a confirmation), or null. */
    val deleting: ItineraryUiModel? = null,
)

data class ItineraryCityOptionUiModel(
    val cityId: String,
    val cityName: String,
)

data class ItineraryUiModel(
    val id: String,
    val title: String,
    val cityName: String,
    val places: List<ItineraryPlaceUiModel>,
    val availablePlaces: List<ItineraryPlaceOptionUiModel>,
    val visitedCount: Int,
    /** 7A: OWNER / EDITOR change the trip; a VIEWER only sees it. */
    val canEdit: Boolean = true,
    /** 7A: only the owner can delete it. */
    val canDelete: Boolean = true,
    /** "Shared with you · viewer", or null for my own trip. */
    val roleText: String? = null,
)

/** 7A: a stop, named by its own id (stopId), as the server's operations do. */
data class ItineraryPlaceUiModel(
    val stopId: String,
    val name: String,
    val categoryText: String,
    val isVisited: Boolean,
    val canMoveUp: Boolean = false,
    val canMoveDown: Boolean = false,
)

data class ItineraryPlaceOptionUiModel(
    val id: String,
    val name: String,
)

data class RenameUiModel(
    val itineraryId: String,
    val title: String,
)
