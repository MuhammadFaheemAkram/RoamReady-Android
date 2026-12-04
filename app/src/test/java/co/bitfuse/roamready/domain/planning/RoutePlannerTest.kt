package co.bitfuse.roamready.domain.planning

import co.bitfuse.roamready.core.testing.Contract
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutePlannerTest {

    /**
     * The phone's route must be the SERVER's route, to the metre: the
     * recorded GET /me/trips/{id}/route of a real 3-stop Lisbon trip.
     */
    @Test
    fun `the same legs and totals as the server`() {
        val route = Contract.json.parseToJsonElement(Contract.text("route.json")).jsonObject
        val points = route.getValue("stops").jsonArray.map {
            val stop = it.jsonObject
            RoutePoint(stop.getValue("stopId").jsonPrimitive.content, stop.getValue("latitude").jsonPrimitive.double, stop.getValue("longitude").jsonPrimitive.double)
        }
        val mine = RoutePlanner.route(points)

        val serverLegs = route.getValue("legs").jsonArray.map { it.jsonObject }
        assertEquals(serverLegs.size, mine.legs.size)
        for ((server, leg) in serverLegs.zip(mine.legs)) {
            assertEquals(server.getValue("fromStopId").jsonPrimitive.content, leg.fromId)
            assertEquals(server.getValue("distanceM").jsonPrimitive.int, leg.totals.distanceM)
            assertEquals(server.getValue("walkingM").jsonPrimitive.int, leg.totals.walkingM)
            assertEquals(server.getValue("walkingMinutes").jsonPrimitive.int, leg.totals.walkingMinutes)
        }
        val totals = route.getValue("totals").jsonObject
        assertEquals(totals.getValue("distanceM").jsonPrimitive.int, mine.totals.distanceM)
        assertEquals(totals.getValue("walkingM").jsonPrimitive.int, mine.totals.walkingM)
        assertEquals(totals.getValue("walkingMinutes").jsonPrimitive.int, mine.totals.walkingMinutes)
    }

    @Test
    fun `no stop or one stop is no walk`() {
        assertEquals(RouteTotals(0, 0, 0), RoutePlanner.route(emptyList()).totals)
        assertEquals(RouteTotals(0, 0, 0), RoutePlanner.route(listOf(RoutePoint("a", 38.7, -9.1))).totals)
    }

    @Test
    fun `minutes come from the total, rounded up`() {
        // Ten 30-m hops north (~0.00027 degrees each) are a ~390 m walk: 5 minutes, not 10.
        val points = (0..10).map { RoutePoint("s$it", 38.7 + it * 0.00027, -9.1) }
        val route = RoutePlanner.route(points)
        assertEquals(5, route.totals.walkingMinutes)
        assertEquals(10, route.legs.sumOf { it.totals.walkingMinutes })
    }
}
