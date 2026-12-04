package co.bitfuse.roamready.feature.tripdetail

import co.bitfuse.roamready.domain.model.ActivityItem
import co.bitfuse.roamready.domain.model.OptimizeProposal
import co.bitfuse.roamready.domain.model.SplitDaysProposal
import co.bitfuse.roamready.domain.model.TripMember

/** 7B: one trip, planned: its days, its route, its people. */
data class TripDetailUiState(
    val isLoading: Boolean = true,
    val isMissing: Boolean = false,
    val isOnline: Boolean = true,
    val title: String = "",
    val cityName: String = "",
    /** "Day 2 of 3 · Lisbon time", "Starts in 5 days", "12 – 13 May", "No dates yet". */
    val timingText: String = "",
    val datesText: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val dayCount: Int = 0,
    /** "3 stops · 4.2 km · ~57 min walk" (straight-line distances, x1.3 for the walk). */
    val routeText: String = "",
    val sections: List<DaySection> = emptyList(),
    val canEdit: Boolean = false,
    val isOwner: Boolean = false,
    val members: List<TripMember> = emptyList(),
    val activity: List<ActivityLine> = emptyList(),
    val activityMessage: String? = null,
    val isWorking: Boolean = false,
    val errorMessage: String? = null,
    val dialog: TripDialog? = null,
)

/** "Day 1 · Wed 12 May" with its stops in walking order, or "Not scheduled". */
data class DaySection(
    val title: String,
    val dayIndex: Int?,
    val routeText: String?,
    val stops: List<StopLine>,
)

data class StopLine(
    val stopId: String,
    val name: String,
    val isVisited: Boolean,
    val note: String?,
    /** From the previous stop of the same day: "650 m · ~11 min". */
    val legText: String?,
    val dayIndex: Int?,
)

data class ActivityLine(val id: Long, val text: String, val timeText: String)

sealed interface TripDialog {
    data object Dates : TripDialog
    data class Day(val stopId: String, val stopName: String, val current: Int?) : TripDialog
    data class Note(val stopId: String, val stopName: String, val text: String) : TripDialog
    data class Optimize(val proposal: OptimizeProposal, val savedText: String, val afterText: String) : TripDialog
    data class Split(val proposal: SplitDaysProposal) : TripDialog
    data object Invite : TripDialog
    data class Member(val member: TripMember) : TripDialog
    data object Leave : TripDialog
}

sealed interface TripDetailEffect {
    data class Share(val text: String) : TripDetailEffect
    data class OpenMaps(val url: String) : TripDetailEffect
    data class Message(val text: String) : TripDetailEffect
    data object Closed : TripDetailEffect
}
