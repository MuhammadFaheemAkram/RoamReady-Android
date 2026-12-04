package co.bitfuse.roamready.domain.repository

import co.bitfuse.roamready.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun setDarkMode(enabled: Boolean)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setAutoSync(enabled: Boolean)
    suspend fun setCacheExpiration(expirationMillis: Long)
    suspend fun setFirstLaunch(isFirstLaunch: Boolean)
}
