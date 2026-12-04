package co.bitfuse.roamready.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import co.bitfuse.roamready.domain.model.AccountSettings
import co.bitfuse.roamready.domain.model.AppSettings
import co.bitfuse.roamready.domain.model.CachePolicy
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

@Singleton
class RoamReadyPreferencesDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private val safePreferences = dataStore.data.catch { throwable ->
        if (throwable is IOException) emit(emptyPreferences()) else throw throwable
    }

    val settings: Flow<AppSettings> = safePreferences.map { preferences ->
        AppSettings(
            darkModeEnabled = preferences[Keys.DARK_MODE] ?: false,
            dynamicColorEnabled = preferences[Keys.DYNAMIC_COLOR] ?: true,
            autoSyncEnabled = preferences[Keys.AUTO_SYNC] ?: true,
            cacheExpirationMillis = preferences[Keys.CACHE_EXPIRATION]
                ?: CachePolicy.DEFAULT_EXPIRATION_MILLIS,
            isFirstLaunch = preferences[Keys.FIRST_LAUNCH] ?: true,
        )
    }

    val syncPreferences: Flow<SyncPreferences> = safePreferences.map { preferences ->
        SyncPreferences(
            lastSuccessfulSync = preferences[Keys.LAST_SUCCESSFUL_SYNC],
            lastFailedSync = preferences[Keys.LAST_FAILED_SYNC],
        )
    }

    /** 7B: the server's account settings, cached (AccountSettingsRepositoryImpl). */
    val accountSettings: Flow<AccountSettings> = safePreferences.map { preferences ->
        AccountSettings(
            distanceUnit = preferences[Keys.DISTANCE_UNIT] ?: "KM",
            collaboratorAlerts = preferences[Keys.COLLABORATOR_ALERTS] ?: true,
            tripReminders = preferences[Keys.TRIP_REMINDERS] ?: true,
        )
    }

    suspend fun setAccountSettings(settings: AccountSettings) {
        dataStore.edit { preferences ->
            preferences[Keys.DISTANCE_UNIT] = settings.distanceUnit
            preferences[Keys.COLLABORATOR_ALERTS] = settings.collaboratorAlerts
            preferences[Keys.TRIP_REMINDERS] = settings.tripReminders
        }
    }

    suspend fun setDarkMode(enabled: Boolean) = update(Keys.DARK_MODE, enabled)
    suspend fun setDynamicColor(enabled: Boolean) = update(Keys.DYNAMIC_COLOR, enabled)
    suspend fun setAutoSync(enabled: Boolean) = update(Keys.AUTO_SYNC, enabled)
    suspend fun setFirstLaunch(isFirstLaunch: Boolean) = update(Keys.FIRST_LAUNCH, isFirstLaunch)

    suspend fun setCacheExpiration(expirationMillis: Long) {
        require(expirationMillis > 0) { "Cache expiration must be positive" }
        update(Keys.CACHE_EXPIRATION, expirationMillis)
    }

    suspend fun recordSuccessfulSync(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[Keys.LAST_SUCCESSFUL_SYNC] = timestamp
        }
    }

    suspend fun recordFailedSync(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[Keys.LAST_FAILED_SYNC] = timestamp
        }
    }

    suspend fun clearSyncMetadata() {
        dataStore.edit { preferences ->
            preferences.remove(Keys.LAST_SUCCESSFUL_SYNC)
            preferences.remove(Keys.LAST_FAILED_SYNC)
        }
    }

    private suspend fun <T> update(key: Preferences.Key<T>, value: T) {
        dataStore.edit { preferences -> preferences[key] = value }
    }

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val CACHE_EXPIRATION = longPreferencesKey("cache_expiration_millis")
        val LAST_SUCCESSFUL_SYNC = longPreferencesKey("last_successful_sync")
        val LAST_FAILED_SYNC = longPreferencesKey("last_failed_sync")
        val FIRST_LAUNCH = booleanPreferencesKey("first_launch")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        val COLLABORATOR_ALERTS = booleanPreferencesKey("collaborator_alerts")
        val TRIP_REMINDERS = booleanPreferencesKey("trip_reminders")
    }
}
