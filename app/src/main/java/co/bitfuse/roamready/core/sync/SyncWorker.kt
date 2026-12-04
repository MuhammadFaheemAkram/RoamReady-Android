package co.bitfuse.roamready.core.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Runs ONE sync in the background (7A). WorkManager starts it only when the
 * phone is online (the scheduler's constraint), even after the app was closed.
 *
 *   Success      done
 *   Retry        Result.retry(): WorkManager waits 10 s, 20 s, 40 s... (backoff)
 *   NotLoggedIn  done (nothing to sync until someone signs in)
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
    private val syncEngine: Provider<SyncEngine>,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result =
        when (syncEngine.get().sync()) {
            SyncResult.Success, SyncResult.NotLoggedIn -> Result.success()
            is SyncResult.Retry -> if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }

    private companion object {
        // ~10 s + 20 s + ... + 160 s: then give up until the next local change
        // or the periodic sync (the outbox keeps everything meanwhile).
        const val MAX_ATTEMPTS = 5
    }
}

/**
 * Builds our worker WITH its dependencies (WorkManager's default factory can
 * only call a (Context, WorkerParameters) constructor). Unknown class names
 * return null: the default factory then tries them.
 *
 * Android analogy: a ViewModelProvider.Factory, for workers. Hilt's
 * @HiltWorker does the same with more generated code; this is the explicit version.
 */
@Singleton
class RoamReadyWorkerFactory @Inject constructor(
    private val syncEngine: Provider<SyncEngine>,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? =
        when (workerClassName) {
            SyncWorker::class.java.name -> SyncWorker(appContext, workerParameters, syncEngine)
            else -> null
        }
}
