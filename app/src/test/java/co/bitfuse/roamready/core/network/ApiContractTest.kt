package co.bitfuse.roamready.core.network

import co.bitfuse.roamready.core.network.dto.MeDto
import co.bitfuse.roamready.core.network.dto.PackManifestDto
import co.bitfuse.roamready.core.network.dto.PullResponseDto
import co.bitfuse.roamready.core.network.dto.PushResponseDto
import co.bitfuse.roamready.core.network.dto.SavedPlaceRecordDto
import co.bitfuse.roamready.core.network.dto.StopRecordDto
import co.bitfuse.roamready.core.network.dto.SUPPORTED_PACK_FORMAT
import co.bitfuse.roamready.core.network.dto.TokenResponseDto
import co.bitfuse.roamready.core.network.dto.TripRecordDto
import co.bitfuse.roamready.core.testing.Contract
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/** The app's DTOs read the API's REAL answers (recorded from the dev server). */
class ApiContractTest {
    private val json = Contract.json

    @Test
    fun `login and me`() {
        val tokens = json.decodeFromString(TokenResponseDto.serializer(), Contract.text("auth_login.json"))
        assertEquals("test-access-token", tokens.accessToken)
        val me = json.decodeFromString(MeDto.serializer(), Contract.text("me.json"))
        assertEquals("TRAVELLER", me.role)
    }

    @Test
    fun `the pack manifest is format 2, one entry per city`() {
        val manifest = json.decodeFromString(PackManifestDto.serializer(), Contract.text("packs_manifest.json"))
        assertEquals(SUPPORTED_PACK_FORMAT, manifest.format)
        assertEquals(8, manifest.packs.size)
        assertTrue(manifest.packs.all { it.url.startsWith("/static/packs/${it.cityId}.") && it.sha256.length == 64 })
    }

    @Test
    fun `a push answers one result per operation, rejections with a reason`() {
        val response = json.decodeFromString(PushResponseDto.serializer(), Contract.text("sync_push_response.json"))
        assertEquals(5, response.results.size)
        assertEquals(listOf("APPLIED", "APPLIED", "APPLIED", "APPLIED", "REJECTED"), response.results.map { it.status })
        assertEquals("DUPLICATE_PLACE", response.results.last().reason)
    }

    @Test
    fun `the first pull has my saved place, my trip and its stop`() {
        val pull = json.decodeFromString(PullResponseDto.serializer(), Contract.text("sync_pull_first.json"))
        assertFalse(pull.hasMore)
        val byEntity = pull.changes.associateBy { it.entity }
        val saved = json.decodeFromJsonElement(SavedPlaceRecordDto.serializer(), byEntity.getValue("SAVED_PLACE").record!!)
        assertEquals("belem-tower", saved.placeId)
        val trip = json.decodeFromJsonElement(TripRecordDto.serializer(), byEntity.getValue("TRIP").record!!)
        assertEquals("OWNER", trip.role)
        assertNull(trip.startDate)
        val stop = json.decodeFromJsonElement(StopRecordDto.serializer(), byEntity.getValue("STOP").record!!)
        assertEquals(trip.id, stop.tripId)
        assertEquals("V", stop.sortKey)
        assertTrue(stop.visited)
        assertTrue(IsoTime.toEpochMillis(stop.visitedAt!!) > 0)
        assertTrue("MEMBER" in byEntity) // ignored in 7A, stored from 7B
    }

    @Test
    fun `a deleted trip comes without a record`() {
        val pull = json.decodeFromString(PullResponseDto.serializer(), Contract.text("sync_pull_delta_deleted.json"))
        val change = pull.changes.single()
        assertEquals("TRIP", change.entity)
        assertTrue(change.deleted)
        assertNull(change.record)
    }

    @Test
    fun `errors keep the server's code and message`() {
        val validation = httpError(422, Contract.text("error_validation.json")).toApiException(json)
        assertEquals("VALIDATION_ERROR", validation.code)
        assertTrue(validation.fieldErrors.isNotEmpty())

        val reset = httpError(409, Contract.text("error_sync_reset.json")).toApiException(json)
        assertEquals("SYNC_RESET_REQUIRED", reset.code) // the sync then pulls from the start
    }

