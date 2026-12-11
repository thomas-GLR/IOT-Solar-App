package com.example.solariotmobile.viewmodel

import androidx.lifecycle.ViewModel
import com.example.solariotmobile.domain.auth.RefreshResult
import com.example.solariotmobile.domain.auth.SessionManager
import com.example.solariotmobile.domain.auth.TokenStore
import com.example.solariotmobile.repository.SettingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

enum class StartDestination { Login, Main }

@HiltViewModel
class SplashScreenViewModel @Inject constructor(
    private val tokenStore: TokenStore,
    private val sessionManager: SessionManager,
    private val settingRepository: SettingRepository
) : ViewModel() {

    /**
     * Resumes the stored session, if any, without any password: the refresh token is enough.
     * A known-expired access token is refreshed here (through the shared lock); on a network error the
     * app still opens, and the OkHttp authenticator will refresh on the first 401.
     */
    suspend fun resume(): StartDestination {
        settingRepository.deleteLegacySecrets()

        val tokens = tokenStore.current() ?: return StartDestination.Login
        if (!tokenStore.isAccessExpired(tokens)) return StartDestination.Main

        return when (sessionManager.refresh(tokens.accessToken)) {
            is RefreshResult.Success, RefreshResult.Unavailable -> StartDestination.Main
            RefreshResult.Expired -> StartDestination.Login
        }
    }
}
