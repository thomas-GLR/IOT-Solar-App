package com.example.solariotmobile.utils

import android.util.Log
import com.example.solariotmobile.R
import java.io.IOException
import java.net.SocketTimeoutException

private const val TAG = "ErrorMapper"

/**
 * Maps an exception to a user-facing message. The technical details are only logged.
 */
fun Throwable.toUiText(): UiText {
    Log.w(TAG, "Request failed", this)
    return when (this) {
        is SocketTimeoutException -> UiText.Resource(R.string.error_timeout)
        is IOException -> UiText.Resource(R.string.error_network)
        else -> UiText.Resource(R.string.error_unknown)
    }
}
