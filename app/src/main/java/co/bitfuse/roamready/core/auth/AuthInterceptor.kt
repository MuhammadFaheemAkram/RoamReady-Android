package co.bitfuse.roamready.core.auth

import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

/**
 * Adds "Authorization: Bearer <access token>" to every request of the
 * authenticated client (7A, ported from DevJourney Android). Runs on an OkHttp background thread.
 *
 * Android analogy you already know: the same thing many apps do for an API
 * key; here the value changes when the token is refreshed.
 */
class AuthInterceptor @Inject constructor(
    private val tokenStore: TokenStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val tokens = tokenStore.currentTokensBlocking()
        val request = if (tokens == null) {
            chain.request() // logged out: the server will answer 401
        } else {
            chain.request().newBuilder()
                .header("Authorization", "Bearer ${tokens.accessToken}")
                .build()
        }
        return chain.proceed(request)
    }
}
