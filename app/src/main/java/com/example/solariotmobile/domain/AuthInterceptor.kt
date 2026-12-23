package com.example.solariotmobile.domain

import com.example.solariotmobile.domain.auth.TokenStore
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

class AuthInterceptor @Inject constructor(
    private val tokenStore: TokenStore
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header("Authorization") != null) return chain.proceed(original)

        // Read on every request so each (re)connection uses the latest access token (in-memory after the first read).
        val token = runBlocking { tokenStore.current() }?.accessToken ?: return chain.proceed(original)

        return chain.proceed(
            original.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        )
    }
}
