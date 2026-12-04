package co.bitfuse.roamready.di

import android.content.Context
import androidx.room.Room
import co.bitfuse.roamready.core.database.MIGRATION_1_2
import co.bitfuse.roamready.core.database.MIGRATION_2_3
import co.bitfuse.roamready.core.database.RoamReadyDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    /**
     * 7A: MIGRATION_1_2 keeps v1's trips and saved places. No
     * fallbackToDestructiveMigration: a missing migration must CRASH in
     * development, not silently wipe someone's unsynced trips in production.
     */
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RoamReadyDatabase =
        Room.databaseBuilder(context, RoamReadyDatabase::class.java, "roamready.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    @Provides fun provideCityDao(database: RoamReadyDatabase) = database.cityDao()
    @Provides fun providePlaceDao(database: RoamReadyDatabase) = database.placeDao()
    @Provides fun provideSavedPlaceDao(database: RoamReadyDatabase) = database.savedPlaceDao()
    @Provides fun provideItineraryDao(database: RoamReadyDatabase) = database.itineraryDao()
    @Provides fun provideSyncDao(database: RoamReadyDatabase) = database.syncDao()
    @Provides fun providePendingOperationDao(database: RoamReadyDatabase) = database.pendingOperationDao()
    @Provides fun provideSyncStateDao(database: RoamReadyDatabase) = database.syncStateDao()
    @Provides fun provideCityPackDao(database: RoamReadyDatabase) = database.cityPackDao()
    @Provides fun provideTripMemberDao(database: RoamReadyDatabase) = database.tripMemberDao()
}
