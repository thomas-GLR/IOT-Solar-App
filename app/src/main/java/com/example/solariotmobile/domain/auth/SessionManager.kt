package com.example.solariotmobile.domain.auth

import android.util.Log
import com.example.solariotmobile.data.auth.RefreshTokenRequest
import com.example.solariotmobile.data.auth.TokenResponse
import com.example.solariotmobile.domain.AuthService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

sealed interface SessionEvent {
    /** The session is over (refresh token refused): tokens are cleared, the user must log in again. */
    data object Expired : SessionEvent
}

sealed interface RefreshResult {
    data class Success(val accessToken: String) : RefreshResult

    /** The refresh token was refused: tokens cleared and [SessionEvent.Expired] emitted. */
    data object Expired : RefreshResult

    /** Network error, 429 or 5xx: the tokens are kept, the call can be retried later. */
    data object Unavailable : RefreshResult
}

/**
 * The only place that refreshes or ends the session (AUTH_CONTRACT.md §4).
 *
 * Refresh tokens are single use and the server revokes the whole session when one is presented twice,
 * so every caller (OkHttp authenticator for REST and SSE, splash screen) goes through one [Mutex].
 */
@Singleton
class SessionManager @Inject constructor(
    private val tokenStore: TokenStore,
    private val authService: Provider<AuthService>
) {
    private val mutex = Mutex()

    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    suspend fun onLogin(response: TokenResponse, persist: Boolean) = tokenStore.save(response, persist)

    /** New tokens returned by `PUT /users/me/password`: the previous ones are already dead. */
    suspend fun onTokensRenewed(response: TokenResponse) = mutex.withLock { tokenStore.update(response) }

    /**
     * @param failedAccessToken the access token of the request that got a 401 (`null` if it had none).
     * If another caller refreshed meanwhile, its token is returned without calling the server.
     */
    suspend fun refresh(failedAccessToken: String?): RefreshResult {
        mutex.withLock { return refreshLocked(failedAccessToken) }
    }

    private suspend fun refreshLocked(failedAccessToken: String?): RefreshResult {
        val stored = tokenStore.current() ?: return RefreshResult.Expired
        if (stored.accessToken != failedAccessToken) return RefreshResult.Success(stored.accessToken)

        val response = try {
            authService.get().refresh(RefreshTokenRequest(stored.refreshToken))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Refresh failed, tokens kept (${e.javaClass.simpleName})")
            return RefreshResult.Unavailable
        }

        val body = response.body()
        return when {
            response.isSuccessful && body != null -> {
                // Stored before being used: the old refresh token is dead from now on.
                tokenStore.update(body)
                RefreshResult.Success(body.token)
            }
            // 401: unknown, expired, revoked or reused. 400: refresh token rejected as invalid.
            response.code() == 401 || response.code() == 400 -> {
                Log.i(TAG, "Refresh token refused (HTTP ${response.code()}), session ended")
                expireLocked()
                RefreshResult.Expired
            }
            else -> {
                Log.w(TAG, "Refresh unavailable (HTTP ${response.code()}), tokens kept")
                RefreshResult.Unavailable
            }
        }
    }

    /** Ends the session after a 401 that a refresh cannot fix. */
    suspend fun expire() = mutex.withLock { expireLocked() }

    /**
     * Ends the session of this device: `POST /auth/logout` (errors ignored), then the tokens are cleared.
     * Bounded by [LOGOUT_TIMEOUT_MS] so an unreachable server never blocks the logout.
     */
    suspend fun logout() = mutex.withLock {
        val refreshToken = tokenStore.current()?.refreshToken
        if (refreshToken != null) {
            withTimeoutOrNull(LOGOUT_TIMEOUT_MS) {
                try {
                    authService.get().logout(RefreshTokenRequest(refreshToken))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Logout call failed, tokens cleared anyway (${e.javaClass.simpleName})")
                }
            }
        }
        tokenStore.clear()
    }

    private suspend fun expireLocked() {
        tokenStore.clear()
        _events.tryEmit(SessionEvent.Expired)
    }

    private companion object {
        const val TAG = "SessionManager"
        const val LOGOUT_TIMEOUT_MS = 5_000L
    }
}
