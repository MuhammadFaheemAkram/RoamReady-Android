package co.bitfuse.roamready.core.network

import co.bitfuse.roamready.core.network.dto.MeDto
import co.bitfuse.roamready.core.network.dto.RefreshRequestDto
import co.bitfuse.roamready.core.network.dto.RegisterRequestDto
import co.bitfuse.roamready.core.network.dto.TokenResponseDto
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * The endpoints that work WITHOUT an access token (7A). They use the
 * @PublicClient OkHttp (no interceptor, no authenticator): a refresh request
 * that itself triggered a refresh would loop.
 */
interface AuthApi {

    /**
     * OAuth2 password login: FORM data, `username` = the email.
     * X-Installation-ID: this app installation's id (InstallationIdStore). The
     * server ends any other session on this installation, and logout stops its
     * pushes (7B). 403 ACCOUNT_SUSPENDED for a suspended account.
     */
    @FormUrlEncoded
    @POST("auth/login")
    suspend fun login(
        @Field("username") email: String,
        @Field("password") password: String,
        @Header("X-Installation-ID") installationId: String,
    ): TokenResponseDto

    /** 201 with the new account; the app then logs in (register returns no tokens). 409 EMAIL_TAKEN. */
    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequestDto): MeDto

    /**
     * A blocking Call, not suspend: TokenAuthenticator runs on an OkHttp
     * background thread and must answer synchronously.
     */
    @POST("auth/refresh")
    fun refresh(@Body body: RefreshRequestDto): Call<TokenResponseDto>

    /** Revokes the refresh token and removes this installation's push token on the server. */
    @POST("auth/logout")
    suspend fun logout(@Body body: RefreshRequestDto): Response<Unit>
}
