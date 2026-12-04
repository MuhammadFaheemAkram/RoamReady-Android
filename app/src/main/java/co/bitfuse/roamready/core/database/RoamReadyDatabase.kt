package co.bitfuse.roamready.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import co.bitfuse.roamready.core.database.dao.CityDao
import co.bitfuse.roamready.core.database.dao.CityPackDao
import co.bitfuse.roamready.core.database.dao.ItineraryDao
import co.bitfuse.roamready.core.database.dao.PendingOperationDao
import co.bitfuse.roamready.core.database.dao.PlaceDao
import co.bitfuse.roamready.core.database.dao.SavedPlaceDao
import co.bitfuse.roamready.core.database.dao.SyncDao
import co.bitfuse.roamready.core.database.dao.SyncStateDao
import co.bitfuse.roamready.core.database.entity.CityEntity
import co.bitfuse.roamready.core.database.entity.CityPackEntity
import co.bitfuse.roamready.core.database.entity.ItineraryEntity
import co.bitfuse.roamready.core.database.entity.ItineraryStopEntity
import co.bitfuse.roamready.core.database.entity.PendingOperationEntity
import co.bitfuse.roamready.core.database.entity.PlaceEntity
import co.bitfuse.roamready.core.database.entity.SavedPlaceEntity
import co.bitfuse.roamready.core.database.entity.SyncLogEntity
import co.bitfuse.roamready.core.database.entity.SyncStateEntity

/**
 * Version 2 (7A): the API. Two kinds of data live here:
 *
 *   THE CATALOG (everyone's)   cities, places, city_packs
 *                              replaced by pack downloads; kept on sign-out
 *   MY DATA (the account's)    saved_places, itineraries, itinerary_stops,
 *                              pending_operations (the outbox), sync_state
 *                              synced with the server; wiped on sign-out
 *
 * MIGRATION_1_2 (Migrations.kt) keeps everything v1 had.
 */
@Database(
    entities = [
        CityEntity::class,
        PlaceEntity::class,
        SavedPlaceEntity::class,
        ItineraryEntity::class,
        ItineraryStopEntity::class,
        SyncLogEntity::class,
        PendingOperationEntity::class,
        SyncStateEntity::class,
        CityPackEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(RoamReadyTypeConverters::class)
abstract class RoamReadyDatabase : RoomDatabase() {
    abstract fun cityDao(): CityDao
    abstract fun placeDao(): PlaceDao
    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun itineraryDao(): ItineraryDao
    abstract fun syncDao(): SyncDao
    abstract fun pendingOperationDao(): PendingOperationDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun cityPackDao(): CityPackDao
}
