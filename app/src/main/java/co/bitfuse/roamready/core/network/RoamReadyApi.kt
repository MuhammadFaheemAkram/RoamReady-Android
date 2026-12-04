package co.bitfuse.roamready.core.network

import co.bitfuse.roamready.core.network.dto.MeDto
import co.bitfuse.roamready.core.network.dto.PackManifestDto
import co.bitfuse.roamready.core.network.dto.PullResponseDto
import co.bitfuse.roamready.core.network.dto.PushRequestDto
import co.bitfuse.roamready.core.network.dto.PushResponseDto
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url

/**
 * The RoamReady API (7A), replacing v1's FakeTravelApiService. Relative
 * paths: Retrofit adds BuildConfig.API_BASE_URL ("http://10.0.2.2:8010/api/v1/").
 *
 * Every call goes through the @AuthenticatedClient (NetworkModule): the
 * token is added and refreshed by OkHttp, so nothing here mentions it. The
 * packs are public, so they work with or without one.
 *
 * THE CATALOG COMES ONLY FROM PACKS: one gzipped file per city, with the
 * city and all its places (Phase 6 of the API). GET /cities etc. exist, but
 * the app doesn't need them: one way in means one way to get it right.
 *
 * Wrap calls in apiCall(json) { ... } (ApiErrors.kt): HTTP errors become
 * ApiException with the server's message, no network becomes NetworkException.
 */
interface RoamReadyApi {

    /** Who I am (after sign-in). */
    @GET("me")
    suspend fun getMe(): MeDto

    // ------------------------------------------------------------ packs (public)

    /**
     * Which pack of each city is current. With the ETag of our last copy in
     * If-None-Match, an unchanged manifest is a 304 with no body: one tiny
     * request answers "is anything new?". Response<> so the 304 and the
     * ETag header are visible (a plain return type would throw on 304).
     */
    @GET("packs/manifest")
    suspend fun getPackManifest(@Header("If-None-Match") etag: String?): Response<PackManifestDto>

    /**
     * One city's pack file: gzipped JSON, immutable (the URL contains its
     * hash). The manifest gives "/static/packs/lisbon.3f9c….json.gz": an
     * absolute PATH, so Retrofit resolves it against the server's root, not
     * /api/v1/. In production it would be a CDN URL; @Url takes that too.
     * @Streaming: read from the network as it arrives, not buffered first.
     */
    @Streaming
    @GET
    suspend fun downloadPack(@Url url: String): ResponseBody

    // ------------------------------------------------------------ my data (login)

    /** Up to 100 operations, applied in order; one result each. */
    @POST("me/sync/push")
    suspend fun push(@Body body: PushRequestDto): PushResponseDto

    /** Changes since [cursor] (null: everything, the first time). */
    @GET("me/sync/pull")
    suspend fun pull(
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int = PULL_PAGE_SIZE,
    ): PullResponseDto

    companion object {
        const val PULL_PAGE_SIZE = 200
    }
}
