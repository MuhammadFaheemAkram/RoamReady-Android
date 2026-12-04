package co.bitfuse.roamready.core.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.installationDataStore: DataStore<Preferences> by preferencesDataStore(name = "roamready_installation")

/**
 * THIS app installation's id (7A): a random UUID made once and kept until
 * the app is uninstalled (it survives logout, unlike the tokens).
 *
 * Sent as X-Installation-ID at login. The server ties the session to it, so:
 *   - logging in on this phone as someone else ends the previous session;
 *   - logout removes this installation's push token (7B registers it
 *     with PUT /me/devices/{installationId}), so pushes stop at once.
 * Not a secret, and not a hardware id: nothing about the phone is revealed.
 */
interface InstallationIdProvider {
    suspend fun installationId(): String
}

@Singleton
class InstallationIdStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : InstallationIdProvider {

    private val mutex = Mutex()

    override suspend fun installationId(): String = mutex.withLock {
        val existing = context.installationDataStore.data.first()[KEY]
        if (existing != null) return existing
        val created = UUID.randomUUID().toString()
        context.installationDataStore.edit { it[KEY] = created }
        created
    }

    private companion object {
        val KEY = stringPreferencesKey("installation_id")
    }
}
