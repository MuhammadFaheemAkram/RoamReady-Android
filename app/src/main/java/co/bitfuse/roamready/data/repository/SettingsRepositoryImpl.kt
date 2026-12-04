package co.bitfuse.roamready.data.repository

import co.bitfuse.roamready.core.datastore.RoamReadyPreferencesDataSource
import co.bitfuse.roamready.core.sync.SyncScheduler
import co.bitfuse.roamready.domain.model.AppSettings
import co.bitfuse.roamready.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * The phone's own settings (theme, auto sync, cache age). 7A: "Reset demo
 * data" is gone (the data is real now, and on the server); Auto sync turns
 * the 15-minute background sync on and off. (Changes you make are always
 * sent, a couple of seconds later: Auto sync is about fetching.)
 */
class SettingsRepositoryImpl @Inject constructor(
    private val preferences: RoamReadyPreferencesDataSource,
    private val syncScheduler: SyncScheduler,
) : SettingsRepository {
    override fun observeSettings(): Flow<AppSettings> = preferences.settings
    override suspend fun setDarkMode(enabled: Boolean) = preferences.setDarkMode(enabled)
    override suspend fun setDynamicColor(enabled: Boolean) = preferences.setDynamicColor(enabled)

    override suspend fun setAutoSync(enabled: Boolean) {
        preferences.setAutoSync(enabled)
        if (enabled) syncScheduler.schedulePeriodic() else syncScheduler.cancelPeriodic()
    }

    override suspend fun setCacheExpiration(expirationMillis: Long) =
        preferences.setCacheExpiration(expirationMillis)
    override suspend fun setFirstLaunch(isFirstLaunch: Boolean) =
        preferences.setFirstLaunch(isFirstLaunch)
}
