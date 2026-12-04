package co.bitfuse.roamready.data.repository

import androidx.room.withTransaction
import co.bitfuse.roamready.core.common.dispatcher.IoDispatcher
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import co.bitfuse.roamready.core.network.IsoTime
import co.bitfuse.roamready.core.network.RoamReadyApi
import co.bitfuse.roamready.core.network.apiCall
import co.bitfuse.roamready.core.network.dto.InviteCreateDto
import co.bitfuse.roamready.core.network.dto.InviteTokenDto
import co.bitfuse.roamready.core.network.dto.MemberRoleDto
import co.bitfuse.roamready.core.network.dto.OptimizeRequestDto
import co.bitfuse.roamready.core.network.orThrow
import co.bitfuse.roamready.core.sync.SyncEngine
import co.bitfuse.roamready.domain.model.ActivityItem
import co.bitfuse.roamready.domain.model.InvitePreview
import co.bitfuse.roamready.domain.model.OptimizeProposal
import co.bitfuse.roamready.domain.model.SplitDaysProposal
import co.bitfuse.roamready.domain.model.TripMember
import co.bitfuse.roamready.domain.repository.PlanningRepository
import co.bitfuse.roamready.domain.repository.SharingRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Sharing a trip (7B). Members are READ from Room (the pull keeps them);
 * every change goes to the server first (only it can make an invite, and
 * only the owner may change who is in), then a sync brings the result.
 *
 * Why not the outbox, like trip edits? These are not offline edits of MY
 * data: they change what OTHER people may do, so they must be confirmed by
 * the server before the app shows them as done.
 */
class SharingRepositoryImpl @Inject constructor(
    private val api: RoamReadyApi,
    private val json: Json,
    private val database: RoamReadyDatabase,
    private val syncEngine: SyncEngine,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SharingRepository {

    override fun observeMembers(tripId: String): Flow<List<TripMember>> =
        database.tripMemberDao().observeMembers(tripId).map { rows -> rows.map { TripMember(it.userId, it.name, it.role) } }

    override suspend fun createInvite(tripId: String, role: String): String = withContext(ioDispatcher) {
        apiCall(json) { api.createInvite(tripId, InviteCreateDto(role = role)) }.url
    }

    override suspend fun previewInvite(token: String): InvitePreview = withContext(ioDispatcher) {
        val preview = apiCall(json) { api.previewInvite(InviteTokenDto(token)) }
        InvitePreview(
            token = token,
            tripId = preview.tripId,
            title = preview.title,
            cityName = preview.cityName,
            role = preview.role,
            invitedBy = preview.invitedBy,
            memberCount = preview.memberCount,
            alreadyMember = preview.alreadyMember,
        )
    }

    override suspend fun acceptInvite(token: String): String = withContext(ioDispatcher) {
        val accepted = apiCall(json) { api.acceptInvite(InviteTokenDto(token)) }
        syncEngine.sync() // the trip, its stops and members arrive with this pull
        accepted.tripId
    }

    override suspend fun changeRole(tripId: String, userId: String, role: String) = withContext(ioDispatcher) {
        apiCall(json) { api.changeMemberRole(tripId, userId, MemberRoleDto(role)) }
        syncEngine.sync()
        Unit
    }

    override suspend fun removeMember(tripId: String, userId: String) = withContext(ioDispatcher) {
        apiCall(json) { api.removeMember(tripId, userId).orThrow() }
        syncEngine.sync()
        Unit
    }

    /** Left on the server first; then the trip goes from this phone at once (the pull would say so too). */
    override suspend fun leave(tripId: String) = withContext(ioDispatcher) {
        apiCall(json) { api.leaveTrip(tripId).orThrow() }
        database.withTransaction {
            database.itineraryDao().deleteStopsOf(tripId)
            database.tripMemberDao().deleteForTrip(tripId)
            database.itineraryDao().deleteItinerary(tripId)
        }
        syncEngine.sync()
        Unit
    }

    override suspend fun activity(tripId: String): List<ActivityItem> = withContext(ioDispatcher) {
        apiCall(json) { api.getActivity(tripId) }.items.map { ActivityItem(it.id, it.text, IsoTime.toEpochMillis(it.createdAt)) }
    }
}

/**
 * The server's planning (7B). It PROPOSES operations; the traveller looks
 * at the saving and decides (ItineraryRepository.applyProposals). The
 * optimizer is on the server so every member gets the same answer, and the
 * phone never carries a travelling-salesman solver.
 */
class PlanningRepositoryImpl @Inject constructor(
    private val api: RoamReadyApi,
    private val json: Json,
    private val database: RoamReadyDatabase,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : PlanningRepository {

    override suspend fun optimize(tripId: String, dayIndex: Int?): OptimizeProposal = withContext(ioDispatcher) {
        val answer = apiCall(json) { api.optimize(tripId, OptimizeRequestDto(dayIndex)) }
        val names = stopNames(tripId)
        OptimizeProposal(
            beforeWalkingM = answer.before.walkingM,
            afterWalkingM = answer.after.walkingM,
            afterMinutes = answer.after.walkingMinutes,
            savedM = answer.savedM,
            orderNames = answer.order.map { names[it] ?: "?" },
            operations = answer.operations,
        )
    }

    override suspend fun splitDays(tripId: String): SplitDaysProposal = withContext(ioDispatcher) {
        val answer = apiCall(json) { api.splitDays(tripId) }
        val names = stopNames(tripId)
        SplitDaysProposal(
            days = answer.days.sortedBy { it.dayIndex }.map { day -> day.stopIds.map { names[it] ?: "?" } },
            operations = answer.operations,
        )
    }

    private suspend fun stopNames(tripId: String): Map<String, String> =
        database.itineraryDao().getStops(tripId).associate { it.id to it.name }
}
