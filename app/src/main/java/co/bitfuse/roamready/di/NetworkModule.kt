package co.bitfuse.roamready.di

import co.bitfuse.roamready.BuildConfig
import co.bitfuse.roamready.core.auth.AuthInterceptor
import co.bitfuse.roamready.core.auth.EncryptedTokenStore
import co.bitfuse.roamready.core.auth.InstallationIdProvider
import co.bitfuse.roamready.core.auth.InstallationIdStore
import co.bitfuse.roamready.core.auth.TokenAuthenticator
import co.bitfuse.roamready.core.auth.TokenStore
import co.bitfuse.roamready.core.datastore.CurrentAccount
import co.bitfuse.roamready.core.datastore.SessionLocalDataSource
import co.bitfuse.roamready.core.network.AuthApi
import co.bitfuse.roamready.core.network.ConnectivityNetworkMonitor
import co.bitfuse.roamready.core.network.NetworkMonitor
import co.bitfuse.roamready.core.network.RedactingHttpLogger
import co.bitfuse.roamready.core.network.RoamReadyApi
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AuthenticatedClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PublicClient

/**
 * Networking (7A, ported from DevJourney Android). v1 bound a fake service
 * and a fake "always online" monitor here. TWO OkHttp clients:
 *   @PublicClient          login, register, refresh, logout: no token, no
 *                          authenticator (a refresh that triggered a refresh
 *                          would loop)
 *   @AuthenticatedClient   everything else: AuthInterceptor adds the token,
 *                          TokenAuthenticator refreshes it once on a 401
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /**
     * ignoreUnknownKeys: the server may add fields without breaking installed
     * apps. explicitNulls: a null is SENT as null, not left out.
     */
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    private fun loggingInterceptor() = HttpLoggingInterceptor(RedactingHttpLogger()).apply {
        // HEADERS, not BODY: a city pack is binary (gzip), and the sync
        // bodies are long. The password and tokens are redacted anyway.
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.HEADERS else HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
    }

    private fun baseClient() = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS) // a city pack on a slow connection

    @Provides
    @Singleton
    @PublicClient
    fun providePublicClient(): OkHttpClient = baseClient()
        .addInterceptor(loggingInterceptor())
        .build()

    @Provides
    @Singleton
    @AuthenticatedClient
    fun provideAuthenticatedClient(
        authInterceptor: AuthInterceptor,
        tokenAuthenticator: TokenAuthenticator,
    ): OkHttpClient = baseClient()
        .addInterceptor(authInterceptor)
        .addInterceptor(loggingInterceptor())
        .authenticator(tokenAuthenticator)
        .build()

    private fun retrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideAuthApi(@PublicClient client: OkHttpClient, json: Json): AuthApi =
        retrofit(client, json).create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideRoamReadyApi(@AuthenticatedClient client: OkHttpClient, json: Json): RoamReadyApi =
        retrofit(client, json).create(RoamReadyApi::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkBindingsModule {
    @Binds
    @Singleton
    abstract fun bindNetworkMonitor(monitor: ConnectivityNetworkMonitor): NetworkMonitor

    @Binds
    @Singleton
    abstract fun bindTokenStore(store: EncryptedTokenStore): TokenStore

    @Binds
    @Singleton
    abstract fun bindInstallationIdProvider(store: InstallationIdStore): InstallationIdProvider

    @Binds
    @Singleton
    abstract fun bindCurrentAccount(source: SessionLocalDataSource): CurrentAccount
}
