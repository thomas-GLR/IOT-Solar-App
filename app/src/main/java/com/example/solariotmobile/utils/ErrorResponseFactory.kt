package com.example.solariotmobile.utils

import com.example.solariotmobile.R
import okhttp3.ResponseBody

object ErrorResponseFactory {
    /**
     * Message for a failed call to a protected endpoint. A 401 reaching this point means the refresh failed:
     * the session is over (the navigation to the login screen is triggered by SessionManager).
     */
    fun createErrorMessage(code: Int, responseBody: ResponseBody?): UiText {
        if (code == 401) return UiText.Resource(R.string.error_session_expired)
        if (code == 403) return UiText.Resource(R.string.error_forbidden)

        val body = responseBody?.string()?.takeIf { it.isNotBlank() }
        return if (body != null) {
            UiText.Resource(R.string.error_http, code, body)
        } else {
            UiText.Resource(R.string.error_http_no_body, code)
        }
    }
}
