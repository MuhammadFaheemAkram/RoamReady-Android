package co.bitfuse.roamready.core.push

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import co.bitfuse.roamready.BuildConfig
import co.bitfuse.roamready.core.auth.InstallationIdProvider
import co.bitfuse.roamready.core.auth.TokenStore
import co.bitfuse.roamready.core.common.time.Clock
import co.bitfuse.roamready.core.datastore.SessionLocalDataSource
import co.bitfuse.roamready.core.network.RoamReadyApi
import co.bitfuse.roamready.core.network.apiCall
import co.bitfuse.roamready.core.network.dto.DeviceRegisterDto
import co.bitfuse.roamready.core.network.orThrow
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json

private val Context.pushDataStore: DataStore<Preferences> by preferencesDataStore(name = "roamready_push")

/**
 * Telling the server where to send pushes (7B), with the API's rules
 * (PUT /me/devices/{installationId}, one row per app installation):
 *
 *   WHEN    after sign-in, when Firebase ROTATES the token (onNewToken), when
 *           the notification permission changes (Settings), and at app start
 *           at most once a day (the server forgets devices silent for 60 days)
 *   WHAT    the FCM token, or pushToken = null when notifications are OFF on
 *           this phone: the server then doesn't waste a push on it
 *   LOGOUT  the server removes this installation's device itself
 *           (POST /auth/logout), so pushes stop at once (this phone stops hearing about the previous account's trips)
 *
 * A FINGERPRINT (account | token | on/off) of the last registration is kept:
 * an app start with nothing new sends nothing.
 *
 * Without google-services.json Firebase isn't configured: nothing happens and
 * the app works without push (CI, other machines). Never throws.
 */
@Singleton
class PushRegistrar @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val api: RoamReadyApi,
    private val json: Json,
    private val tokenStore: TokenStore,
    private val sessionLocalDataSource: SessionLocalDataSource,
    private val installationIds: InstallationIdProvider,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    /** token: from onNewToken; null = ask Firebase. force: skip the "once a day" rule. */
    suspend fun register(token: String? = null, force: Boolean = false) = mutex.withLock {
        if (FirebaseApp.getApps(context).isEmpty()) return@withLock // no google-services.json
        if (tokenStore.currentTokensBlocking() == null) return@withLock // registered at the next sign-in
        val account = sessionLocalDataSource.currentAccount.first() ?: return@withLock
        try {
            val notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
            val pushToken = if (notificationsOn) token ?: FirebaseMessaging.getInstance().token.await() else null
            val fingerprint = "${account.id}|${pushToken.orEmpty()}|$notificationsOn"

            val saved = context.pushDataStore.data.first()
            val recent = clock.currentTimeMillis() - (saved[REGISTERED_AT] ?: 0L) < TimeUnit.DAYS.toMillis(1)
            if (!force && recent && saved[FINGERPRINT] == fingerprint) return@withLock

            val body = DeviceRegisterDto(
                platform = "ANDROID",
                pushToken = pushToken,
                appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                osVersion = "Android ${Build.VERSION.RELEASE}",
                locale = localeTag(Locale.getDefault()),
                timeZone = java.time.ZoneId.systemDefault().id,
            )
            apiCall(json) { api.registerDevice(installationIds.installationId(), body).orThrow() }
            context.pushDataStore.edit {
                it[FINGERPRINT] = fingerprint
                it[REGISTERED_AT] = clock.currentTimeMillis()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Offline, or Play Services missing: the next app start tries again.
            Log.w("PushRegistrar", "Device not registered: ${error.message}")
        }
    }

    /** For callers without a coroutine (the permission prompt's callback). */
    fun registerInBackground() {
        scope.launch { register(force = true) }
    }

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /** Signed out: the next sign-in must register again, whoever it is. */
    suspend fun forget() {
        context.pushDataStore.edit { it.clear() }
    }

    private companion object {
        val FINGERPRINT = stringPreferencesKey("fingerprint")
        val REGISTERED_AT = longPreferencesKey("registered_at")
    }
}

/**
 * "en-PK": language and region only, the server's pattern. NOT
 * toLanguageTag(): with Android 14+ regional preferences it gives
 * "en-US-u-fw-mon-mu-celsius", the server refuses the "-u-" part, and the
 * WHOLE registration fails (found on ConnectHub).
 */
internal fun localeTag(locale: Locale): String? {
    val language = locale.language.takeIf { it.isNotEmpty() } ?: return null
    val region = locale.country.takeIf { it.length == 2 || it.length == 3 }
    return if (region != null) "$language-$region" else language
}
