package co.bitfuse.roamready.core.sync

import android.util.Log
import androidx.room.withTransaction
import co.bitfuse.roamready.core.auth.TokenStore
import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import co.bitfuse.roamready.core.database.entity.ItineraryEntity
import co.bitfuse.roamready.core.database.entity.ItineraryStopEntity
import co.bitfuse.roamready.core.database.entity.PendingOperationEntity
import co.bitfuse.roamready.core.database.entity.SavedPlaceEntity
import co.bitfuse.roamready.core.database.entity.SyncLogEntity
import co.bitfuse.roamready.core.database.entity.SyncStateEntity
import co.bitfuse.roamready.core.database.entity.TripMemberEntity
import co.bitfuse.roamready.core.datastore.RoamReadyPreferencesDataSource
import co.bitfuse.roamready.core.datastore.CurrentAccount
import co.bitfuse.roamready.core.network.ApiException
import co.bitfuse.roamready.core.network.IsoTime
import co.bitfuse.roamready.core.network.NetworkException
import co.bitfuse.roamready.core.network.RoamReadyApi
import co.bitfuse.roamready.core.network.apiCall
import co.bitfuse.roamready.core.network.dto.ChangeDto
import co.bitfuse.roamready.core.network.dto.MemberRecordDto
import co.bitfuse.roamready.core.network.dto.PushRequestDto
import co.bitfuse.roamready.core.network.dto.PushResultDto
import co.bitfuse.roamready.core.network.dto.SavedPlaceRecordDto
import co.bitfuse.roamready.core.network.dto.StopRecordDto
import co.bitfuse.roamready.core.network.dto.TripRecordDto
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** How a sync ended, for the worker (retry or not) and the "Sync all now" button. */
sealed interface SyncResult {
    data object Success : SyncResult

    /** Offline, timeout, server error: nothing is lost (the outbox keeps it all), try again later. */
    data class Retry(val message: String) : SyncResult

    /** No tokens (signed out, or the refresh token was refused). */
    data object NotLoggedIn : SyncResult
}

/**
 * THE SYNC (7A). One run, in this order:
 *
 *   1. PUSH   the outbox, oldest first, 100 operations per request
 *   2. PULL   what changed on the server since our cursor (my other phones,
 *             people I share a trip with), page by page
 *   3. PACKS  the catalog: the manifest, then only the packs that changed (PackSync)
 *
 * PUSH FIRST: the pull then brings the server's version of what we just
 * sent, so phone and server agree at the end of every sync.
 *
 * WHAT A RESULT MEANS
 *   APPLIED   done: removed from the outbox.
 *   REJECTED  a rule said no (a place already in the trip, a trip someone
 *             deleted): removed from the outbox, and the reason is shown in
 *             the Sync Center. Our local copy is now WRONG (it shows the change
 *             the server refused), so this sync pulls EVERYTHING from the
 *             start instead of the delta: the server's copy replaces ours.
 *   422       the whole push is malformed (an app bug): the batch is sent one
 *             operation at a time, so only the bad one is dropped.
 *   offline / 5xx / 429: stop, retry later (WorkManager's backoff). Nothing lost.
 *   401       the refresh token was refused too: signed out.
 *
 * THE PULL'S ONE RULE: a change for a row that still has an operation in the
 * outbox (edited during this sync) is NOT applied over it, so the screen
 * doesn't jump back. That's safe: when our operation is applied, the
 * server logs a new change for that row, and the next pull brings it whole.
 * Deletions always apply (a trip deleted by its owner is gone, whatever we
 * did to it meanwhile).
 *
 * A Mutex: WorkManager, the Sync all button and sign-in may all ask at once;
 * the second waits for the first, then runs (and finds little to do).
 */
