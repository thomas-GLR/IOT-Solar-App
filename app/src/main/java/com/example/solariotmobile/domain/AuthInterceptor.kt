package com.example.solariotmobile.domain

import com.example.solariotmobile.repository.SettingRepository
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

class AuthInterceptor @Inject constructor(
    private val settingRepository: SettingRepository
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        // Read on every request so each (re)connection uses the latest access token.
        val token = runBlocking { settingRepository.getToken() }
        val request = chain.request().newBuilder()

        token?.let {
            request.addHeader("Authorization", "Bearer $it")
        }

        return chain.proceed(request.build())
    }
}
