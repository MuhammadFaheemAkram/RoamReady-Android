package co.bitfuse.roamready.core.sync

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import co.bitfuse.roamready.core.auth.AuthTokens
import co.bitfuse.roamready.core.auth.SessionState
import co.bitfuse.roamready.core.auth.TokenStore
import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import co.bitfuse.roamready.core.database.entity.ItineraryEntity
import co.bitfuse.roamready.core.database.entity.ItineraryStopEntity
import co.bitfuse.roamready.core.database.entity.PendingOperationEntity
import co.bitfuse.roamready.core.datastore.RoamReadyPreferencesDataSource
import co.bitfuse.roamready.core.datastore.CurrentAccount
import co.bitfuse.roamready.core.network.RoamReadyApi
import co.bitfuse.roamready.domain.model.Account
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * THE SYNC, end to end on a device (7A): a real Room database (in memory),
 * the real Retrofit API, and a fake server (MockWebServer) that answers with
 * the API's RECORDED answers (src/test/resources/contract/, shared as assets).
 */
@RunWith(AndroidJUnit4::class)
class SyncEngineTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = true }
    private lateinit var server: MockWebServer
    private lateinit var database: RoamReadyDatabase
    private lateinit var engine: SyncEngine
    private lateinit var scope: CoroutineScope
    private lateinit var fake: FakeServer
    private val tokens = FakeTokenStore()

    @Before
    fun setUp() = runBlocking {
        fake = FakeServer()
        server = MockWebServer().apply { dispatcher = fake; start() }
        database = Room.inMemoryDatabaseBuilder(context, RoamReadyDatabase::class.java).build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val preferences = RoamReadyPreferencesDataSource(
            PreferenceDataStoreFactory.create(scope = scope) { File(context.cacheDir, "sync-test-${UUID.randomUUID()}.preferences_pb") },
        )
        // A signed-in account WITHOUT the app's real session file (these tests
        // run inside the installed app: they must not sign its user out).
        val session = object : CurrentAccount {
            override val currentAccount = MutableStateFlow<Account?>(Account("u1", "demo@roamready.app", "Demo", "TRAVELLER"))
        }

        val api = Retrofit.Builder()
            .baseUrl(server.url("/api/v1/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RoamReadyApi::class.java)
        val clock = object : Clock {
            override fun currentTimeMillis() = 1_764_766_800_000L
        }
        engine = SyncEngine(api, json, database, tokens, session, preferences, PackSync(api, json, database, clock), clock)
    }

    @After
    fun tearDown() = runBlocking {
        if (::database.isInitialized) database.close()
        if (::server.isInitialized) runCatching { server.shutdown() }
        if (::scope.isInitialized) scope.cancel()
    }

    @Test
    fun firstSyncPushesTheOutboxPullsEverythingAndInstallsPacks() = runBlocking {
        queue(Operations.savePlace("belem-tower"))

        assertEquals(SyncResult.Success, engine.sync())

        assertEquals(0, database.pendingOperationDao().count())
        assertEquals(listOf("SAVE_PLACE"), fake.pushedTypes)
        // The pull (recorded): my saved place, my trip and its visited stop.
        assertEquals("belem-tower", database.savedPlaceDao().getAll().single().placeId)
        val trip = database.itineraryDao().getAllItineraries().single()
        assertEquals("Lisbon weekend", trip.title)
        val stop = database.itineraryDao().getStops(trip.id).single()
        assertEquals("V", stop.sortKey)
        assertTrue(stop.isVisited)
        assertNotNull(stop.visitedAt)
        // The packs: Lisbon installed from the real pack file.
        val lisbon = database.cityDao().getAllIds()
        assertEquals(listOf("lisbon"), lisbon)
        assertEquals(fake.lisbonPlaceCount, database.placeDao().observeAllPlaces().first().size)
        assertEquals(fake.lisbonSha, database.cityPackDao().getAll().single().sha256)
        assertEquals(fake.etag, database.syncStateDao().get()?.manifestEtag)
        assertNull(database.syncStateDao().get()?.lastError)
    }

    @Test
    fun theSecondSyncUsesTheCursorAndTheManifestEtag() = runBlocking {
        engine.sync()
        fake.requests.clear()

        assertEquals(SyncResult.Success, engine.sync())

        val pull = fake.requests.first { it.path!!.startsWith("/api/v1/me/sync/pull") }
        assertTrue(pull.path!!.contains("cursor="))
        val manifest = fake.requests.first { it.path == "/api/v1/packs/manifest" }
        assertEquals(fake.etag, manifest.getHeader("If-None-Match"))
        assertTrue(fake.requests.none { it.path!!.startsWith("/static/packs/") }) // 304: nothing downloaded
    }

    @Test
    fun aRejectedOperationIsDroppedAndTheServerCopyReplacesOurs() = runBlocking {
        // Locally: a stop the server will refuse (already in the trip on another phone).
        val trip = ItineraryEntity("da65af50-0889-4b5d-b89b-bf36b7a4ec30", "Lisbon weekend", "lisbon", 1L)
        database.itineraryDao().upsertItinerary(trip)
        val ghost = stopEntity(trip.id, "ghost-stop")
        database.itineraryDao().upsertStop(ghost)
        queue(Operations.addStop(ghost.id, trip.id, "belem-tower", "W"))
        fake.rejectTypes += "ADD_STOP"

        assertEquals(SyncResult.Success, engine.sync())

        assertEquals(0, database.pendingOperationDao().count())
        assertNull(database.itineraryDao().getStop("ghost-stop")) // the server's copy won
        assertEquals("Belém Tower is already in this trip.", database.syncStateDao().get()?.lastError)
        assertTrue(fake.requests.any { it.isPullFromStart() }) // pulled from the start
    }

    /**
     * The traveller renames the trip WHILE a sync is pulling (the edit lands
     * between the push and the pull): the server's older title must not
     * overwrite it. A deletion, though, always applies.
     */
    @Test
    fun aRowStillInTheOutboxIsNotOverwrittenButDeletionsApply() = runBlocking {
        engine.sync() // trip "Lisbon weekend" arrives
        val tripId = database.itineraryDao().getAllItineraries().single().id

        fake.pullDelta = "sync_pull_delta_rename.json" // the server: "Lisbon long weekend"
        fake.onPull = {
            runBlocking {
                database.itineraryDao().rename(tripId, "My title")
                database.pendingOperationDao().insert(pending(Operations.renameTrip(tripId, "My title")))
            }
        }
        assertEquals(SyncResult.Success, engine.sync())
        assertEquals("My title", database.itineraryDao().getItinerary(tripId)?.title) // ours is newer
        assertEquals(1, database.pendingOperationDao().count()) // and goes with the next push

        fake.pullDelta = "sync_pull_delta_deleted.json" // the owner deleted the trip
        fake.onPull = {
            runBlocking { database.pendingOperationDao().insert(pending(Operations.renameTrip(tripId, "Again"))) }
        }
        assertEquals(SyncResult.Success, engine.sync())
        assertNull(database.itineraryDao().getItinerary(tripId)) // gone, whatever we did meanwhile
        assertTrue(database.itineraryDao().getStops(tripId).isEmpty())
    }

    @Test
    fun aCursorTheServerDoesntKnowStartsOver() = runBlocking {
        engine.sync()
        fake.resetCursor = true

        assertEquals(SyncResult.Success, engine.sync())

        assertTrue(fake.requests.any { it.isPullFromStart() })
    }

    @Test
    fun aPackWithTheWrongBytesIsNotInstalled() = runBlocking {
        fake.corruptPack = true

        val result = engine.sync()

        assertTrue(result is SyncResult.Retry)
        assertTrue(database.cityDao().getAllIds().isEmpty())
        assertNull(database.syncStateDao().get()?.manifestEtag) // so the next sync tries again
    }

    @Test
    fun offlineKeepsTheOutbox() = runBlocking {
        queue(Operations.savePlace("belem-tower"))
        server.shutdown()

        val result = engine.sync()

        assertTrue(result is SyncResult.Retry)
        assertEquals(1, database.pendingOperationDao().count())
    }

    /** 7B: a trip someone shared with me: its dates, days, notes and members arrive with the pull. */
    @Test
    fun aSharedTripArrivesWithDatesDaysNotesAndMembers() = runBlocking {
        fake.firstPull = "sync_pull_shared.json"

        assertEquals(SyncResult.Success, engine.sync())

        val trip = database.itineraryDao().getAllItineraries().single()
        assertEquals("EDITOR", trip.role)
        assertEquals("2027-05-12", trip.startDate)
        assertEquals("2027-05-13", trip.endDate)
        val stops = database.itineraryDao().getStops(trip.id)
        assertTrue(stops.any { it.dayIndex == 1 })
        assertTrue(stops.any { it.note == "Book tickets online" })
        val members = database.tripMemberDao().observeMembers(trip.id).first()
        assertEquals(listOf("Sara Owner", "Ali Friend"), members.map { it.name }) // the owner first
    }

    @Test
    fun signedOutDoesNothing() = runBlocking {
        tokens.state.value = SessionState.LoggedOut
        assertEquals(SyncResult.NotLoggedIn, engine.sync())
        assertTrue(fake.requests.isEmpty())
    }

    // ------------------------------------------------------------------ helpers

    private suspend fun queue(operation: Operations.Operation) = database.pendingOperationDao().insert(pending(operation))

    private fun pending(operation: Operations.Operation) =
        PendingOperationEntity(opId = operation.opId, type = operation.type, entityId = operation.entityId, payload = operation.json.toString(), createdAt = 1L)

    private fun stopEntity(tripId: String, id: String) = ItineraryStopEntity(
        id = id, itineraryId = tripId, placeId = "belem-tower", cityId = "lisbon", name = "Belém Tower",
        description = "d", category = "LANDMARK", imageUrl = "i", rating = 4.6, latitude = 0.0, longitude = 0.0,
        sortKey = "W", isVisited = false, visitedAt = null, addedAt = 1L,
    )

    private fun gzip(text: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(out).use { it.write(text.toByteArray()) }
        return out.toByteArray()
    }

    private fun RecordedRequest.isPullFromStart() = path!!.startsWith("/api/v1/me/sync/pull") && !path!!.contains("cursor=")

    /** The fixtures are assets of the TEST apk: the instrumentation's own context, not the app's. */
    private fun asset(name: String): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets.open("contract/$name").use { it.readBytes() }

    private class FakeTokenStore : TokenStore {
        val state = MutableStateFlow<SessionState>(SessionState.LoggedIn(AuthTokens("access", "refresh")))
        override val session: StateFlow<SessionState> = state
        override fun currentTokensBlocking(): AuthTokens? = (state.value as? SessionState.LoggedIn)?.tokens
        override suspend fun save(tokens: AuthTokens) { state.value = SessionState.LoggedIn(tokens) }
        override suspend fun clear() { state.value = SessionState.LoggedOut }
    }

    /**
     * The fake API. Answers the PUSH for the operations it receives (APPLIED,
     * or REJECTED for the types in rejectTypes), the PULL from the recorded
     * fixtures, and the PACKS with a manifest of Lisbon only (the recorded
     * pack file) plus 304s for its ETag.
     */
    private inner class FakeServer : Dispatcher() {
        val requests = mutableListOf<RecordedRequest>()
        val pushedTypes = mutableListOf<String>()
        val rejectTypes = mutableSetOf<String>()
        var onPull: (() -> Unit)? = null
        var pullDelta = "sync_pull_empty.json"
        var firstPull = "sync_pull_first.json"
        var resetCursor = false
        var corruptPack = false
        val etag = "\"m-test\""
        private val manifest: JsonObject
        val lisbonSha: String
        val lisbonPlaceCount: Int

        init {
            val full = json.parseToJsonElement(asset("packs_manifest.json").toString(Charsets.UTF_8)).jsonObject
            val lisbon = full.getValue("packs").jsonArray.first { it.jsonObject.getValue("cityId").jsonPrimitive.content == "lisbon" }.jsonObject
            lisbonSha = lisbon.getValue("sha256").jsonPrimitive.content
            lisbonPlaceCount = lisbon.getValue("placeCount").jsonPrimitive.content.toInt()
            manifest = buildJsonObject {
                put("format", 2)
                put("packs", JsonArray(listOf(lisbon)))
            }
        }

        override fun dispatch(request: RecordedRequest): MockResponse {
            android.util.Log.i("SyncEngineTest", "-> ${request.method} ${request.path}")
            return try {
                answer(request).also { android.util.Log.i("SyncEngineTest", "<- ${it.status}") }
            } catch (error: Throwable) {
                android.util.Log.e("SyncEngineTest", "dispatcher failed", error)
                MockResponse().setResponseCode(500)
            }
        }

        private fun answer(request: RecordedRequest): MockResponse {
            synchronized(requests) { requests += request }
            val path = request.path.orEmpty()
            return when {
                path == "/api/v1/me/sync/push" -> push(request)
                path.startsWith("/api/v1/me/sync/pull") -> pull(path)
                path == "/api/v1/packs/manifest" ->
                    if (request.getHeader("If-None-Match") == etag) MockResponse().setResponseCode(304)
                    else jsonResponse(manifest.toString()).setHeader("ETag", etag)
                path.startsWith("/static/packs/lisbon.") -> {
                    // Corrupt = a valid gzip of OTHER bytes (a stale proxy, a wrong file): the hash catches it.
                    val bytes = if (corruptPack) gzip("{\"format\": 2}") else asset("pack_lisbon.json.gz.bin")
                    MockResponse().setBody(Buffer().write(bytes)).setHeader("Content-Type", "application/gzip")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        private fun push(request: RecordedRequest): MockResponse {
            val body = json.parseToJsonElement(request.body.readUtf8()).jsonObject
            val results = buildJsonArray {
                for (operation in body.getValue("operations").jsonArray) {
                    val type = operation.jsonObject.getValue("type").jsonPrimitive.content
                    pushedTypes += type
                    add(
                        buildJsonObject {
                            put("opId", operation.jsonObject.getValue("opId").jsonPrimitive.content)
                            if (type in rejectTypes) {
                                put("status", "REJECTED")
                                put("reason", "DUPLICATE_PLACE")
                                put("message", "Belém Tower is already in this trip.")
                            } else {
                                put("status", "APPLIED")
                            }
                        },
                    )
                }
            }
            return jsonResponse(buildJsonObject { put("results", results) }.toString())
        }

        private fun pull(path: String): MockResponse {
            onPull?.invoke()
            if (!path.contains("cursor=")) return jsonResponse(asset(firstPull).toString(Charsets.UTF_8))
            if (resetCursor) {
                resetCursor = false
                return jsonResponse(asset("error_sync_reset.json").toString(Charsets.UTF_8)).setResponseCode(409)
            }
            return jsonResponse(asset(pullDelta).toString(Charsets.UTF_8))
        }

        private fun jsonResponse(body: String) = MockResponse().setBody(body).setHeader("Content-Type", "application/json")
    }
}
