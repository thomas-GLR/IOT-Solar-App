package com.example.solariotmobile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.solariotmobile.domain.auth.SessionEvent
import com.example.solariotmobile.domain.auth.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    private val sessionManager: SessionManager
) : ViewModel() {

    /** Emits when the session ended on its own (refresh token refused): go back to the login screen. */
    val sessionExpired: Flow<SessionEvent.Expired> = sessionManager.events.filterIsInstance()

    /** Revokes the session on the server (`POST /auth/logout`), clears the tokens, then calls [onDone]. */
    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            sessionManager.logout()
            onDone()
        }
    }
}
