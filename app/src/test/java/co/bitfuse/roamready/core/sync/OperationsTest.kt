package co.bitfuse.roamready.core.sync

import co.bitfuse.roamready.core.testing.Contract
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OperationsTest {

    /** Every operation has exactly the fields the server accepted in the recorded push. */
    @Test
    fun `the same field names as the operations the server accepted`() {
        val recorded = Contract.json.parseToJsonElement(Contract.text("sync_push_request.json"))
            .jsonObject.getValue("operations").jsonArray.map { it.jsonObject }
        fun fieldsOf(type: String): Set<String> = recorded.first { it.getValue("type").jsonPrimitive.content == type }.keys

        assertEquals(fieldsOf("SAVE_PLACE"), Operations.savePlace("belem-tower").json.keys)
        assertEquals(fieldsOf("CREATE_TRIP"), Operations.createTrip("t", "lisbon", "Lisbon").json.keys)
        assertEquals(fieldsOf("ADD_STOP"), Operations.addStop("s", "t", "belem-tower", "V").json.keys)
        assertEquals(fieldsOf("SET_STOP_VISITED"), Operations.setStopVisited("s", true, 1_764_766_800_000).json.keys)
    }

    @Test
    fun `each operation gets its own opId, and the entity it is about`() {
        val first = Operations.renameTrip("trip-1", "A")
        val second = Operations.renameTrip("trip-1", "A")
        assertNotEquals(first.opId, second.opId) // a retry resends the SAME stored JSON, never a new one
        assertEquals(first.opId, first.json.getValue("opId").jsonPrimitive.content)
        assertEquals("RENAME_TRIP", first.json.getValue("type").jsonPrimitive.content)
        assertEquals("trip-1", first.entityId)
        assertEquals("stop-9", Operations.moveStop("stop-9", "VV").entityId)
    }

    @Test
    fun `visited carries the time it was ticked, unticked carries none`() {
        val ticked = Operations.setStopVisited("s", visited = true, visitedAt = 0L).json
        assertEquals("1970-01-01T00:00:00Z", ticked.getValue("visitedAt").jsonPrimitive.content)
        val unticked: JsonObject = Operations.setStopVisited("s", visited = false, visitedAt = null).json
        assertFalse(unticked.getValue("visited").jsonPrimitive.boolean)
        assertFalse("visitedAt" in unticked)
    }

    @Test
    fun `titles are trimmed to the API's 80 characters`() {
        assertEquals("Lisbon", Operations.cleanTitle("  Lisbon  "))
        assertEquals(80, Operations.cleanTitle("x".repeat(200)).length)
    }

    /** 7B: the planning operations, field for field as the server accepted them. */
    @Test
    fun `planning operations have the fields the server accepted`() {
        val recorded = Contract.json.parseToJsonElement(Contract.text("sync_push_planning_request.json"))
            .jsonObject.getValue("operations").jsonArray.map { it.jsonObject }
        fun fieldsOf(type: String): Set<String> = recorded.first { it.getValue("type").jsonPrimitive.content == type }.keys

        assertEquals(fieldsOf("SET_TRIP_DATES"), Operations.setTripDates("t", "2027-05-12", "2027-05-13").json.keys)
        assertEquals(fieldsOf("SET_STOP_DAY"), Operations.setStopDay("s", 1).json.keys)
        assertEquals(fieldsOf("SET_STOP_NOTE"), Operations.setStopNote("s", "Book").json.keys)
    }

    @Test
    fun `removing dates, a day or a note sends an explicit null`() {
        val dates = Operations.setTripDates("t", null, null).json
        assertEquals(kotlinx.serialization.json.JsonNull, dates.getValue("startDate"))
        assertEquals(kotlinx.serialization.json.JsonNull, dates.getValue("endDate"))
        assertEquals(kotlinx.serialization.json.JsonNull, Operations.setStopDay("s", null).json.getValue("dayIndex"))
        assertEquals(kotlinx.serialization.json.JsonNull, Operations.setStopNote("s", null).json.getValue("note"))
    }

    /** The server's proposals (recorded /optimize answer) become operations with a fresh opId. */
    @Test
    fun `a proposal becomes an operation of ours`() {
        val proposals = Contract.json.parseToJsonElement(Contract.text("optimize.json"))
            .jsonObject.getValue("operations").jsonArray.map { it.jsonObject }
        val proposal = proposals.first()
        val operation = Operations.fromProposal(proposal)
        assertEquals("MOVE_STOP", operation.type)
        assertEquals(proposal.getValue("stopId").jsonPrimitive.content, operation.entityId)
        assertEquals(operation.opId, operation.json.getValue("opId").jsonPrimitive.content)
        assertEquals(proposal.getValue("sortKey"), operation.json.getValue("sortKey"))
    }
}