    private fun httpError(status: Int, body: String) =
        HttpException(Response.error<Unit>(status, body.toResponseBody("application/json".toMediaType())))

    // ------------------------------------------------------------------ 7B

    @Test
    fun `invites - created, preview, accepted`() {
        val created = json.decodeFromString(co.bitfuse.roamready.core.network.dto.InviteCreatedDto.serializer(), Contract.text("invite_created.json"))
        assertEquals("EDITOR", created.role)
        assertTrue(created.url.startsWith("roamready://invite/"))
        val preview = json.decodeFromString(co.bitfuse.roamready.core.network.dto.InvitePreviewDto.serializer(), Contract.text("invite_preview.json"))
        assertEquals("Sara Owner", preview.invitedBy)
        assertEquals("Lisbon", preview.cityName)
        assertFalse(preview.alreadyMember)
        val accepted = json.decodeFromString(co.bitfuse.roamready.core.network.dto.InviteAcceptedDto.serializer(), Contract.text("invite_accepted.json"))
        assertEquals(preview.tripId, accepted.tripId)
    }

    @Test
    fun `members, a role change, and the activity`() {
        val members = json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(co.bitfuse.roamready.core.network.dto.MemberDto.serializer()), Contract.text("members.json"))
        assertEquals(listOf("OWNER", "EDITOR"), members.map { it.role })
        val changed = json.decodeFromString(co.bitfuse.roamready.core.network.dto.MemberDto.serializer(), Contract.text("member_role_changed.json"))
        assertEquals("VIEWER", changed.role)
        val activity = json.decodeFromString(co.bitfuse.roamready.core.network.dto.ActivityPageDto.serializer(), Contract.text("activity.json"))
        assertEquals("Ali Friend visited Gulbenkian Museum", activity.items.first().text)
    }

    @Test
    fun `a shared trip's pull brings dates, days, notes and members`() {
        val pull = json.decodeFromString(PullResponseDto.serializer(), Contract.text("sync_pull_shared.json"))
        val trip = json.decodeFromJsonElement(TripRecordDto.serializer(), pull.changes.first { it.entity == "TRIP" }.record!!)
        assertEquals("2027-05-12", trip.startDate)
        assertEquals("EDITOR", trip.role)
        val stops = pull.changes.filter { it.entity == "STOP" }.map { json.decodeFromJsonElement(StopRecordDto.serializer(), it.record!!) }
        assertTrue(stops.any { it.dayIndex == 1 })
        assertTrue(stops.any { it.note == "Book tickets online" })
        val member = pull.changes.first { it.entity == "MEMBER" }
        assertEquals("${trip.id}:", member.id.substringBefore(':') + ":")
        json.decodeFromJsonElement(co.bitfuse.roamready.core.network.dto.MemberRecordDto.serializer(), member.record!!)
    }

    @Test
    fun `optimize and split-days propose operations`() {
        val optimize = json.decodeFromString(co.bitfuse.roamready.core.network.dto.OptimizeResponseDto.serializer(), Contract.text("optimize.json"))
        assertTrue(optimize.after.walkingM <= optimize.before.walkingM)
        assertTrue(optimize.operations.all { it.getValue("type").toString().contains("MOVE_STOP") })
        val split = json.decodeFromString(co.bitfuse.roamready.core.network.dto.SplitDaysResponseDto.serializer(), Contract.text("split_days.json"))
        assertEquals(split.dayCount, split.days.size)
        assertTrue(split.operations.isNotEmpty())
    }

    @Test
    fun `nearby, settings and the device registration`() {
        val nearby = json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(co.bitfuse.roamready.core.network.dto.NearbyPlaceDto.serializer()), Contract.text("nearby.json"))
        assertTrue(nearby.zipWithNext().all { (a, b) -> a.distanceM <= b.distanceM }) // nearest first
        val settings = json.decodeFromString(co.bitfuse.roamready.core.network.dto.AccountSettingsDto.serializer(), Contract.text("settings_patched.json"))
        assertEquals("MI", settings.distanceUnit)
        assertTrue(Contract.text("device.json").contains("\"hasPushToken\": true"))
    }

    @Test
    fun `a trip that isn't yours is a 404`() {
        val error = httpError(404, Contract.text("error_not_found.json")).toApiException(json)
        assertEquals(404, error.httpStatus)
    }
}
