package co.bitfuse.roamready.data.auth

import co.bitfuse.roamready.core.auth.AuthTokens
import co.bitfuse.roamready.core.auth.InstallationIdProvider
import co.bitfuse.roamready.core.auth.SessionState
import co.bitfuse.roamready.core.auth.TokenStore
import co.bitfuse.roamready.core.datastore.SessionLocalDataSource
import co.bitfuse.roamready.core.network.AuthApi
import co.bitfuse.roamready.core.network.RoamReadyApi
import co.bitfuse.roamready.core.network.apiCall
import co.bitfuse.roamready.core.network.dto.MeDto
import co.bitfuse.roamready.core.network.dto.RefreshRequestDto
import co.bitfuse.roamready.core.network.dto.RegisterRequestDto
import co.bitfuse.roamready.core.sync.LocalUserData
import co.bitfuse.roamready.core.common.dispatcher.IoDispatcher
import co.bitfuse.roamready.domain.model.Account
import co.bitfuse.roamready.domain.model.AuthSession
import co.bitfuse.roamready.domain.repository.AuthRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Sign-in, sign-up and sign-out against the API (7A, ported from DevJourney Android).
 *
 *   login   POST /auth/login (form, + X-Installation-ID) -> tokens, encrypted on disk
 *           GET /me -> who I am, kept in DataStore (not secret)
 *   signUp  POST /auth/register -> then the same login (register returns no tokens)
 *   logout  POST /auth/logout (revokes the refresh token; best effort) -> wipe my trips
 *
 * "Signed in" = tokens AND the account are known. When a refresh fails for
 * good (expired, revoked), TokenAuthenticator clears the tokens and
 * observeSession() turns null: the app returns to the sign-in screen. The
 * trips, saved places and their unsent changes are KEPT then: signing in
 * again as the same person sends them. (RoamReadyApp starts the sync on
 * sign-in.)
 *
 * v1's trips and saved places (made before this version, with no account)
 * are in the outbox since MIGRATION_1_2: the FIRST account that signs in on
 * this phone receives them.
 */
class AuthRepositoryImpl @Inject constructor(
    private val authApi: AuthApi,
    private val api: RoamReadyApi,
    private val tokenStore: TokenStore,
    private val installationIds: InstallationIdProvider,
    private val sessionLocalDataSource: SessionLocalDataSource,
    private val localUserData: LocalUserData,
    private val json: Json,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AuthRepository {

    override fun observeSession(): Flow<AuthSession?> =
        combine(
            tokenStore.session.filter { it !is SessionState.Loading }, // still reading the disk: wait
            sessionLocalDataSource.currentAccount,
        ) { state, account ->
            if (state is SessionState.LoggedIn && account != null) AuthSession(account) else null
        }.distinctUntilChanged()

    override suspend fun login(email: String, password: String): AuthSession = withContext(ioDispatcher) {
        val installationId = installationIds.installationId()
        val tokens = apiCall(json) { authApi.login(email = email, password = password, installationId = installationId) }

        // Whose trips are on this phone? Forgotten here, so the sync
        // (which needs an account) can't run until we know who signs in now.
        val previous = sessionLocalDataSource.currentAccount.first()
        sessionLocalDataSource.clear()

        tokenStore.save(AuthTokens(accessToken = tokens.accessToken, refreshToken = tokens.refreshToken))
        val account = try {
            apiCall(json) { api.getMe() }.toAccount()
        } catch (error: Exception) {
            tokenStore.clear() // half signed in is worse than not signed in
            if (previous != null) sessionLocalDataSource.save(previous)
            throw error
        }

        // A DIFFERENT person after an expired session: the previous one's
        // trips and unsent changes must never reach this account.
        if (previous != null && previous.id != account.id) localUserData.clear()

        sessionLocalDataSource.save(account) // -> observeSession() emits -> the app shell, and a sync
        AuthSession(account)
    }

    override suspend fun signUp(name: String, email: String, password: String): AuthSession {
        withContext(ioDispatcher) {
            apiCall(json) { authApi.register(RegisterRequestDto(name = name, email = email, password = password)) }
        }
        return login(email = email, password = password)
    }

    override suspend fun logout() {
        withContext(ioDispatcher) {
            val refreshToken = (tokenStore.session.value as? SessionState.LoggedIn)?.tokens?.refreshToken
            if (refreshToken != null) {
                // Best effort: offline, the refresh token simply expires on its own.
                try {
                    authApi.logout(RefreshRequestDto(refreshToken))
                } catch (error: CancellationException) {
                    throw error
                } catch (ignored: Exception) {
                    // no network: sign out locally anyway
                }
            }
            tokenStore.clear()
            sessionLocalDataSource.clear()
            localUserData.clear()
        }
    }

    private fun MeDto.toAccount() = Account(id = id, email = email, name = name, role = role)
}
