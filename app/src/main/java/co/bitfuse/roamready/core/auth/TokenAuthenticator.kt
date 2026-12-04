package co.bitfuse.roamready.core.auth

import co.bitfuse.roamready.core.network.AuthApi
import co.bitfuse.roamready.core.network.dto.RefreshRequestDto
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Silent token refresh (7A, ported from DevJourney Android).
 *
 * OkHttp calls an Authenticator AUTOMATICALLY when a response is 401. It
 * returns either a new request to try instead, or null ("give up, deliver
 * the 401"). So every API call in the app gets refresh-and-retry for free.
 *
 *   GET /feed           -> 401 (access token expired, after 60 minutes)
 *   authenticate():    POST /auth/refresh -> new access + new refresh token, saved
 *                      return the same GET with the new token
 *   GET /feed           -> 200       (the screen never noticed)
 *
 * THE RACE: the feed and the profile screen can both get 401 at the same moment.
 * If each refreshed, the 2nd would send an ALREADY-ROTATED refresh
 * token, and the server treats that as theft and revokes the whole login.
 * So refreshing is `synchronized`: one thread refreshes; the others wait,
 * then see the access token has changed and simply retry with the new one.
 */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val tokenStore: TokenStore,
    private val authApi: AuthApi,
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        // Already retried once with a fresh token and still 401: stop, or we'd loop.
        if (response.priorResponse != null) return null

        val failedToken = response.request.header("Authorization")?.removePrefix("Bearer ")
            ?: return null // the request had no token at all: nothing to refresh

        synchronized(lock) {
            val current = tokenStore.currentTokensBlocking() ?: return null

            // Another thread refreshed while we waited for the lock: just retry.
            if (current.accessToken != failedToken) {
                return response.request.withToken(current.accessToken)
            }

            val refreshResponse = try {
                authApi.refresh(RefreshRequestDto(current.refreshToken)).execute()
            } catch (error: IOException) {
                return null // offline: deliver the 401; the user stays logged in
            }

            val body = refreshResponse.body()
            if (refreshResponse.isSuccessful && body != null) {
                val newTokens = AuthTokens(body.accessToken, body.refreshToken)
                runBlocking { tokenStore.save(newTokens) }
                return response.request.withToken(newTokens.accessToken)
            }

            if (refreshResponse.code() == 401 || refreshResponse.code() == 403) {
                // Refresh token expired, revoked, or the account was disabled:
                // the session is over. The UI sees LoggedOut and shows login.
                // (No android.util.Log here, so this class runs in plain JVM unit tests.)
                runBlocking { tokenStore.clear() }
            }
            return null
        }
    }

    private fun Request.withToken(accessToken: String): Request =
        newBuilder().header("Authorization", "Bearer $accessToken").build()
}
