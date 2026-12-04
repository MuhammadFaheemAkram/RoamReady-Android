package co.bitfuse.roamready.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import co.bitfuse.roamready.core.common.dispatcher.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * WHEN the sync runs (7A, ported from DevJourney Android). All of it through
 * WorkManager, with a "network connected" constraint: offline, the work
 * simply waits, and runs by itself when the network is back, even if the
 * app was closed. (v1's docs planned exactly this "constrained work".)
 *
 *   requestSync()      after a local change: 2 s later (ten quick taps = one sync)
 *   syncNow()          sign-in, app start
 *   schedulePeriodic() every 15 minutes while signed in and Auto sync is on
 *                      (catalog updates, changes made on another phone)
 *   cancelAll()        sign-out
 */
interface SyncScheduler {
    fun requestSync()
    fun syncNow()
    fun schedulePeriodic()
    fun cancelPeriodic()
    fun cancelAll()
}

@Singleton
class WorkManagerSyncScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
) : SyncScheduler {

    // Lazy: WorkManager is initialized by RoamReadyApp, which itself is being
    // injected while this object is created.
    private val workManager by lazy { WorkManager.getInstance(context) }
    private var debounce: Job? = null

    @Synchronized
    override fun requestSync() {
        debounce?.cancel()
        debounce = scope.launch {
            delay(DEBOUNCE_MILLIS)
            syncNow()
        }
    }

    override fun syncNow() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(connected())
            // 10 s, 20 s, 40 s ... after a failure (server down, timeout).
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        // APPEND_OR_REPLACE: a sync requested while one runs runs AFTER it
        // (the running one may have missed the newest change).
        workManager.enqueueUniqueWork(NOW_WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    override fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(connected())
            .build()
        workManager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun cancelPeriodic() {
        workManager.cancelUniqueWork(PERIODIC_WORK)
    }

    @Synchronized
    override fun cancelAll() {
        debounce?.cancel()
        workManager.cancelUniqueWork(NOW_WORK)
        workManager.cancelUniqueWork(PERIODIC_WORK)
    }

    private fun connected() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    private companion object {
        const val DEBOUNCE_MILLIS = 2_000L
        const val NOW_WORK = "roamready_sync_now"
        const val PERIODIC_WORK = "roamready_sync_periodic"
    }
}
