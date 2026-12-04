package co.bitfuse.roamready.domain.planning

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class TripStatus { NO_DATES, UPCOMING, ONGOING, FINISHED }

data class TripTiming(
    val status: TripStatus,
    /** How many days (null without dates). */
    val dayCount: Int?,
    /** Today's day of the trip IN THE CITY (1 = the first), when ONGOING. */
    val currentDay: Int?,
    /** Days from today (in the city) to the first day, when UPCOMING: 1 = tomorrow. */
    val daysUntilStart: Int? = null,
)

/**
 * "Day 2 of 3", "Starts in 5 days", "Finished" (7B), computed on the phone
 * with the server's rules (app/domain/trip_days.py).
 *
 * WHY THE CITY'S CLOCK: a trip's dates are calendar days IN THE CITY ("12 to
 * 13 May in Lisbon"). At 01:00 on 12 May in Lisbon it is 05:00 in Karachi:
 * the trip has started for a traveller in Karachi too. The phone's own zone
 * would get the first and last day wrong.
 *
 * Not synced on purpose (the server says so too): it changes at midnight in
 * the city with no edit at all, so a synced copy would go stale.
 */
object TripDays {
    fun timing(startDate: String?, endDate: String?, cityTimeZone: String, now: Instant): TripTiming {
        val start = startDate?.let(LocalDate::parse)
        val end = endDate?.let(LocalDate::parse)
        if (start == null || end == null) return TripTiming(TripStatus.NO_DATES, null, null)
        val today = now.atZone(zoneOrUtc(cityTimeZone)).toLocalDate()
        val days = dayCount(start, end)
        return when {
            today < start -> TripTiming(TripStatus.UPCOMING, days, null, ChronoUnit.DAYS.between(today, start).toInt())
            today > end -> TripTiming(TripStatus.FINISHED, days, null)
            else -> TripTiming(TripStatus.ONGOING, days, ChronoUnit.DAYS.between(start, today).toInt() + 1)
        }
    }

    /** 12 to 14 May -> 3 days (both ends count). */
    fun dayCount(start: LocalDate, end: LocalDate): Int = ChronoUnit.DAYS.between(start, end).toInt() + 1

    /** Day 2 of a trip starting 12 May -> 13 May. */
    fun dateOfDay(startDate: String, dayIndex: Int): LocalDate = LocalDate.parse(startDate).plusDays((dayIndex - 1).toLong())

    /** The API's limit: a trip is at most 30 days. */
    const val MAX_TRIP_DAYS = 30

    private fun zoneOrUtc(id: String): ZoneId = try {
        ZoneId.of(id)
    } catch (error: Exception) {
        ZoneId.of("UTC") // a zone this phone's tz data doesn't know: close enough
    }
}

/** Distances as the account wants them (settings.distanceUnit; the API always sends metres). */
object Distances {
    fun format(metres: Int, unit: String): String =
        if (unit == "MI") {
            val miles = metres / 1609.344
            if (miles < 0.1) "${(metres * 3.28084).toInt()} ft" else String.format(java.util.Locale.US, "%.1f mi", miles)
        } else {
            if (metres < 1000) "$metres m" else String.format(java.util.Locale.US, "%.1f km", metres / 1000.0)
        }
}
