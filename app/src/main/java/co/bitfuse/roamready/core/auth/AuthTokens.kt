package co.bitfuse.roamready.core.auth

import kotlinx.serialization.Serializable

/** The two tokens from POST /auth/login or /auth/refresh (7A, ported from DevJourney Android). */
@Serializable
data class AuthTokens(
    /** Short-lived (60 min) JWT, sent as "Authorization: Bearer ...". */
    val accessToken: String,
    /** Long-lived (30 days), used ONLY to get new tokens. Rotates on every refresh. */
    val refreshToken: String,
)

/** What the UI needs to know about the session. */
sealed interface SessionState {
    /** Tokens are still being read from disk (first moments after app start). */
    data object Loading : SessionState

    data object LoggedOut : SessionState

    data class LoggedIn(val tokens: AuthTokens) : SessionState
}
