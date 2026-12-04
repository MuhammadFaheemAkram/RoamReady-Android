package co.bitfuse.roamready.di

import co.bitfuse.roamready.core.common.dispatcher.ApplicationScope
import co.bitfuse.roamready.core.common.dispatcher.IoDispatcher
import co.bitfuse.roamready.core.sync.SyncScheduler
import co.bitfuse.roamready.core.sync.WorkManagerSyncScheduler
import co.bitfuse.roamready.data.auth.AuthRepositoryImpl
import co.bitfuse.roamready.domain.repository.AuthRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(
        @IoDispatcher dispatcher: CoroutineDispatcher,
    ): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
}

/** 7A: sign-in and the sync scheduler (interfaces, so tests can swap them). */
@Module
@InstallIn(SingletonComponent::class)
abstract class SyncBindingsModule {
    @Binds
    @Singleton
    abstract fun bindAuthRepository(implementation: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindSyncScheduler(implementation: WorkManagerSyncScheduler): SyncScheduler
}
