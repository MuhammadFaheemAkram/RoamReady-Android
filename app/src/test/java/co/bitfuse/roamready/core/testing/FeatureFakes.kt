package co.bitfuse.roamready.core.testing

import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.domain.model.CacheStatus
import co.bitfuse.roamready.domain.model.Account
import co.bitfuse.roamready.domain.model.AccountSettings
import co.bitfuse.roamready.domain.model.AppSettings
import co.bitfuse.roamready.domain.model.AuthSession
import co.bitfuse.roamready.domain.model.City
import co.bitfuse.roamready.domain.model.Itinerary
import co.bitfuse.roamready.domain.model.ItineraryPlace
import co.bitfuse.roamready.domain.model.Place
import co.bitfuse.roamready.domain.model.PlaceCategory
import co.bitfuse.roamready.domain.model.SyncLog
import co.bitfuse.roamready.domain.model.SyncState
import co.bitfuse.roamready.domain.repository.AccountSettingsRepository
import co.bitfuse.roamready.domain.repository.AuthRepository
import co.bitfuse.roamready.domain.repository.CityRepository
import co.bitfuse.roamready.domain.repository.ItineraryRepository
import co.bitfuse.roamready.domain.repository.PlaceRepository
import co.bitfuse.roamready.domain.repository.SavedPlaceRepository
import co.bitfuse.roamready.domain.repository.SettingsRepository
import co.bitfuse.roamready.domain.repository.SyncRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject

class FakeClock(var now: Long = 10_000L) : Clock {
    override fun currentTimeMillis(): Long = now
}

class FakeCityRepository : CityRepository {
    val cities = MutableStateFlow<List<City>>(emptyList())
    var refreshResult: Result<Unit> = Result.success(Unit)
    var refreshGate: CompletableDeferred<Unit>? = null
    var refreshCalls = 0

    override fun observeCities(): Flow<List<City>> = cities
    override fun observeCity(cityId: String): Flow<City?> =
        cities.map { values -> values.firstOrNull { it.id == cityId } }

    override suspend fun refreshCities(): Result<Unit> {
        refreshCalls++
        refreshGate?.await()
        return refreshResult
    }

    override suspend fun refreshCity(cityId: String): Result<Unit> = refreshCities()
}

class FakePlaceRepository : PlaceRepository {
    val places = MutableStateFlow<List<Place>>(emptyList())

    override fun observePlaces(cityId: String): Flow<List<Place>> =
        places.map { values -> values.filter { it.cityId == cityId } }

    override fun observePlace(placeId: String): Flow<Place?> =
        places.map { values -> values.firstOrNull { it.id == placeId } }

    override suspend fun refreshPlaces(cityId: String): Result<Unit> = Result.success(Unit)
}

class FakeSavedPlaceRepository : SavedPlaceRepository {
    val places = MutableStateFlow<List<Place>>(emptyList())
    val savedIds = mutableListOf<String>()
    val unsavedIds = mutableListOf<String>()

    override fun observeSavedPlaces(): Flow<List<Place>> = places

    override suspend fun savePlace(placeId: String) {
        savedIds += placeId
    }

    override suspend fun unsavePlace(placeId: String) {
        unsavedIds += placeId
        places.value = places.value.filterNot { it.id == placeId }
    }
}

class FakeSyncRepository : SyncRepository {
    val state = MutableStateFlow(syncState())
    val logs = MutableStateFlow<List<SyncLog>>(emptyList())
    var syncResult: Result<Unit> = Result.success(Unit)
    var syncCalls = 0
    var clearCalls = 0
    var clearFailure: Throwable? = null

    override fun observeSyncState(): Flow<SyncState> = state
    override fun observeSyncLogs(): Flow<List<SyncLog>> = logs
    override suspend fun syncAll(): Result<Unit> {
        syncCalls++
        return syncResult
    }

