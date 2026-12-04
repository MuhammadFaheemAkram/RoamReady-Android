package co.bitfuse.roamready.core.auth

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** A separate DataStore file from the settings, so settings code never sees tokens. */
private val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(name = "roamready_auth")

/**
 * TokenStore backed by DataStore, with the value encrypted by TokenCipher (7A, ported from DevJourney Android).
 *
 * The tokens are kept IN MEMORY (`session`) for fast access on every request,
 * and written to disk so the user stays logged in after the app restarts.
 */
@Singleton
class EncryptedTokenStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cipher: TokenCipher,
    private val json: Json,
) : TokenStore {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow<SessionState>(SessionState.Loading)
    override val session: StateFlow<SessionState> = state.asStateFlow()

    init {
        // Read once at startup, off the main thread.
        scope.launch { state.value = readFromDisk() }
    }

    override fun currentTokensBlocking(): AuthTokens? {
        val loaded = runBlocking { session.filter { it !is SessionState.Loading }.first() }
        return (loaded as? SessionState.LoggedIn)?.tokens
    }

    override suspend fun save(tokens: AuthTokens) {
        state.value = SessionState.LoggedIn(tokens) // memory first: the next request uses them
        val encrypted = cipher.encrypt(json.encodeToString(AuthTokens.serializer(), tokens))
        context.authDataStore.edit { preferences -> preferences[TOKENS_KEY] = encrypted }
    }

    override suspend fun clear() {
        state.value = SessionState.LoggedOut
        context.authDataStore.edit { preferences -> preferences.remove(TOKENS_KEY) }
    }

    private suspend fun readFromDisk(): SessionState {
        val stored = context.authDataStore.data.first()[TOKENS_KEY] ?: return SessionState.LoggedOut
        return try {
            SessionState.LoggedIn(json.decodeFromString(AuthTokens.serializer(), cipher.decrypt(stored)))
        } catch (error: Exception) {
            // Key gone (app restored from a backup on another phone), or data
            // corrupted: the tokens are unusable, so start logged out.
            Log.w("EncryptedTokenStore", "Stored tokens can't be read; logging out.", error)
            SessionState.LoggedOut
        }
    }

    private companion object {
        val TOKENS_KEY = stringPreferencesKey("auth_tokens")
    }
}
