package co.bitfuse.roamready.data.repository

import co.bitfuse.roamready.core.common.dispatcher.IoDispatcher
import co.bitfuse.roamready.core.datastore.RoamReadyPreferencesDataSource
import co.bitfuse.roamready.core.network.RoamReadyApi
import co.bitfuse.roamready.core.network.apiCall
import co.bitfuse.roamready.core.network.dto.AccountSettingsDto
import co.bitfuse.roamready.domain.model.AccountSettings
import co.bitfuse.roamready.domain.repository.AccountSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The account's settings that the SERVER acts on (7B): which pushes it
 * sends, and the distance unit every phone of the account shows.
 *
 * Cached in DataStore so the screens have them offline. A change is a PATCH
 * of ONE field (another phone's change to another field survives), and needs
 * a connection: it changes what the server does, so the app says it's done
 * only when the server said so.
 */
class AccountSettingsRepositoryImpl @Inject constructor(
    private val api: RoamReadyApi,
    private val json: Json,
    private val preferences: RoamReadyPreferencesDataSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AccountSettingsRepository {
    override fun observe(): Flow<AccountSettings> = preferences.accountSettings

    override suspend fun refresh() = withContext(ioDispatcher) {
        store(apiCall(json) { api.getSettings() })
    }

    override suspend fun setDistanceUnit(unit: String) = patch { put("distanceUnit", unit) }

    override suspend fun setCollaboratorAlerts(enabled: Boolean) = patch { put("collaboratorAlerts", enabled) }

    override suspend fun setTripReminders(enabled: Boolean) = patch { put("tripReminders", enabled) }

    private suspend fun patch(field: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) = withContext(ioDispatcher) {
        store(apiCall(json) { api.patchSettings(buildJsonObject(field)) })
    }

    private suspend fun store(settings: AccountSettingsDto) {
        preferences.setAccountSettings(
            AccountSettings(settings.distanceUnit, settings.collaboratorAlerts, settings.tripReminders),
        )
    }
}
