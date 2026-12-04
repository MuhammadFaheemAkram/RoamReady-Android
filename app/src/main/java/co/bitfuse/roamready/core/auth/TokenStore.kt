package co.bitfuse.roamready.core.auth

import kotlinx.coroutines.flow.StateFlow

/**
 * Where the login tokens live (7A, ported from DevJourney Android). An interface so unit tests can use
 * an in-memory fake instead of DataStore + Android Keystore.
 */
interface TokenStore {
    /** The app shows the login screen whenever this is LoggedOut. */
    val session: StateFlow<SessionState>

    /**
     * The current tokens, for OkHttp's interceptor and authenticator. Those
     * run on OkHttp's BACKGROUND threads and can't suspend, so this BLOCKS
     * until the tokens have been read from disk. Never call it on the main thread.
     */
    fun currentTokensBlocking(): AuthTokens?

    suspend fun save(tokens: AuthTokens)

    suspend fun clear()
}
