package com.example.solariotmobile.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkUtilsTest {
    @Test
    fun `blank settings use https, localhost and port 8080`() {
        assertEquals("https://localhost:8080", NetworkUtils.buildBaseUrl("", "", ""))
    }

    @Test
    fun `ip address keeps its port`() {
        assertEquals("https://192.168.1.10:3000", NetworkUtils.buildBaseUrl("https", "192.168.1.10", "3000"))
    }

    @Test
    fun `domain name ignores the port`() {
        assertEquals("https://solar.example.com", NetworkUtils.buildBaseUrl("https", "solar.example.com", "8080"))
    }

    @Test
    fun `http is refused when cleartext is not allowed`() {
        assertFalse(NetworkUtils.isProtocolAllowed("http", cleartextAllowed = false))
        assertTrue(NetworkUtils.isProtocolAllowed("https", cleartextAllowed = false))
        assertTrue(NetworkUtils.isProtocolAllowed("http", cleartextAllowed = true))
        assertFalse(NetworkUtils.isProtocolAllowed("ftp", cleartextAllowed = true))
    }
}
