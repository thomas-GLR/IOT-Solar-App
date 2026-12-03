package com.example.solariotmobile.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class BackoffTest {
    @Test
    fun `delay doubles from 3 s up to 60 s`() {
        assertEquals(
            listOf(3_000L, 6_000L, 12_000L, 24_000L, 48_000L, 60_000L, 60_000L),
            (0..6).map(::reconnectDelayMillis)
        )
    }

    @Test
    fun `very large failure counts stay at the maximum`() {
        assertEquals(60_000L, reconnectDelayMillis(1_000))
        assertEquals(3_000L, reconnectDelayMillis(-1))
    }
}
