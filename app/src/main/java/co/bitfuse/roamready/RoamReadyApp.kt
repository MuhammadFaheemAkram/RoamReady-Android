package co.bitfuse.roamready

import android.app.Application
import androidx.work.Configuration
import co.bitfuse.roamready.core.common.dispatcher.ApplicationScope
import co.bitfuse.roamready.core.datastore.RoamReadyPreferencesDataSource
import co.bitfuse.roamready.core.sync.RoamReadyWorkerFactory
import co.bitfuse.roamready.core.sync.SyncScheduler
import co.bitfuse.roamready.domain.repository.AuthRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Application entry point for the RoamReady dependency graph.
 *
 * 7A: no more demo seeding (the catalog comes from the API's city packs).
 *
 * 1. WorkManager is configured HERE (Configuration.Provider) so the sync
 *    worker gets its dependencies (RoamReadyWorkerFactory). The manifest
 *    removes WorkManager's automatic start-up, which would use the default factory.
 *
 * 2. Whenever someone is signed in (app start, or just signed in): sync now
 *    (push, pull, packs), and every 15 minutes while Auto sync is on.
 *    Sign-out cancels both (LocalUserData).
 */
@HiltAndroidApp
class RoamReadyApp : Application(), Configuration.Provider {
    @Inject @ApplicationScope lateinit var applicationScope: CoroutineScope
    @Inject lateinit var workerFactory: RoamReadyWorkerFactory
    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var preferences: RoamReadyPreferencesDataSource

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            authRepository.observeSession()
                .map { session -> session?.account?.id }
                .distinctUntilChanged()
                .collect { accountId ->
                    if (accountId != null) {
                        syncScheduler.syncNow()
                        if (preferences.settings.first().autoSyncEnabled) syncScheduler.schedulePeriodic()
                    }
                }
        }
    }
}
