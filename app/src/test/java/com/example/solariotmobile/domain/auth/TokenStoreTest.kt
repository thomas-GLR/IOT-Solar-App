package com.example.solariotmobile.domain.auth

import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.solariotmobile.testutil.FakeTokenCipher
import com.example.solariotmobile.testutil.preferencesDataStore
import com.example.solariotmobile.testutil.tokenResponse
import com.example.solariotmobile.testutil.tokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TokenStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val dataStore by lazy { preferencesDataStore(scope, folder) }
    private val tokensKey = stringPreferencesKey("tokens")

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun `persisted tokens are encrypted on disk and read back by a new instance`() = runBlocking {
        tokenStore(dataStore).save(tokenResponse("access-1", "refresh-1"), persist = true)

        val raw = dataStore.data.first()[tokensKey]!!
        assertFalse(raw.contains("refresh-1"))
        assertFalse(String(java.util.Base64.getDecoder().decode(raw)).contains("refresh-1"))
        assertEquals("refresh-1", tokenStore(dataStore).current()?.refreshToken)
    }

    @Test
    fun `without stay connected nothing is written to disk`() = runBlocking {
        val store = tokenStore(dataStore)
        store.save(tokenResponse("access-1", "refresh-1"), persist = false)

        assertEquals("access-1", store.current()?.accessToken)
        assertNull(dataStore.data.first()[tokensKey])
        assertNull(tokenStore(dataStore).current())
    }

    @Test
    fun `a refresh replaces the whole pair and keeps the persistence mode`() = runBlocking {
        val store = tokenStore(dataStore)
        store.save(tokenResponse("access-1", "refresh-1"), persist = true)
        store.update(tokenResponse("access-2", "refresh-2"))

        val reloaded = tokenStore(dataStore).current()
        assertEquals("access-2", reloaded?.accessToken)
        assertEquals("refresh-2", reloaded?.refreshToken)
    }

    @Test
    fun `undecryptable tokens are deleted and the user is logged out`() = runBlocking {
        tokenStore(dataStore).save(tokenResponse("access-1", "refresh-1"), persist = true)

        val store = tokenStore(dataStore, FakeTokenCipher().apply { failDecrypt = true })

        assertNull(store.current())
        assertNull(dataStore.data.first()[tokensKey])
    }

    @Test
    fun `clear removes the tokens from memory and disk`() = runBlocking {
        val store = tokenStore(dataStore)
        store.save(tokenResponse("access-1", "refresh-1"), persist = true)
        store.clear()

        assertNull(store.current())
        assertNull(dataStore.data.first()[tokensKey])
    }

    @Test
    fun `expiry is computed from expiresIn`() = runBlocking {
        var now = 1_000_000L
        val store = tokenStore(dataStore, clock = { now })
        store.save(tokenResponse("access-1", "refresh-1", expiresIn = 900), persist = false)
        val tokens = store.current()!!

        assertFalse(store.isAccessExpired(tokens))
        now += 900_000
        assertTrue(store.isAccessExpired(tokens))
    }
}