    override suspend fun clearCache() {
        clearCalls++
        clearFailure?.let { throw it }
    }
}

class FakeSettingsRepository : SettingsRepository {
    val settings = MutableStateFlow(AppSettings(isFirstLaunch = false))
    var failure: Throwable? = null

    override fun observeSettings(): Flow<AppSettings> = settings

    override suspend fun setDarkMode(enabled: Boolean) = update {
        it.copy(darkModeEnabled = enabled)
    }

    override suspend fun setDynamicColor(enabled: Boolean) = update {
        it.copy(dynamicColorEnabled = enabled)
    }

    override suspend fun setAutoSync(enabled: Boolean) = update {
        it.copy(autoSyncEnabled = enabled)
    }

    override suspend fun setCacheExpiration(expirationMillis: Long) = update {
        it.copy(cacheExpirationMillis = expirationMillis)
    }

    override suspend fun setFirstLaunch(isFirstLaunch: Boolean) = update {
        it.copy(isFirstLaunch = isFirstLaunch)
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        failure?.let { throw it }
        settings.value = transform(settings.value)
    }
}

/** 7A: stops have their own ids ("stop-<placeId>" here) and are kept in list order. */
class FakeItineraryRepository : ItineraryRepository {
    val itineraries = MutableStateFlow<List<Itinerary>>(emptyList())
    val placeCatalog = mutableMapOf<String, Place>()
    val createdIds = mutableListOf<String>()
    val addedPlaces = mutableListOf<Pair<String, String>>()
    val removedStops = mutableListOf<String>()
    val visitedUpdates = mutableListOf<Pair<String, Boolean>>()
    val renames = mutableListOf<Pair<String, String>>()
    val deletedIds = mutableListOf<String>()
    val moves = mutableListOf<Pair<String, Int>>()

    override fun observeItineraries(): Flow<List<Itinerary>> = itineraries
    override fun observeItinerary(itineraryId: String): Flow<Itinerary?> =
        itineraries.map { values -> values.firstOrNull { it.id == itineraryId } }

    override suspend fun createItinerary(id: String, title: String, cityId: String) {
        createdIds += id
        itineraries.value = itineraries.value + Itinerary(id, title, cityId, emptyList())
    }

    override suspend fun renameItinerary(itineraryId: String, title: String) {
        renames += itineraryId to title
        updateTrip(itineraryId) { it.copy(title = title) }
    }

    override suspend fun deleteItinerary(itineraryId: String) {
        deletedIds += itineraryId
        itineraries.value = itineraries.value.filterNot { it.id == itineraryId }
    }

    override suspend fun addPlace(itineraryId: String, placeId: String) {
        addedPlaces += itineraryId to placeId
        val place = requireNotNull(placeCatalog[placeId])
        updateTrip(itineraryId) { trip ->
            trip.copy(places = trip.places + ItineraryPlace("stop-$placeId", place, "k${trip.places.size}", false))
        }
    }

    override suspend fun removeStop(stopId: String) {
        removedStops += stopId
        itineraries.value = itineraries.value.map { trip -> trip.copy(places = trip.places.filterNot { it.stopId == stopId }) }
    }

    override suspend fun markVisited(stopId: String, isVisited: Boolean) {
        visitedUpdates += stopId to isVisited
        itineraries.value = itineraries.value.map { trip ->
            trip.copy(places = trip.places.map { if (it.stopId == stopId) it.copy(isVisited = isVisited) else it })
        }
    }

    override suspend fun moveStop(stopId: String, offset: Int) {
        moves += stopId to offset
        itineraries.value = itineraries.value.map { trip ->
            val from = trip.places.indexOfFirst { it.stopId == stopId }
            val to = from + offset
            if (from < 0 || to !in trip.places.indices) return@map trip
            val reordered = trip.places.toMutableList()
            reordered.add(to, reordered.removeAt(from))
            trip.copy(places = reordered)
        }
    }

