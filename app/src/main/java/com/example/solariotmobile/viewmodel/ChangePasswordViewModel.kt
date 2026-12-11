package com.example.solariotmobile.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.solariotmobile.R
import com.example.solariotmobile.domain.auth.SessionManager
import com.example.solariotmobile.repository.AuthRepository
import com.example.solariotmobile.utils.UiText
import com.example.solariotmobile.utils.toUiText
import com.example.solariotmobile.utils.tooManyRequestsMessage
import com.google.gson.Gson
import com.google.gson.JsonObject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.ResponseBody
import javax.inject.Inject

sealed interface ChangePasswordState {
    data object Idle : ChangePasswordState
    data object Loading : ChangePasswordState
    data object Success : ChangePasswordState
    data class Error(val message: UiText) : ChangePasswordState
}

@HiltViewModel
class ChangePasswordViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager,
    private val gson: Gson
) : ViewModel() {

    private val _state = MutableStateFlow<ChangePasswordState>(ChangePasswordState.Idle)
    val state: StateFlow<ChangePasswordState> = _state.asStateFlow()

    fun changePassword(currentPassword: String, newPassword: String, confirmation: String) {
        validate(newPassword, confirmation)?.let {
            _state.value = ChangePasswordState.Error(it)
            return
        }
        viewModelScope.launch {
            _state.value = ChangePasswordState.Loading
            _state.value = try {
                val response = authRepository.changePassword(currentPassword, newPassword)
                val body = response.body()
                when {
                    response.isSuccessful && body != null -> {
                        // Every other session is closed and the current tokens are dead: store the new pair.
                        sessionManager.onTokensRenewed(body)
                        ChangePasswordState.Success
                    }
                    response.code() == 403 -> ChangePasswordState.Error(UiText.Resource(R.string.change_password_wrong_current))
                    response.code() == 429 -> ChangePasswordState.Error(tooManyRequestsMessage(response.headers()))
                    response.code() == 400 -> ChangePasswordState.Error(
                        serverMessage(response.errorBody())?.let { UiText.Dynamic(it) }
                            ?: UiText.Resource(R.string.error_http_no_body, 400)
                    )
                    else -> ChangePasswordState.Error(UiText.Resource(R.string.error_http_no_body, response.code()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ChangePasswordState.Error(e.toUiText())
            }
        }
    }

    /** No password rule on the app side: only a typo check between the two fields. */
    private fun validate(newPassword: String, confirmation: String): UiText? =
        if (newPassword != confirmation) UiText.Resource(R.string.change_password_mismatch) else null

    /** `message` field of the API error body (`{"status", "error", "message"}`). */
    private fun serverMessage(body: ResponseBody?): String? = try {
        body?.string()?.let { gson.fromJson(it, JsonObject::class.java) }
            ?.get("message")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }
}
