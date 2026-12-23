package com.example.solariotmobile.testutil

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.example.solariotmobile.data.auth.TokenResponse
import com.example.solariotmobile.domain.auth.TokenCipher
import com.example.solariotmobile.domain.auth.TokenStore
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import org.junit.rules.TemporaryFolder
import java.security.GeneralSecurityException

/**
 * JVM tests have no Android Keystore: reversible XOR "cipher" that still proves the stored bytes are not
 * the plain JSON. [failDecrypt] simulates a lost key.
 */
class FakeTokenCipher : TokenCipher {
    var failDecrypt = false

    override fun encrypt(plaintext: ByteArray) = ByteArray(plaintext.size) { (plaintext[it].toInt() xor KEY).toByte() }

    override fun decrypt(ciphertext: ByteArray): ByteArray {
        if (failDecrypt) throw GeneralSecurityException("decryption failed")
        return encrypt(ciphertext)
    }

    private companion object {
        const val KEY = 0x5A
    }
}

fun preferencesDataStore(scope: CoroutineScope, folder: TemporaryFolder, name: String = "auth"): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("$name.preferences_pb").also { it.delete() } }

fun tokenStore(
    dataStore: DataStore<Preferences>,
    cipher: TokenCipher = FakeTokenCipher(),
    clock: () -> Long = { 1_000_000L }
) = TokenStore(dataStore, cipher, Gson(), clock = clock)

fun tokenResponse(access: String, refresh: String, expiresIn: Long = 900) =
    TokenResponse(token = access, refreshToken = refresh, type = "Bearer", expiresIn = expiresIn, refreshExpiresIn = 2_592_000)
