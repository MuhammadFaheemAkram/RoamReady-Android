package co.bitfuse.roamready.domain.repository

import co.bitfuse.roamready.domain.model.AccountSettings
import co.bitfuse.roamready.domain.model.ActivityItem
import co.bitfuse.roamready.domain.model.InvitePreview
import co.bitfuse.roamready.domain.model.NearbyResult
import co.bitfuse.roamready.domain.model.OptimizeProposal
import co.bitfuse.roamready.domain.model.SplitDaysProposal
import co.bitfuse.roamready.domain.model.TripMember
import kotlinx.coroutines.flow.Flow

/**
 * 7B: sharing a trip. The members come from Room (the pull keeps them);
 * everything else needs the server: an invite is a secret the server makes,
 * and only the owner may change who is in.
 */
interface SharingRepository {
    fun observeMembers(tripId: String): Flow<List<TripMember>>

    /** A new link ("roamready://invite/…") for EDITOR or VIEWER. Shown once: share it at once. */
    suspend fun createInvite(tripId: String, role: String): String
    suspend fun previewInvite(token: String): InvitePreview

    /** Join; returns the trip id. The trip arrives with the sync that follows. */
    suspend fun acceptInvite(token: String): String
    suspend fun changeRole(tripId: String, userId: String, role: String)
    suspend fun removeMember(tripId: String, userId: String)
    suspend fun leave(tripId: String)
    suspend fun activity(tripId: String): List<ActivityItem>
}

/** 7B: the server's planning: it only PROPOSES; applying is ItineraryRepository.applyProposals. */
interface PlanningRepository {
    suspend fun optimize(tripId: String, dayIndex: Int?): OptimizeProposal
    suspend fun splitDays(tripId: String): SplitDaysProposal
}

/** 7B: places near a point; from the server when online, from the downloaded cities when not. */
interface NearbyRepository {
    suspend fun nearby(latitude: Double, longitude: Double): NearbyResult
}

/** 7B: the account's settings on the server, cached on the phone. */
interface AccountSettingsRepository {
    fun observe(): Flow<AccountSettings>
    suspend fun refresh()
    suspend fun setDistanceUnit(unit: String)
    suspend fun setCollaboratorAlerts(enabled: Boolean)
    suspend fun setTripReminders(enabled: Boolean)
}
