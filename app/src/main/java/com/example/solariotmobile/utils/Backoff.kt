package com.example.solariotmobile.utils

private const val INITIAL_RECONNECT_DELAY_MS = 3_000L
private const val MAX_RECONNECT_DELAY_MS = 60_000L

/**
 * Exponential backoff used to reconnect a stream after a network failure:
 * 3 s, 6 s, 12 s, 24 s, 48 s, then 60 s.
 *
 * @param failures number of consecutive failures before this one (0 for the first retry).
 */
fun reconnectDelayMillis(failures: Int): Long {
    val shift = failures.coerceIn(0, 10)
    return (INITIAL_RECONNECT_DELAY_MS shl shift).coerceAtMost(MAX_RECONNECT_DELAY_MS)
}
