package co.bitfuse.roamready.core.network

import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * The API sends every date as ISO-8601 in UTC ("2026-12-02T09:15:30.123456Z"),
 * the rule agreed for RoamReady: the server never sends local times, and each
 * device shows them in ITS OWN time zone. The app stores epoch milliseconds
 * (a time-zone-free instant) and formats them only when drawing.
 *
 * java.time.Instant on minSdk 24 works through core library desugaring
 * (app/build.gradle.kts).
 */
object IsoTime {
    fun toEpochMillis(iso: String): Long =
        try {
            Instant.parse(iso).toEpochMilli()
        } catch (error: DateTimeParseException) {
            0L // never crash a whole list on one odd date
        }

    fun toEpochMillisOrNull(iso: String?): Long? = iso?.let(::toEpochMillis)

    /** 1764752130123 -> "2026-12-03T08:55:30.123Z": what the API expects for occurredAt / updatedAt. */
    fun fromEpochMillis(millis: Long): String = Instant.ofEpochMilli(millis).toString()
}