@Singleton
class SyncEngine @Inject constructor(
    private val api: RoamReadyApi,
    private val json: Json,
    private val database: RoamReadyDatabase,
    private val tokenStore: TokenStore,
    private val sessionLocalDataSource: CurrentAccount,
    private val preferences: RoamReadyPreferencesDataSource,
    private val packSync: PackSync,
    private val clock: Clock,
) {
    private val mutex = Mutex()
    private val running = MutableStateFlow(false)

    /** True while a sync runs: the Sync all button's spinner. */
    val isSyncing: StateFlow<Boolean> = running.asStateFlow()

    private val outbox get() = database.pendingOperationDao()
    private val syncStateDao get() = database.syncStateDao()

    suspend fun sync(): SyncResult = mutex.withLock {
        // Both the tokens AND whose data this is (sign-in forgets the account
        // until GET /me answered: see AuthRepositoryImpl.login).
        if (tokenStore.currentTokensBlocking() == null) return SyncResult.NotLoggedIn
        if (sessionLocalDataSource.currentAccount.first() == null) return SyncResult.NotLoggedIn
        running.value = true
        try {
            val report = Report()
            push(report)
            pull(fromStart = report.rejected.isNotEmpty(), report = report)
            report.packs = packSync.sync()

            val lastError = report.rejected.firstOrNull()?.let { first ->
                if (report.rejected.size == 1) first else "$first (and ${report.rejected.size - 1} more)"
            }
            updateState { it.copy(lastSyncedAt = clock.currentTimeMillis(), lastError = lastError) }
            preferences.recordSuccessfulSync(clock.currentTimeMillis())
            log(isSuccess = true, message = report.summary())
            SyncResult.Success
        } catch (error: ApiException) {
            if (error.httpStatus == 401) {
                SyncResult.NotLoggedIn
            } else {
                failed(error.message ?: "The server returned an error.")
            }
        } catch (error: SerializationException) {
            // An answer this app version can't read (a bug, or a server change):
            // the outbox keeps everything, and the Sync Center says something is wrong.
            failed("Unexpected answer from the server. Please update the app.")
        } catch (error: PackFormatException) {
            failed(error.message ?: "Please update the app.")
        } catch (error: PackIntegrityException) {
            failed(error.message ?: "A city pack failed its check.")
        } catch (error: NetworkException) {
            // Offline isn't an error to report: the work waits for the network.
            // (Logged with its cause: "offline" and "wrong server address" look alike.)
            Log.i(TAG, "Sync stopped: the API can't be reached", error.cause)
            preferences.recordFailedSync(clock.currentTimeMillis())
            SyncResult.Retry(error.message ?: "Offline.")
        } finally {
            running.value = false
        }
    }

    private suspend fun failed(message: String): SyncResult {
        updateState { it.copy(lastError = message) }
        preferences.recordFailedSync(clock.currentTimeMillis())
        log(isSuccess = false, message = message)
        return SyncResult.Retry(message)
    }

    // ================================================================== 1. push

    private suspend fun push(report: Report) {
        while (true) {
            val batch = outbox.oldest(PUSH_BATCH_SIZE)
            if (batch.isEmpty()) return
            val results = try {
                send(batch)
            } catch (error: ApiException) {
                if (error.httpStatus != 422) throw error
                // Malformed (an app bug): one at a time, so only the bad one goes.
                sendOneByOne(batch, report)
                continue
            }
            handle(batch, results, report)
        }
    }

    private suspend fun send(batch: List<PendingOperationEntity>): List<PushResultDto> {
        val operations = batch.map { json.decodeFromString(JsonObject.serializer(), it.payload) }
        return apiCall(json) { api.push(PushRequestDto(operations)) }.results
    }

    private suspend fun sendOneByOne(batch: List<PendingOperationEntity>, report: Report) {
        for (operation in batch) {
            try {
                handle(listOf(operation), send(listOf(operation)), report)
            } catch (error: ApiException) {
                if (error.httpStatus != 422) throw error
                outbox.deleteByOpIds(listOf(operation.opId))
                report.rejected += "A ${operation.type.lowercase().replace('_', ' ')} the server can't read was dropped."
            }
        }
    }

    private suspend fun handle(batch: List<PendingOperationEntity>, results: List<PushResultDto>, report: Report) {
        val answered = mutableListOf<String>()
        for (result in results) {
            answered += result.opId
            if (result.status == STATUS_APPLIED) {
                report.sent += 1
            } else {
                report.rejected += result.message ?: result.reason ?: "A change was refused."
            }
        }
        if (answered.isEmpty()) error("The server answered no operation of ${batch.size}")
        outbox.deleteByOpIds(answered)
    }

    // ================================================================== 2. pull

    /**
     * [fromStart]: ignore our cursor and pull EVERYTHING (after a rejection,
     * or the first sync after sign-in, or when the server asks for it):
     * then the server's copy REPLACES ours, rows still in the outbox excepted.
     */
    private suspend fun pull(fromStart: Boolean, report: Report) {
        val cursor = if (fromStart) null else syncStateDao.get()?.pullCursor
        if (cursor == null) {
            pullEverything(report)
            return
        }
        try {
            pullDelta(cursor, report)
        } catch (error: ApiException) {
            // The server doesn't know our cursor (its database was restored): start over.
            if (error.code != "SYNC_RESET_REQUIRED") throw error
            pullEverything(report)
        }
    }

    /** Page by page; each page and its cursor are saved in ONE transaction. */
    private suspend fun pullDelta(startCursor: String, report: Report) {
        var cursor = startCursor
        do {
            val page = apiCall(json) { api.pull(cursor) }
            database.withTransaction {
                val pending = pendingEntityIds()
                for (change in page.changes) apply(change, pending)
                updateState { it.copy(pullCursor = page.cursor) }
            }
            report.received += page.changes.size
            cursor = page.cursor
        } while (page.hasMore)
    }

    /**
     * Every page first, then ONE transaction: delete what the server doesn't
     * have (unless it's still in our outbox), upsert what it has, save the cursor.
     * The screens never see a half-replaced state.
     */
    private suspend fun pullEverything(report: Report) {
        val changes = mutableListOf<ChangeDto>()
        var cursor: String? = null
        do {
            val page = apiCall(json) { api.pull(cursor) }
            changes += page.changes
            cursor = page.cursor
        } while (page.hasMore)

        val serverTrips = mutableSetOf<String>()
        val serverStops = mutableSetOf<String>()
        val serverSaved = mutableSetOf<String>()
        for (change in changes) {
            if (change.deleted) continue
            when (change.entity) {
                ENTITY_TRIP -> serverTrips += change.id
                ENTITY_STOP -> serverStops += change.id
                ENTITY_SAVED_PLACE -> serverSaved += change.id
            }
        }

        val itineraryDao = database.itineraryDao()
        database.withTransaction {
            val pending = pendingEntityIds()
            for (trip in itineraryDao.getAllItineraries()) {
                if (trip.id !in serverTrips && trip.id !in pending) {
                    itineraryDao.deleteStopsOf(trip.id)
                    itineraryDao.deleteItinerary(trip.id)
                }
            }
            for (stop in itineraryDao.getAllStops()) {
                if (stop.id !in serverStops && stop.id !in pending && stop.itineraryId !in pending) {
                    itineraryDao.deleteStop(stop.id)
                }
            }
            // Members are never edited here (no outbox): the server's list replaces ours.
            database.tripMemberDao().deleteAll()
            for (saved in database.savedPlaceDao().getAll()) {
                if (saved.placeId !in serverSaved && saved.placeId !in pending) {
                    database.savedPlaceDao().delete(saved.placeId)
                }
            }
            for (change in changes) apply(change, pending)
            updateState { it.copy(pullCursor = cursor) }
        }
        report.received += changes.size
    }

    /** The trips / stops / places that still have an operation waiting in the outbox. */
    private suspend fun pendingEntityIds(): Set<String> = outbox.getAll().map { it.entityId }.toSet()

    private suspend fun apply(change: ChangeDto, pending: Set<String>) {
        val record = change.record
        if (!change.deleted && change.id in pending) return // ours is newer: see the class comment
        when (change.entity) {
            ENTITY_SAVED_PLACE -> if (change.deleted || record == null) {
                database.savedPlaceDao().delete(change.id)
            } else {
                database.savedPlaceDao().upsert(json.decodeFromJsonElement(SavedPlaceRecordDto.serializer(), record).toEntity())
            }
            ENTITY_TRIP -> if (change.deleted || record == null) {
                // Deleted, or I'm no longer in it: the trip, its stops and its members go.
                database.itineraryDao().deleteStopsOf(change.id)
                database.tripMemberDao().deleteForTrip(change.id)
                database.itineraryDao().deleteItinerary(change.id)
            } else {
                database.itineraryDao().upsertItinerary(json.decodeFromJsonElement(TripRecordDto.serializer(), record).toEntity())
            }
            ENTITY_STOP -> if (change.deleted || record == null) {
                database.itineraryDao().deleteStop(change.id)
            } else {
                database.itineraryDao().upsertStop(json.decodeFromJsonElement(StopRecordDto.serializer(), record).toEntity())
            }
            // 7B: who is in a trip. The id is "<tripId>:<userId>".
            ENTITY_MEMBER -> if (change.deleted || record == null) {
                val tripId = change.id.substringBefore(':')
                val userId = change.id.substringAfter(':')
                database.tripMemberDao().delete(tripId, userId)
            } else {
                database.tripMemberDao().upsert(json.decodeFromJsonElement(MemberRecordDto.serializer(), record).toEntity())
            }
            else -> Unit // a kind from a newer server: ignored
        }
    }

    private fun SavedPlaceRecordDto.toEntity() = SavedPlaceEntity(
        placeId = placeId,
        cityId = cityId,
        name = name,
        description = description,
        category = category,
        imageUrl = imageUrl,
        rating = rating,
        savedAt = IsoTime.toEpochMillis(savedAt),
        latitude = latitude,
        longitude = longitude,
    )

    private fun TripRecordDto.toEntity() = ItineraryEntity(
        id = id,
        title = title,
        cityId = cityId,
        createdAt = IsoTime.toEpochMillis(createdAt),
        role = role,
        startDate = startDate,
        endDate = endDate,
    )

    private fun MemberRecordDto.toEntity() = TripMemberEntity(
        tripId = tripId,
        userId = userId,
        name = name,
        role = role,
        joinedAt = IsoTime.toEpochMillis(joinedAt),
    )

    private fun StopRecordDto.toEntity() = ItineraryStopEntity(
        id = id,
        itineraryId = tripId,
        placeId = placeId,
        cityId = cityId,
        name = name,
        description = description,
        category = category,
        imageUrl = imageUrl,
        rating = rating,
        latitude = latitude,
        longitude = longitude,
        sortKey = sortKey,
        isVisited = visited,
        visitedAt = IsoTime.toEpochMillisOrNull(visitedAt),
        addedAt = IsoTime.toEpochMillis(addedAt),
        dayIndex = dayIndex,
        note = note,
    )

    // ================================================================== state and log

    /** Read-modify-write of the single sync_state row. */
    private suspend fun updateState(change: (SyncStateEntity) -> SyncStateEntity) {
        val current = syncStateDao.get() ?: SyncStateEntity()
        syncStateDao.upsert(change(current))
    }

    private suspend fun log(isSuccess: Boolean, message: String) {
        database.syncDao().insertLog(
            SyncLogEntity(timestamp = clock.currentTimeMillis(), operation = "SYNC", isSuccess = isSuccess, message = message),
        )
    }

    /** What one run did, for the Sync Center's log. */
    private class Report {
        var sent = 0
        val rejected = mutableListOf<String>()
        var received = 0
        var packs: PackReport? = null

        fun summary(): String = buildString {
            append("Sent $sent change${if (sent == 1) "" else "s"}")
            if (rejected.isNotEmpty()) append(", ${rejected.size} refused")
            append(" · $received update${if (received == 1) "" else "s"} from the server")
            packs?.let { append(" · ").append(it.summary()) }
        }
    }

    companion object {
        private const val TAG = "RoamReadySync"
        const val PUSH_BATCH_SIZE = 100 // the API's limit per push
        const val STATUS_APPLIED = "APPLIED"
        const val ENTITY_SAVED_PLACE = "SAVED_PLACE"
        const val ENTITY_TRIP = "TRIP"
        const val ENTITY_STOP = "STOP"
        const val ENTITY_MEMBER = "MEMBER"
    }
}
