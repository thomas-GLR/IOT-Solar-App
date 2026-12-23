package com.example.solariotmobile.domain.auth

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager

/** Encrypts the tokens before they are written to disk. */
interface TokenCipher {
    fun encrypt(plaintext: ByteArray): ByteArray

    /** @throws java.security.GeneralSecurityException if the data cannot be decrypted (key lost, data altered). */
    fun decrypt(ciphertext: ByteArray): ByteArray
}

/**
 * AES-256-GCM (Tink AEAD). The keyset is stored in the `auth_keyset` SharedPreferences, itself encrypted
 * by a master key that never leaves the Android Keystore. Neither is backed up (see data_extraction_rules.xml):
 * after a restore on another device the tokens cannot be decrypted and the user simply logs in again.
 */
class TinkTokenCipher(private val context: Context) : TokenCipher {

    // Created on first use: the Keystore call is slow, and TokenStore always calls it off the main thread.
    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS_FILE)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    override fun encrypt(plaintext: ByteArray): ByteArray = aead.encrypt(plaintext, ASSOCIATED_DATA)

    override fun decrypt(ciphertext: ByteArray): ByteArray = aead.decrypt(ciphertext, ASSOCIATED_DATA)

    private companion object {
        const val KEYSET_NAME = "auth_tokens_keyset"
        const val KEYSET_PREFS_FILE = "auth_keyset"
        const val MASTER_KEY_URI = "android-keystore://iot_solar_token_master_key"
        val ASSOCIATED_DATA = "iot-solar-auth-tokens".toByteArray()
    }
}
