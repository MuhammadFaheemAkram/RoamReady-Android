package co.bitfuse.roamready.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 7A: an app updated from v1 keeps its trips and saved places, and they
 * are QUEUED for the server (the first sign-in uploads them).
 *
 * MigrationTestHelper builds a real v1 database from app/schemas/.../1.json,
 * runs MIGRATION_1_2, and checks the result against 2.json (the schema Room
 * expects): a wrong column type or a missing index fails here, not on a
 * traveller's phone.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RoamReadyDatabase::class.java,
    )

    @Test
    fun v1TripsAndSavedPlacesSurviveAndAreQueued() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL(
                "INSERT INTO cities (id, name, country, description, imageUrl, travelTips, lastUpdated) " +
                    "VALUES ('lisbon', 'Lisbon', 'Portugal', 'd', 'i', '', 1000)",
            )
            for ((index, id) in listOf("belem-tower", "gulbenkian", "time-out-market").withIndex()) {
                execSQL(
                    "INSERT INTO saved_places (placeId, cityId, name, description, category, imageUrl, rating, savedAt) " +
                        "VALUES ('$id', 'lisbon', '$id', 'd', 'LANDMARK', 'i', 4.5, ${1000 + index})",
                )
            }
            execSQL("INSERT INTO itineraries (id, title, cityId, createdAt) VALUES ('trip-1b4e28ba-2fa1-11d2-883f-0016d3cca427', 'Lisbon weekend', 'lisbon', 2000)")
            // Positions 0, 1, 2 (inserted out of order on purpose), one visited.
            val stops = listOf("gulbenkian" to 1, "belem-tower" to 0, "time-out-market" to 2)
            for ((placeId, position) in stops) {
                execSQL(
                    "INSERT INTO itinerary_places (itineraryId, placeId, cityId, name, description, category, imageUrl, rating, position, isVisited, addedAt) " +
                        "VALUES ('trip-1b4e28ba-2fa1-11d2-883f-0016d3cca427', '$placeId', 'lisbon', '$placeId', 'd', 'LANDMARK', 'i', 4.5, $position, ${if (placeId == "belem-tower") 1 else 0}, 3000)",
                )
            }
            close()
        }

        val db = helper.runMigrationsAndValidate(DB_NAME, 2, true, MIGRATION_1_2)

        // The trip: same trip, plain UUID id, mine.
        db.query("SELECT id, title, role FROM itineraries").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("1b4e28ba-2fa1-11d2-883f-0016d3cca427", cursor.getString(0))
            assertEquals("Lisbon weekend", cursor.getString(1))
            assertEquals("OWNER", cursor.getString(2))
        }

        // The stops: their own ids, positions 0, 1, 2 became keys V, W, X (same order).
        val stops = mutableListOf<Triple<String, String, Int>>()
        db.query("SELECT placeId, sortKey, isVisited FROM itinerary_stops ORDER BY sortKey, id").use { cursor ->
            while (cursor.moveToNext()) stops += Triple(cursor.getString(0), cursor.getString(1), cursor.getInt(2))
        }
        assertEquals(
            listOf(Triple("belem-tower", "V", 1), Triple("gulbenkian", "W", 0), Triple("time-out-market", "X", 0)),
            stops,
        )

        // The outbox: saves (oldest first), the trip, its stops in order, the visit.
        val types = mutableListOf<String>()
        val payloads = mutableListOf<JSONObject>()
        db.query("SELECT type, payload FROM pending_operations ORDER BY seq").use { cursor ->
            while (cursor.moveToNext()) {
                types += cursor.getString(0)
                payloads += JSONObject(cursor.getString(1))
            }
        }
        assertEquals(
            listOf("SAVE_PLACE", "SAVE_PLACE", "SAVE_PLACE", "CREATE_TRIP", "ADD_STOP", "SET_STOP_VISITED", "ADD_STOP", "ADD_STOP"),
            types,
        )
        assertEquals("belem-tower", payloads[0].getString("placeId"))
        assertEquals("1b4e28ba-2fa1-11d2-883f-0016d3cca427", payloads[3].getString("tripId"))
        assertEquals("V", payloads[4].getString("sortKey"))
        assertEquals(payloads[4].getString("stopId"), payloads[5].getString("stopId"))
        assertTrue(payloads[5].getBoolean("visited"))

        // v1's table is gone.
        db.query("SELECT name FROM sqlite_master WHERE name = 'itinerary_places'").use { cursor ->
            assertFalse(cursor.moveToFirst())
        }
        db.close()
    }

    @Test
    fun anEmptyV1DatabaseMigratesToAnEmptyOutbox() {
        helper.createDatabase(DB_NAME, 1).close()
        val db = helper.runMigrationsAndValidate(DB_NAME, 2, true, MIGRATION_1_2)
        db.query("SELECT COUNT(*) FROM pending_operations").use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
        db.close()
    }

    /**
     * 7B: v2 -> v3 adds dates, days, notes and members, and RESETS THE PULL
     * CURSOR (7A's pulls skipped those fields and moved past them).
     */
    @Test
    fun v2GetsPlanningColumnsAndPullsFromTheStartAgain() {
        helper.createDatabase(DB_NAME, 2).apply {
            execSQL("INSERT INTO itineraries (id, title, cityId, createdAt, role) VALUES ('t1', 'Lisbon', 'lisbon', 1, 'OWNER')")
            execSQL(
                "INSERT INTO itinerary_stops (id, itineraryId, placeId, cityId, name, description, category, imageUrl, rating, " +
                    "latitude, longitude, sortKey, isVisited, visitedAt, addedAt) VALUES ('s1', 't1', 'belem-tower', 'lisbon', " +
                    "'Belém', 'd', 'LANDMARK', 'i', 4.6, 38.69, -9.21, 'V', 0, NULL, 1)",
            )
            execSQL("INSERT INTO sync_state (id, pullCursor, manifestEtag) VALUES (1, '683798.0', '\"m-1\"')")
            execSQL(
                "INSERT INTO pending_operations (opId, type, entityId, payload, createdAt) VALUES ('op1', 'RENAME_TRIP', 't1', '{}', 1)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(DB_NAME, 3, true, MIGRATION_2_3)

        db.query("SELECT pullCursor, manifestEtag FROM sync_state").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0)) // the next sync pulls everything
            assertEquals("\"m-1\"", cursor.getString(1)) // the catalog is fine: no re-download
        }
        db.query("SELECT startDate, dayIndex, note FROM itineraries JOIN itinerary_stops ON itineraryId = itineraries.id").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0) && cursor.isNull(1) && cursor.isNull(2))
        }
        db.query("SELECT COUNT(*) FROM pending_operations").use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0)) // unsent changes are kept
        }
        db.close()
    }

    /** A phone that skipped 7A: v1 -> v2 -> v3 in one go. */
    @Test
    fun v1GoesStraightToV3() {
        helper.createDatabase(DB_NAME, 1).apply {
            execSQL("INSERT INTO itineraries (id, title, cityId, createdAt) VALUES ('trip-1b4e28ba-2fa1-11d2-883f-0016d3cca427', 'Old trip', 'lisbon', 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB_NAME, 3, true, MIGRATION_1_2, MIGRATION_2_3)
        db.query("SELECT COUNT(*) FROM pending_operations WHERE type = 'CREATE_TRIP'").use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
        }
        db.close()
    }

    private companion object {
        const val DB_NAME = "migration-test.db"
    }
}
