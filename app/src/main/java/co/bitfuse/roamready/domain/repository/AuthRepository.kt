package co.bitfuse.roamready.domain.repository

import co.bitfuse.roamready.domain.model.AuthSession
import kotlinx.coroutines.flow.Flow

/** Sign-in, sign-up and sign-out (7A). null = nobody is signed in. */
interface AuthRepository {
    fun observeSession(): Flow<AuthSession?>
    suspend fun login(email: String, password: String): AuthSession
    suspend fun signUp(name: String, email: String, password: String): AuthSession
    suspend fun logout()
}
