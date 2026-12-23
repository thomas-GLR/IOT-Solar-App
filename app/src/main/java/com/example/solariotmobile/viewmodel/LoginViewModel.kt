package com.example.solariotmobile.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.solariotmobile.R
import com.example.solariotmobile.domain.auth.SessionManager
import com.example.solariotmobile.repository.AuthRepository
import com.example.solariotmobile.utils.UiText
import com.example.solariotmobile.utils.toUiText
import com.example.solariotmobile.utils.tooManyRequestsMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager
): ViewModel() {

    private val _loginState = MutableStateFlow<LoginState>(LoginState.Idle)
    val loginState: StateFlow<LoginState> = _loginState

    /**
     * @param stayConnected `true`: the tokens are stored (encrypted) and the session resumes at the next launch.
     * `false`: they stay in memory only. The password is never stored.
     */
    fun login(username: String, password: String, stayConnected: Boolean) {
        viewModelScope.launch {
            _loginState.value = LoginState.Loading
            _loginState.value = try {
                val response = authRepository.login(username, password)
                val body = response.body()
                when {
                    response.isSuccessful && body != null -> {
                        sessionManager.onLogin(body, persist = stayConnected)
                        if (isPendingValidation()) {
                            // Every data endpoint would answer 403: say why instead, and close the session.
                            sessionManager.logout()
                            LoginState.Error(UiText.Resource(R.string.login_error_pending_validation))
                        } else {
                            LoginState.Success
                        }
                    }
                    response.code() == 401 -> LoginState.Error(UiText.Resource(R.string.login_error_invalid_credentials))
                    response.code() == 429 -> LoginState.Error(tooManyRequestsMessage(response.headers()))
                    else -> LoginState.Error(UiText.Resource(R.string.login_error_http, response.code(), response.message()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LoginState.Error(e.toUiText())
            }
        }
    }

    /** `GET /users/me`. Any failure lets the user in: the data screens will show the real error. */
    private suspend fun isPendingValidation(): Boolean = try {
        authRepository.getMe().body()?.isPendingValidation == true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Cannot read the user roles (${e.javaClass.simpleName})")
        false
    }

    fun resetState() {
        _loginState.value = LoginState.Idle
    }

    private companion object {
        const val TAG = "LoginViewModel"
    }
}

sealed class LoginState {
    data object Idle : LoginState()
    data object Loading : LoginState()
    data object Success : LoginState()
    data class Error(val message: UiText) : LoginState()
}
