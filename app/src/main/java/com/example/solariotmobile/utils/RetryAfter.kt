package com.example.solariotmobile.utils

import com.example.solariotmobile.R
import okhttp3.Headers

/**
 * Message for a 429 answer: "try again in N min" from the `Retry-After` header (seconds),
 * or a generic message when the header is missing or is not a number of seconds.
 */
fun tooManyRequestsMessage(headers: Headers): UiText {
    val seconds = headers["Retry-After"]?.trim()?.toLongOrNull()?.takeIf { it > 0 }
        ?: return UiText.Resource(R.string.error_too_many_attempts_later)
    val minutes = (seconds + 59) / 60
    return UiText.Resource(R.string.error_too_many_attempts, minutes)
}
