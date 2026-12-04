package co.bitfuse.roamready.di

import co.bitfuse.roamready.data.repository.AccountSettingsRepositoryImpl
import co.bitfuse.roamready.data.repository.CityRepositoryImpl
import co.bitfuse.roamready.data.repository.NearbyRepositoryImpl
import co.bitfuse.roamready.data.repository.PlanningRepositoryImpl
import co.bitfuse.roamready.data.repository.SharingRepositoryImpl
import co.bitfuse.roamready.data.repository.ItineraryRepositoryImpl
import co.bitfuse.roamready.data.repository.PlaceRepositoryImpl
import co.bitfuse.roamready.data.repository.SavedPlaceRepositoryImpl
import co.bitfuse.roamready.data.repository.SettingsRepositoryImpl
import co.bitfuse.roamready.data.repository.SyncRepositoryImpl
import co.bitfuse.roamready.domain.repository.AccountSettingsRepository
import co.bitfuse.roamready.domain.repository.CityRepository
import co.bitfuse.roamready.domain.repository.NearbyRepository
import co.bitfuse.roamready.domain.repository.PlanningRepository
import co.bitfuse.roamready.domain.repository.SharingRepository
import co.bitfuse.roamready.domain.repository.ItineraryRepository
import co.bitfuse.roamready.domain.repository.PlaceRepository
import co.bitfuse.roamready.domain.repository.SavedPlaceRepository
import co.bitfuse.roamready.domain.repository.SettingsRepository
import co.bitfuse.roamready.domain.repository.SyncRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds @Singleton abstract fun bindCityRepository(impl: CityRepositoryImpl): CityRepository
    @Binds @Singleton abstract fun bindPlaceRepository(impl: PlaceRepositoryImpl): PlaceRepository
    @Binds @Singleton abstract fun bindSavedPlaceRepository(impl: SavedPlaceRepositoryImpl): SavedPlaceRepository
    @Binds @Singleton abstract fun bindItineraryRepository(impl: ItineraryRepositoryImpl): ItineraryRepository
    @Binds @Singleton abstract fun bindSyncRepository(impl: SyncRepositoryImpl): SyncRepository
    @Binds @Singleton abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
    // 7B
    @Binds @Singleton abstract fun bindSharingRepository(impl: SharingRepositoryImpl): SharingRepository
    @Binds @Singleton abstract fun bindPlanningRepository(impl: PlanningRepositoryImpl): PlanningRepository
    @Binds @Singleton abstract fun bindNearbyRepository(impl: NearbyRepositoryImpl): NearbyRepository
    @Binds @Singleton abstract fun bindAccountSettingsRepository(impl: AccountSettingsRepositoryImpl): AccountSettingsRepository
}
