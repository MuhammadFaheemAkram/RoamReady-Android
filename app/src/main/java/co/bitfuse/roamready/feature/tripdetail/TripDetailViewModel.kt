package co.bitfuse.roamready.feature.tripdetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.core.common.time.RelativeTimeFormatter
import co.bitfuse.roamready.domain.model.AccountSettings
import co.bitfuse.roamready.domain.model.City
import co.bitfuse.roamready.domain.model.Itinerary
import co.bitfuse.roamready.domain.model.ItineraryPlace
import co.bitfuse.roamready.domain.model.TripMember
import co.bitfuse.roamready.domain.planning.Distances
import co.bitfuse.roamready.domain.planning.MapsLinks
import co.bitfuse.roamready.domain.planning.RoutePlanner
import co.bitfuse.roamready.domain.planning.RoutePoint
import co.bitfuse.roamready.domain.planning.RouteTotals
import co.bitfuse.roamready.domain.planning.TripDays
import co.bitfuse.roamready.domain.planning.TripStatus
import co.bitfuse.roamready.domain.planning.TripTiming
import co.bitfuse.roamready.domain.repository.AccountSettingsRepository
import co.bitfuse.roamready.domain.repository.CityRepository
import co.bitfuse.roamready.domain.repository.ItineraryRepository
import co.bitfuse.roamready.domain.repository.PlanningRepository
import co.bitfuse.roamready.domain.repository.SharingRepository
import co.bitfuse.roamready.domain.repository.SyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ONE TRIP (7B): its dates and days, its route, its people.
 *
 * What works offline: everything about the trip itself (dates, days,
 * notes, the route's distances, Open in Maps): those are local edits with an
 * outbox operation, or computed here. What needs the server: Optimize and
 * Split into days (the server's planner), sharing, members, activity.
 *
 * The new 7B screens talk to the repository contracts directly: one-line
 * use cases would add files, not logic.
 */
@HiltViewModel
class TripDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val itineraries: ItineraryRepository,
    private val sharing: SharingRepository,
    private val planning: PlanningRepository,
    private val accountSettings: AccountSettingsRepository,
    cities: CityRepository,
    syncRepository: SyncRepository,
    private val clock: Clock,
    private val timeFormatter: RelativeTimeFormatter,
) : ViewModel() {
    private val tripId: String = checkNotNull(savedStateHandle["tripId"])

    private val dialog = MutableStateFlow<TripDialog?>(null)
    private val working = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val activity = MutableStateFlow<List<ActivityLine>>(emptyList())
    private val activityMessage = MutableStateFlow<String?>(null)
    private val effectChannel = Channel<TripDetailEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    // Eagerly: the actions (Open in Maps, the optimizer's dialog) read them too.
    private val trip: StateFlow<Itinerary?> =
        itineraries.observeItinerary(tripId).stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val settings: StateFlow<AccountSettings> =
        accountSettings.observe().stateIn(viewModelScope, SharingStarted.Eagerly, AccountSettings())

    private val data = combine(
        trip,
        cities.observeCities(),
        sharing.observeMembers(tripId),
        settings,
        syncRepository.observeSyncState().map { it.isOnline },
    ) { trip, allCities, members, settings, online -> Data(trip, allCities, members, settings, online) }

    private val controls = combine(dialog, working, error, activity, activityMessage) { d, w, e, a, m -> Controls(d, w, e, a, m) }

    val uiState: StateFlow<TripDetailUiState> = combine(data, controls) { data, controls ->
        build(data, controls)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TripDetailUiState())

    init {
        refreshActivity()
    }

    // ------------------------------------------------------------------ building the screen

    private fun build(data: Data, controls: Controls): TripDetailUiState {
        val trip = data.trip ?: return TripDetailUiState(isLoading = false, isMissing = true)
        val city = data.cities.firstOrNull { it.id == trip.cityId }
        val unit = data.settings.distanceUnit
        val timing = TripDays.timing(trip.startDate, trip.endDate, city?.timeZone ?: "UTC", Instant.ofEpochMilli(clock.currentTimeMillis()))
        val whole = RoutePlanner.route(trip.places.map { it.point() })

        val sections = mutableListOf<DaySection>()
        if (trip.startDate != null && timing.dayCount != null) {
            for (day in 1..timing.dayCount) {
                val stops = trip.places.filter { it.dayIndex == day }
                val date = TripDays.dateOfDay(trip.startDate, day)
                sections += section("Day $day · ${date.format(DAY_FORMAT)}", day, stops, unit, showEmpty = true)
            }
            val unscheduled = trip.places.filter { it.dayIndex == null }
            if (unscheduled.isNotEmpty()) sections += section("Not scheduled", null, unscheduled, unit, showEmpty = false)
        } else {
            sections += section("Stops", null, trip.places, unit, showEmpty = true)
        }

        return TripDetailUiState(
            isLoading = false,
            isOnline = data.online,
            title = trip.title,
            cityName = city?.name ?: trip.cityId,
            timingText = timingText(timing, city?.name),
            datesText = datesText(trip.startDate, trip.endDate),
            startDate = trip.startDate,
            endDate = trip.endDate,
            dayCount = timing.dayCount ?: 0,
            routeText = "${trip.places.size} stop${if (trip.places.size == 1) "" else "s"}" +
                if (trip.places.size > 1) " · ${routeText(whole.totals, unit)}" else "",
            sections = sections,
            canEdit = trip.canEdit,
            isOwner = trip.isOwner,
            members = data.members,
            activity = controls.activity,
            activityMessage = controls.activityMessage,
            isWorking = controls.working,
            errorMessage = controls.error,
            dialog = controls.dialog,
        )
    }

    private fun section(title: String, day: Int?, stops: List<ItineraryPlace>, unit: String, showEmpty: Boolean): DaySection {
        val route = RoutePlanner.route(stops.map { it.point() })
        val lines = stops.mapIndexed { index, stop ->
            StopLine(
                stopId = stop.stopId,
                name = stop.place.name,
                isVisited = stop.isVisited,
                note = stop.note,
                legText = if (index == 0) null else route.legs[index - 1].totals.let { "${Distances.format(it.walkingM, unit)} · ~${it.walkingMinutes} min" },
                dayIndex = stop.dayIndex,
            )
        }
        val routeLine = when {
            stops.size > 1 -> routeText(route.totals, unit)
            stops.isEmpty() && showEmpty -> "Nothing planned"
            else -> null
        }
        return DaySection(title, day, routeLine, lines)
    }

    private fun routeText(totals: RouteTotals, unit: String) =
        "${Distances.format(totals.walkingM, unit)} · ~${totals.walkingMinutes} min walk"

    private fun timingText(timing: TripTiming, cityName: String?): String = when (timing.status) {
        TripStatus.NO_DATES -> "No dates yet"
        TripStatus.ONGOING -> "Day ${timing.currentDay} of ${timing.dayCount} · ${cityName ?: "local"} time"
        TripStatus.FINISHED -> "Finished"
        TripStatus.UPCOMING -> if (timing.daysUntilStart == 1) "Starts tomorrow" else "Starts in ${timing.daysUntilStart} days"
    }

    private fun datesText(start: String?, end: String?): String? {
        if (start == null || end == null) return null
        val first = LocalDate.parse(start)
        val last = LocalDate.parse(end)
        return if (first == last) first.format(DATE_FORMAT) else "${first.format(DATE_FORMAT)} – ${last.format(DATE_FORMAT)}"
    }

    private fun ItineraryPlace.point() = RoutePoint(stopId, latitude, longitude)

    // ------------------------------------------------------------------ dates, days, notes (offline OK)

    fun editDates() = open(TripDialog.Dates)

    /** Dates from the picker: UTC midnight millis, as Material3's DateRangePicker gives them. */
    fun setDates(startMillis: Long?, endMillis: Long?) = run(closeDialog = true) {
        val start = startMillis?.let { LocalDate.ofEpochDay(Math.floorDiv(it, DAY_MILLIS)).toString() }
        val end = endMillis?.let { LocalDate.ofEpochDay(Math.floorDiv(it, DAY_MILLIS)).toString() }
        itineraries.setDates(tripId, start, end ?: start)
    }

    fun clearDates() = run(closeDialog = true) { itineraries.setDates(tripId, null, null) }

    fun chooseDay(stop: StopLine) {
        if (uiState.value.dayCount == 0) {
            error.value = "Give the trip dates first: then each stop can have a day."
            return
        }
        open(TripDialog.Day(stop.stopId, stop.name, stop.dayIndex))
    }

    fun setDay(stopId: String, dayIndex: Int?) = run(closeDialog = true) { itineraries.setStopDay(stopId, dayIndex) }

    fun editNote(stop: StopLine) = open(TripDialog.Note(stop.stopId, stop.name, stop.note.orEmpty()))

    fun onNoteChanged(text: String) {
        val current = dialog.value as? TripDialog.Note ?: return
        dialog.value = current.copy(text = text.take(500))
    }

    fun saveNote() {
        val note = dialog.value as? TripDialog.Note ?: return
        run(closeDialog = true) { itineraries.setStopNote(note.stopId, note.text) }
    }

    fun setVisited(stopId: String, visited: Boolean) = run { itineraries.markVisited(stopId, visited) }

    /** Google Maps, walking, through the stops of [dayIndex] (or the whole trip) in order. */
    fun openInMaps(dayIndex: Int?) {
        val current = trip.value ?: return
        val stops = current.places.filter { dayIndex == null || it.dayIndex == dayIndex }
        val url = MapsLinks.walkingDirections(stops.map { it.latitude to it.longitude })
        if (url == null) {
            error.value = "Add at least one stop to open the route in Maps."
            return
        }
        viewModelScope.launch { effectChannel.send(TripDetailEffect.OpenMaps(url)) }
    }

    // ------------------------------------------------------------------ the server's planner (online)

    fun optimize(dayIndex: Int?) = run {
        val proposal = planning.optimize(tripId, dayIndex)
        if (proposal.savedM <= 0 || proposal.operations.isEmpty()) {
            effectChannel.send(TripDetailEffect.Message("This order is already the shortest found."))
        } else {
            val unit = settings.value.distanceUnit
            dialog.value = TripDialog.Optimize(
                proposal = proposal,
                savedText = "Saves ${Distances.format(proposal.savedM, unit)} of walking",
                afterText = "~${proposal.afterMinutes} min walk (${Distances.format(proposal.afterWalkingM, unit)})",
            )
        }
    }

    fun splitDays() = run {
        if (uiState.value.dayCount == 0) throw IllegalStateException("Give the trip dates first.")
        dialog.value = TripDialog.Split(planning.splitDays(tripId))
    }

    /** "Apply": the proposals become ordinary edits (local at once, pushed with new opIds). */
    fun applyProposal() {
        val operations = when (val current = dialog.value) {
            is TripDialog.Optimize -> current.proposal.operations
            is TripDialog.Split -> current.proposal.operations
            else -> return
        }
        run(closeDialog = true) { itineraries.applyProposals(tripId, operations) }
    }

    // ------------------------------------------------------------------ sharing (online)

    fun startInvite() = open(TripDialog.Invite)

    /** A new link for [role], then the share sheet. The link is shown ONCE: the server keeps only its hash. */
    fun createInvite(role: String) = run(closeDialog = true) {
        val url = sharing.createInvite(tripId, role)
        val text = "Join my trip \"${uiState.value.title}\" on RoamReady: $url"
        effectChannel.send(TripDetailEffect.Share(text))
    }

    fun manageMember(member: TripMember) {
        if (!uiState.value.isOwner || member.role == "OWNER") return
        open(TripDialog.Member(member))
    }

    fun changeRole(member: TripMember, role: String) = run(closeDialog = true) {
        sharing.changeRole(tripId, member.userId, role)
        effectChannel.send(TripDetailEffect.Message("${member.name} is now ${role.lowercase()}"))
    }

    fun removeMember(member: TripMember) = run(closeDialog = true) {
        sharing.removeMember(tripId, member.userId)
        effectChannel.send(TripDetailEffect.Message("${member.name} was removed"))
    }

    fun requestLeave() = open(TripDialog.Leave)

    fun leave() = run(closeDialog = true) {
        sharing.leave(tripId)
        effectChannel.send(TripDetailEffect.Closed)
    }

    fun refreshActivity() {
        viewModelScope.launch {
            try {
                val items = sharing.activity(tripId)
                activity.value = items.map { ActivityLine(it.id, it.text, timeFormatter.format(it.createdAt)) }
                activityMessage.value = if (items.isEmpty()) "Nothing yet." else null
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Throwable) {
                // Offline, or a trip still only on this phone (not pushed yet): no history to show.
                activityMessage.value = "Activity needs a connection."
            }
        }
    }

    // ------------------------------------------------------------------ plumbing

    fun dismissDialog() {
        dialog.value = null
    }

    fun dismissError() {
        error.value = null
    }

    private fun open(target: TripDialog) {
        error.value = null
        dialog.value = target
    }

    private fun run(closeDialog: Boolean = false, block: suspend () -> Unit) {
        viewModelScope.launch {
            working.value = true
            error.value = null
            try {
                block()
                if (closeDialog) dialog.value = null
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Throwable) {
                error.value = failure.message ?: "Something went wrong."
            } finally {
                working.value = false
            }
        }
    }

    private data class Data(
        val trip: Itinerary?,
        val cities: List<City>,
        val members: List<TripMember>,
        val settings: AccountSettings,
        val online: Boolean,
    )

    private data class Controls(
        val dialog: TripDialog?,
        val working: Boolean,
        val error: String?,
        val activity: List<ActivityLine>,
        val activityMessage: String?,
    )

    private companion object {
        const val DAY_MILLIS = 86_400_000L
        // Getters, not constants: the phone's language can change while the app runs.
        val DAY_FORMAT: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
        val DATE_FORMAT: DateTimeFormatter get() = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    }
}
