package co.bitfuse.roamready.domain.planning

import java.util.Locale

/**
 * "Open in Maps" (7B): a Google Maps URL for walking directions through the
 * stops in order. A URL, not the Maps SDK: no API key, no map in the app,
 * and it opens the Maps app when installed (the browser otherwise).
 *
 *   https://www.google.com/maps/dir/?api=1&origin=38.6916,-9.216
 *       &destination=38.7069,-9.1459&waypoints=38.7375,-9.1545&travelmode=walking
 *
 * Google Maps takes at most 9 waypoints between origin and destination:
 * a longer day is cut there, and the screen still lists every stop.
 */
object MapsLinks {
    const val MAX_WAYPOINTS = 9

    fun walkingDirections(points: List<Pair<Double, Double>>): String? {
        if (points.isEmpty()) return null
        if (points.size == 1) {
            return "https://www.google.com/maps/search/?api=1&query=${format(points[0])}"
        }
        val origin = points.first()
        val destination = points.last()
        val middle = points.subList(1, points.size - 1).take(MAX_WAYPOINTS)
        val url = StringBuilder("https://www.google.com/maps/dir/?api=1")
        url.append("&origin=").append(format(origin))
        url.append("&destination=").append(format(destination))
        if (middle.isNotEmpty()) {
            url.append("&waypoints=").append(middle.joinToString("%7C") { format(it) }) // "|", encoded
        }
        url.append("&travelmode=walking")
        return url.toString()
    }

    private fun format(point: Pair<Double, Double>) =
        String.format(Locale.US, "%.6f,%.6f", point.first, point.second)
}
