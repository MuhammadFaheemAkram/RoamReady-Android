package co.bitfuse.roamready.core.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * POST /auth/login and /auth/refresh (7A). snake_case on the wire: the
 * OAuth2 standard names these fields, so the API keeps them as they are.
 */
@Serializable
data class TokenResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresInSeconds: Long = 0,
)

/** Body of POST /auth/refresh and POST /auth/logout. */
@Serializable
data class RefreshRequestDto(
    @SerialName("refresh_token") val refreshToken: String,
)

/** Body of POST /auth/register. */
@Serializable
data class RegisterRequestDto(
    val name: String,
    val email: String,
    val password: String,
)

/** GET /me and POST /auth/register: YOUR account. `role` is TRAVELLER, EDITOR or ADMIN (the apps only use TRAVELLER). */
@Serializable
data class MeDto(
    val id: String,
    val email: String,
    val name: String,
    val role: String,
    val createdAt: String,
)