    // 7B
    val appliedProposals = mutableListOf<JsonObject>()

    override suspend fun setDates(itineraryId: String, startDate: String?, endDate: String?) =
        updateTrip(itineraryId) { it.copy(startDate = startDate, endDate = endDate) }

    override suspend fun setStopDay(stopId: String, dayIndex: Int?) {
        itineraries.value = itineraries.value.map { trip ->
            trip.copy(places = trip.places.map { if (it.stopId == stopId) it.copy(dayIndex = dayIndex) else it })
        }
    }

    override suspend fun setStopNote(stopId: String, note: String?) {
        itineraries.value = itineraries.value.map { trip ->
            trip.copy(places = trip.places.map { if (it.stopId == stopId) it.copy(note = note) else it })
        }
    }

    override suspend fun applyProposals(itineraryId: String, proposals: List<JsonObject>) {
        appliedProposals += proposals
    }

    private fun updateTrip(itineraryId: String, change: (Itinerary) -> Itinerary) {
        itineraries.value = itineraries.value.map { if (it.id == itineraryId) change(it) else it }
    }
}

/** 7B: the server's account settings, in memory. */
class FakeAccountSettingsRepository : AccountSettingsRepository {
    val settings = MutableStateFlow(AccountSettings())
    var failure: Throwable? = null

    override fun observe(): Flow<AccountSettings> = settings
    override suspend fun refresh() = Unit
    override suspend fun setDistanceUnit(unit: String) = update { it.copy(distanceUnit = unit) }
    override suspend fun setCollaboratorAlerts(enabled: Boolean) = update { it.copy(collaboratorAlerts = enabled) }
    override suspend fun setTripReminders(enabled: Boolean) = update { it.copy(tripReminders = enabled) }

    private fun update(change: (AccountSettings) -> AccountSettings) {
        failure?.let { throw it }
        settings.value = change(settings.value)
    }
}

/** 7A: a signed-in traveller, without a server. */
class FakeAuthRepository(
    account: Account? = Account(id = "u1", email = "demo@roamready.app", name = "Demo Traveller", role = "TRAVELLER"),
) : AuthRepository {
    val session = MutableStateFlow(account?.let { AuthSession(it) })
    var logoutCalls = 0

    override fun observeSession(): Flow<AuthSession?> = session

    override suspend fun login(email: String, password: String): AuthSession {
        val signedIn = AuthSession(Account("u1", email, "Demo Traveller", "TRAVELLER"))
        session.value = signedIn
        return signedIn
    }

    override suspend fun signUp(name: String, email: String, password: String): AuthSession = login(email, password)

    override suspend fun logout() {
        logoutCalls++
        session.value = null
    }
}

fun cachedCity(
    id: String = "lisbon",
    name: String = "Lisbon",
    country: String = "Portugal",
) = City(
    id = id,
    name = name,
    country = country,
    description = "A cached city guide",
    imageUrl = "",
    travelTips = listOf("Start early"),
    lastUpdated = 9_000L,
    cacheStatus = CacheStatus.FRESH,
)

fun cachedPlace(
    id: String = "belem-tower",
    cityId: String = "lisbon",
    name: String = "Belém Tower",
    category: PlaceCategory = PlaceCategory.LANDMARK,
    isSaved: Boolean = false,
) = Place(
    id = id,
    cityId = cityId,
    name = name,
    description = "Riverside landmark",
    category = category,
    imageUrl = "",
    rating = 4.6,
    isSaved = isSaved,
)

fun syncState(
    isOnline: Boolean = true,
    cacheStatus: CacheStatus = CacheStatus.FRESH,
) = SyncState(
    isOnline = isOnline,
    isSyncing = false,
    lastSuccessfulSync = 9_000L,
    lastFailedSync = null,
    cacheStatus = cacheStatus,
    cachedCitiesCount = 1,
    cachedPlacesCount = 1,
    savedPlacesCount = 0,
)
