package co.bitfuse.roamready.domain.planning

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripDaysTest {

    /** 12-13 May in Lisbon (UTC+1 in May). 23:30 UTC on the 11th is already the 12th in Lisbon. */
    @Test
    fun `days are counted in the city's clock, not UTC's`() {
        val timing = TripDays.timing("2027-05-12", "2027-05-13", "Europe/Lisbon", Instant.parse("2027-05-11T23:30:00Z"))
        assertEquals(TripStatus.ONGOING, timing.status)
        assertEquals(1, timing.currentDay)
        assertEquals(2, timing.dayCount)

        // The same instant in Tokyo's trip... and in a city where it's still the 11th.
        val newYork = TripDays.timing("2027-05-12", "2027-05-13", "America/New_York", Instant.parse("2027-05-11T23:30:00Z"))
        assertEquals(TripStatus.UPCOMING, newYork.status)
        assertEquals(1, newYork.daysUntilStart) // tomorrow, in New York
    }

    @Test
    fun `upcoming, finished, no dates`() {
        val now = Instant.parse("2027-05-01T12:00:00Z")
        assertEquals(11, TripDays.timing("2027-05-12", "2027-05-13", "Europe/Lisbon", now).daysUntilStart)
        assertEquals(TripStatus.FINISHED, TripDays.timing("2027-04-01", "2027-04-03", "Europe/Lisbon", now).status)
        val none = TripDays.timing(null, null, "Europe/Lisbon", now)
        assertEquals(TripStatus.NO_DATES, none.status)
        assertNull(none.dayCount)
    }

    @Test
    fun `both ends count, and day 2 is the next date`() {
        assertEquals(3, TripDays.dayCount(java.time.LocalDate.parse("2027-05-12"), java.time.LocalDate.parse("2027-05-14")))
        assertEquals("2027-05-13", TripDays.dateOfDay("2027-05-12", 2).toString())
    }

    @Test
    fun `an unknown time zone falls back to UTC instead of crashing`() {
        val timing = TripDays.timing("2027-05-12", "2027-05-13", "Mars/Olympus", Instant.parse("2027-05-12T12:00:00Z"))
        assertEquals(TripStatus.ONGOING, timing.status)
    }

    @Test
    fun `distances in the account's unit`() {
        assertEquals("850 m", Distances.format(850, "KM"))
        assertEquals("4.2 km", Distances.format(4_180, "KM"))
        assertEquals("2.6 mi", Distances.format(4_180, "MI"))
        assertTrue(Distances.format(50, "MI").endsWith("ft"))
    }

    @Test
    fun `open in maps walks through the stops in order`() {
        val url = MapsLinks.walkingDirections(listOf(38.6916 to -9.216, 38.7375 to -9.1545, 38.7069 to -9.1459))!!
        assertTrue(url.startsWith("https://www.google.com/maps/dir/?api=1&origin=38.691600,-9.216000"))
        assertTrue(url.contains("&destination=38.706900,-9.145900"))
        assertTrue(url.contains("&waypoints=38.737500,-9.154500"))
        assertTrue(url.endsWith("&travelmode=walking"))
        assertTrue(MapsLinks.walkingDirections(listOf(1.0 to 2.0))!!.contains("/maps/search/"))
        assertNull(MapsLinks.walkingDirections(emptyList()))
        // At most 9 waypoints between origin and destination.
        val many = MapsLinks.walkingDirections((0..14).map { it.toDouble() to 0.0 })!!
        assertEquals(9, many.substringAfter("waypoints=").substringBefore("&").split("%7C").size)
    }
}
