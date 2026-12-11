package com.example.solariotmobile.domain

import com.example.solariotmobile.domain.auth.RefreshResult
import com.example.solariotmobile.domain.auth.SessionManager
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject

/**
 * Called by OkHttp on a 401 (REST calls and SSE connections): refreshes the session once, then replays
 * the request once with the new access token. Never on a 403 (missing role: a refresh would not help)
 * and never for `/auth/...` calls.
 */
class TokenAuthenticator @Inject constructor(
    private val sessionManager: SessionManager
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.code != 401) return null
        // Already replayed once with a refreshed token: give up instead of looping.
        if (response.priorResponse != null) return null
        if (response.request.url.encodedPath.startsWith("/auth/")) return null

        val failedToken = response.request.header(AUTHORIZATION)?.removePrefix(BEARER)
        // OkHttp calls authenticators on its own background threads, blocking is expected here.
        val result = runBlocking { sessionManager.refresh(failedToken) }

        return (result as? RefreshResult.Success)?.let {
            response.request.newBuilder()
                .header(AUTHORIZATION, BEARER + it.accessToken)
                .build()
        }
    }

    private companion object {
        const val AUTHORIZATION = "Authorization"
        const val BEARER = "Bearer "
    }
}
