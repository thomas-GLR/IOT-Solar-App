package com.example.solariotmobile.domain.auth

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.solariotmobile.data.auth.AuthTokens
import com.example.solariotmobile.data.auth.TokenResponse
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Base64

/**
 * Holds the token pair: in memory for every request, and on disk (encrypted) only when the user chose
 * "Rester connecté". Both tokens are always written together, in one encrypted value, so the stored
 * pair is never half old, half new.
 *
 * Never log the tokens.
 */
class TokenStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: TokenCipher,
    private val gson: Gson,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val lock = Mutex()

    @Volatile
    private var loaded = false

    @Volatile
    private var tokens: AuthTokens? = null

    /** Whether the current tokens are also written on disk. */
    private var persisted = false

    /** The current tokens, or `null` when logged out. Decrypts the disk copy only once. */
    suspend fun current(): AuthTokens? {
        if (!loaded) lock.withLock { loadLocked() }
        return tokens
    }

    /** Stores the tokens of a login. [persist] = `false` keeps them in memory only. */
    suspend fun save(response: TokenResponse, persist: Boolean) = lock.withLock {
        loadLocked()
        writeLocked(response.toAuthTokens(), persist)
    }

    /** Replaces the pair after a refresh or a password change, keeping the current persistence mode. */
    suspend fun update(response: TokenResponse) = lock.withLock {
        loadLocked()
        writeLocked(response.toAuthTokens(), persisted)
    }

    /** Forgets the tokens, in memory and on disk. */
    suspend fun clear() = lock.withLock {
        tokens = null
        persisted = false
        loaded = true
        withContext(ioDispatcher) { dataStore.edit { it.remove(TOKENS_KEY) } }
    }

    private suspend fun loadLocked() {
        if (loaded) return
        tokens = readFromDisk()
        persisted = tokens != null
        loaded = true
    }

    private suspend fun writeLocked(newTokens: AuthTokens, persist: Boolean) {
        // Memory first: if the app dies before the disk write, the user logs in again (acceptable),
        // but the old refresh token is never used again.
        tokens = newTokens
        persisted = persist
        withContext(ioDispatcher) {
            dataStore.edit { prefs ->
                if (persist) prefs[TOKENS_KEY] = encode(newTokens) else prefs.remove(TOKENS_KEY)
            }
        }
    }

    private suspend fun readFromDisk(): AuthTokens? = withContext(ioDispatcher) {
        val stored = dataStore.data.first()[TOKENS_KEY] ?: return@withContext null
        try {
            decode(stored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Key lost (restore, Keystore reset) or altered data: the session cannot be resumed.
            Log.w(TAG, "Stored tokens cannot be decrypted, they are deleted (${e.javaClass.simpleName})")
            dataStore.edit { it.remove(TOKENS_KEY) }
            null
        }
    }

    private fun encode(value: AuthTokens): String =
        Base64.getEncoder().encodeToString(cipher.encrypt(gson.toJson(value).toByteArray(Charsets.UTF_8)))

    private fun decode(value: String): AuthTokens {
        val json = String(cipher.decrypt(Base64.getDecoder().decode(value)), Charsets.UTF_8)
        val decoded = gson.fromJson(json, AuthTokens::class.java)
        // Gson ignores Kotlin nullability: reject an incomplete pair.
        @Suppress("SENSELESS_COMPARISON")
        require(decoded != null && decoded.accessToken != null && decoded.refreshToken != null) { "Incomplete tokens" }
        return decoded
    }

    private fun TokenResponse.toAuthTokens() = AuthTokens(
        accessToken = token,
        refreshToken = refreshToken,
        accessExpiresAtMillis = if (expiresIn > 0) clock() + expiresIn * 1000 else 0
    )

    /** `true` when the access token is known to be expired (or expires within [marginMillis]). */
    fun isAccessExpired(tokens: AuthTokens, marginMillis: Long = 0): Boolean =
        tokens.accessExpiresAtMillis > 0 && clock() + marginMillis >= tokens.accessExpiresAtMillis

    private companion object {
        const val TAG = "TokenStore"
        val TOKENS_KEY = stringPreferencesKey("tokens")
    }
}
