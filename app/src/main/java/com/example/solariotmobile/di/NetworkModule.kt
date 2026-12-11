package com.example.solariotmobile.di

import com.example.solariotmobile.domain.AuthInterceptor
import com.example.solariotmobile.domain.AuthService
import com.example.solariotmobile.domain.TemperatureWebService
import com.example.solariotmobile.domain.TokenAuthenticator
import com.example.solariotmobile.repository.SettingRepository
import com.google.gson.Gson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class NetworkModule {

    @Provides
    @Singleton
    fun provideHttpClient(
        authInterceptor: AuthInterceptor,
        tokenAuthenticator: TokenAuthenticator
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .authenticator(tokenAuthenticator)
            .build()
    }

    /**
     * Client for SSE streams. The server sends a heartbeat every 15 s, so a 60 s read timeout
     * keeps healthy streams open while still detecting dead connections (never use 0 here).
     * It shares the connection pool, the [AuthInterceptor] and the [TokenAuthenticator] of the base client.
     */
    @Provides
    @Singleton
    @SseClient
    fun provideSseHttpClient(client: OkHttpClient): OkHttpClient {
        return client.newBuilder()
            .readTimeout(SSE_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    /** Client of [AuthService]: none of the interceptors of the base client, so no token and no refresh loop. */
    @Provides
    @Singleton
    @AuthClient
    fun provideAuthHttpClient(): OkHttpClient = OkHttpClient.Builder().build()

    @Provides
    fun provideRetrofit(client: OkHttpClient, gson: Gson, settingRepository: SettingRepository): Retrofit {
        val baseUrl = runBlocking { settingRepository.getBaseUrl() }

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .client(client)
            .build()
    }

    @Provides
    fun provideTemperatureWebService(retrofit: Retrofit): TemperatureWebService {
        return retrofit.create(TemperatureWebService::class.java)
    }

    /** Built on each call, like [provideRetrofit], so that it follows a change of server address. */
    @Provides
    fun provideAuthService(
        @AuthClient client: OkHttpClient,
        gson: Gson,
        settingRepository: SettingRepository
    ): AuthService {
        val baseUrl = runBlocking { settingRepository.getBaseUrl() }
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .client(client)
            .build()
            .create(AuthService::class.java)
    }

    private companion object {
        const val SSE_READ_TIMEOUT_SECONDS = 60L
    }
}
