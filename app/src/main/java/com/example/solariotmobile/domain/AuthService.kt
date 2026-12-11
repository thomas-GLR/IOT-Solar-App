package com.example.solariotmobile.domain

import com.example.solariotmobile.data.auth.LoginDto
import com.example.solariotmobile.data.auth.RefreshTokenRequest
import com.example.solariotmobile.data.auth.TokenResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Public `/auth/...` endpoints. Served by a dedicated OkHttp client without [AuthInterceptor] nor
 * [TokenAuthenticator]: these calls never carry an access token and a 401 on them never triggers a refresh.
 */
interface AuthService {

    @POST("auth/login")
    suspend fun login(@Body loginDto: LoginDto): Response<TokenResponse>

    @POST("auth/refresh")
    suspend fun refresh(@Body request: RefreshTokenRequest): Response<TokenResponse>

    /** Always answers 204 (idempotent), even with an expired access token. */
    @POST("auth/logout")
    suspend fun logout(@Body request: RefreshTokenRequest): Response<Unit>
}
