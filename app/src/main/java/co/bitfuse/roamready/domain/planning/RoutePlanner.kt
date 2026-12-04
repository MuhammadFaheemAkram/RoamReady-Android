package co.bitfuse.roamready.domain.planning

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A point of a route: a stop, by id, where it is. */
data class RoutePoint(val id: String, val latitude: Double, val longitude: Double)

data class RouteTotals(val distanceM: Int, val walkingM: Int, val walkingMinutes: Int)

data class RouteLeg(val fromId: String, val toId: String, val totals: RouteTotals)

data class Route(val legs: List<RouteLeg>, val totals: RouteTotals)

/**
 * THE ROUTE OF A TRIP (7B), computed ON THE PHONE: the same formulas as the
 * API's app/domain/route_planning.py, so it works on a plane and agrees with
 * GET /me/trips/{id}/route to the metre (RoutePlannerTest checks a recorded answer).
 *
 *   distance   the straight line between consecutive stops (haversine, on a
 *              sphere of 6,371,008.8 m)
 *   walking    x 1.3: streets don't go in straight lines (an ESTIMATE, shown as "~")
 *   minutes    at 80 m a minute (4.8 km/h), rounded UP, from the TOTAL walk
 *              (ten 30-m legs are a 5-minute walk, not "10 min")
 *
 * The OPTIMIZER stays on the server (POST /optimize): exact up to 8 stops,
 * heuristics above, and the same answer for every member of the trip.
 */
object RoutePlanner {
    const val EARTH_RADIUS_M = 6_371_008.8
    const val DETOUR_FACTOR = 1.3
    const val WALKING_M_PER_MINUTE = 80.0

    fun route(points: List<RoutePoint>): Route {
        val legs = mutableListOf<RouteLeg>()
        var straightTotal = 0.0
        for (index in 0 until points.size - 1) {
            val here = points[index]
            val there = points[index + 1]
            val straight = haversineM(here.latitude, here.longitude, there.latitude, there.longitude)
            straightTotal += straight
            legs += RouteLeg(here.id, there.id, totals(straight))
        }
        return Route(legs, totals(straightTotal))
    }

    /** Metres between two points (degrees). A line-by-line port of the server's haversine_m. */
    fun haversineM(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaPhi = Math.toRadians(lat2 - lat1)
        val deltaLambda = Math.toRadians(lng2 - lng1)
        var a = sin(deltaPhi / 2) * sin(deltaPhi / 2) + cos(phi1) * cos(phi2) * sin(deltaLambda / 2) * sin(deltaLambda / 2)
        a = min(1.0, a) // rounding can push it a hair above 1 for opposite points
        return EARTH_RADIUS_M * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    private fun totals(straightM: Double): RouteTotals {
        val walking = straightM * DETOUR_FACTOR
        val minutes = if (walking <= 0) 0 else ceil(walking / WALKING_M_PER_MINUTE).toInt()
        return RouteTotals(metres(straightM), metres(walking), minutes)
    }

    /**
     * Python's round(): HALF TO EVEN (2.5 -> 2, 3.5 -> 4). Kotlin's
     * roundToInt() rounds half up, and would sometimes be 1 m off the server.
     */
    private fun metres(value: Double): Int = Math.rint(value).toInt()
}
