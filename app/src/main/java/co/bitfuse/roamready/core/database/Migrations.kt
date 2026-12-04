package co.bitfuse.roamready.core.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import co.bitfuse.roamready.core.sync.Operations
import co.bitfuse.roamready.domain.order.FractionalIndex
import java.util.UUID

/**
 * v1 -> v2 (7A): the app starts talking to the RoamReady API.
 *
 * THE PROMISE: a traveller who updates the app keeps everything they made
 * in v1 (saved places, trips, ticked stops), and it reaches the server the
 * first time they sign in. Nothing is wiped (there is no
 * fallbackToDestructiveMigration: a missing migration must crash in
 * development, not silently delete someone's trips).
 *
 *   cities, places        + coordinates, time zone, version, attribution
 *                           (defaults until the first pack download)
 *   saved_places          + coordinates
 *   itineraries           ids "trip-<uuid>" -> "<uuid>" (the API wants a UUID),
 *                           + role (OWNER: v1 trips are mine)
 *   itinerary_places  ->  itinerary_stops: each stop gets its own UUID, and
 *                           `position` 0, 1, 2 becomes sort keys "V", "W", "X"
 *   NEW pending_operations  the outbox, ALREADY FILLED with v1's data:
 *                           SAVE_PLACE..., CREATE_TRIP, ADD_STOP..., SET_STOP_VISITED...
 *   NEW sync_state, city_packs
 *
 * The CREATE TABLE statements are copied from app/schemas/.../2.json (what
 * Room generated for the entities): Room checks the migrated database against
 * that schema at start-up, and MigrationTest checks it on a device.
 *
 * Android analogy: the same Migration(1, 2) you'd write for any Room upgrade;
 * the new part is that it also queues work for the server.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val now = System.currentTimeMillis()

        // ---------------------------------------------------- the catalog: new columns
        db.execSQL("ALTER TABLE `cities` ADD COLUMN `latitude` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `cities` ADD COLUMN `longitude` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `cities` ADD COLUMN `timeZone` TEXT NOT NULL DEFAULT 'UTC'")
        db.execSQL("ALTER TABLE `cities` ADD COLUMN `placeCount` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `cities` ADD COLUMN `version` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `places` ADD COLUMN `latitude` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `places` ADD COLUMN `longitude` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `places` ADD COLUMN `attribution` TEXT")
        db.execSQL("ALTER TABLE `saved_places` ADD COLUMN `latitude` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `saved_places` ADD COLUMN `longitude` REAL NOT NULL DEFAULT 0")

        // ---------------------------------------------------- new tables
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `itinerary_stops` (`id` TEXT NOT NULL, `itineraryId` TEXT NOT NULL, " +
                "`placeId` TEXT NOT NULL, `cityId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `imageUrl` TEXT NOT NULL, `rating` REAL NOT NULL, `latitude` REAL NOT NULL, " +
                "`longitude` REAL NOT NULL, `sortKey` TEXT NOT NULL, `isVisited` INTEGER NOT NULL, `visitedAt` INTEGER, " +
                "`addedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_itinerary_stops_itineraryId` ON `itinerary_stops` (`itineraryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_itinerary_stops_placeId` ON `itinerary_stops` (`placeId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pending_operations` (`seq` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`opId` TEXT NOT NULL, `type` TEXT NOT NULL, `entityId` TEXT NOT NULL, `payload` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pending_operations_opId` ON `pending_operations` (`opId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_state` (`id` INTEGER NOT NULL, `pullCursor` TEXT, `manifestEtag` TEXT, " +
                "`lastSyncedAt` INTEGER, `lastError` TEXT, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `city_packs` (`cityId` TEXT NOT NULL, `sha256` TEXT NOT NULL, " +
                "`version` INTEGER NOT NULL, `gzipBytes` INTEGER NOT NULL, `installedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`cityId`))",
        )

        // ---------------------------------------------------- saved places -> SAVE_PLACE, oldest first
        db.query("SELECT `placeId` FROM `saved_places` ORDER BY `savedAt`").use { cursor ->
            while (cursor.moveToNext()) {
                queue(db, Operations.savePlace(cursor.getString(0)), now)
            }
        }

        // ---------------------------------------------------- trips: new ids, role, CREATE_TRIP
        db.execSQL("ALTER TABLE `itineraries` ADD COLUMN `role` TEXT NOT NULL DEFAULT 'OWNER'")
        val newTripIds = mutableMapOf<String, String>() // v1 id -> 7A id
        db.query("SELECT `id`, `title`, `cityId` FROM `itineraries` ORDER BY `createdAt`").use { cursor ->
            while (cursor.moveToNext()) {
                val oldId = cursor.getString(0)
                val newId = oldId.removePrefix("trip-")
                newTripIds[oldId] = newId
                if (newId != oldId) {
                    db.execSQL("UPDATE `itineraries` SET `id` = ? WHERE `id` = ?", arrayOf(newId, oldId))
                }
                queue(db, Operations.createTrip(newId, cursor.getString(2), Operations.cleanTitle(cursor.getString(1))), now)
            }
        }

        // ---------------------------------------------------- stops: own ids, sort keys, ADD_STOP (+ visited)
        val stopsByTrip = linkedMapOf<String, MutableList<ContentValues>>()
        db.query(
            "SELECT `itineraryId`, `placeId`, `cityId`, `name`, `description`, `category`, `imageUrl`, " +
                "`rating`, `isVisited`, `addedAt` FROM `itinerary_places` ORDER BY `itineraryId`, `position`, `addedAt`",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val tripId = newTripIds[cursor.getString(0)] ?: cursor.getString(0).removePrefix("trip-")
                val row = ContentValues()
                row.put("itineraryId", tripId)
                row.put("placeId", cursor.getString(1))
                row.put("cityId", cursor.getString(2))
                row.put("name", cursor.getString(3))
                row.put("description", cursor.getString(4))
                row.put("category", cursor.getString(5))
                row.put("imageUrl", cursor.getString(6))
                row.put("rating", cursor.getDouble(7))
                row.put("isVisited", cursor.getInt(8))
                row.put("addedAt", cursor.getLong(9))
                stopsByTrip.getOrPut(tripId) { mutableListOf() } += row
            }
        }
        for ((tripId, stops) in stopsByTrip) {
            val keys = FractionalIndex.keysFor(stops.size) // position 0, 1, 2 -> "V", "W", "X"
            for (index in stops.indices) {
                val row = stops[index]
                val stopId = UUID.randomUUID().toString()
                row.put("id", stopId)
                row.put("sortKey", keys[index])
                row.put("latitude", 0.0) // the pull brings the real ones
                row.put("longitude", 0.0)
                row.putNull("visitedAt") // v1 didn't record when
                db.insert("itinerary_stops", SQLiteDatabase.CONFLICT_ABORT, row)

                val placeId = row.getAsString("placeId")
                queue(db, Operations.addStop(stopId, tripId, placeId, keys[index]), now)
                if (row.getAsInteger("isVisited") == 1) {
                    queue(db, Operations.setStopVisited(stopId, visited = true, visitedAt = null), now)
                }
            }
        }
        db.execSQL("DROP TABLE `itinerary_places`")
    }

    private fun queue(db: SupportSQLiteDatabase, operation: Operations.Operation, now: Long) {
        val row = ContentValues()
        row.put("opId", operation.opId)
        row.put("type", operation.type)
        row.put("entityId", operation.entityId)
        row.put("payload", operation.json.toString())
        row.put("createdAt", now)
        db.insert("pending_operations", SQLiteDatabase.CONFLICT_ABORT, row)
    }
}

/**
 * v2 -> v3 (7B): shared trips and planning.
 *
 *   itineraries       + startDate, endDate (calendar dates in the city)
 *   itinerary_stops   + dayIndex, note
 *   NEW trip_members  who is in each trip
 *
 * AND THE PULL CURSOR IS RESET. 7A already received these fields and the
 * MEMBER changes in its pulls, but had nowhere to keep them, and its cursor
 * moved past them: a delta pull would never send them again. Without a
 * cursor, the next sync pulls everything from the start and fills the new
 * columns (the outbox is untouched, so nothing unsent is lost).
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `itineraries` ADD COLUMN `startDate` TEXT")
        db.execSQL("ALTER TABLE `itineraries` ADD COLUMN `endDate` TEXT")
        db.execSQL("ALTER TABLE `itinerary_stops` ADD COLUMN `dayIndex` INTEGER")
        db.execSQL("ALTER TABLE `itinerary_stops` ADD COLUMN `note` TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `trip_members` (`tripId` TEXT NOT NULL, `userId` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `role` TEXT NOT NULL, `joinedAt` INTEGER NOT NULL, PRIMARY KEY(`tripId`, `userId`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_trip_members_tripId` ON `trip_members` (`tripId`)")
        db.execSQL("UPDATE `sync_state` SET `pullCursor` = NULL")
    }
}
