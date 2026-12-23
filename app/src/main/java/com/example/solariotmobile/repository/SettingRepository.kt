package com.example.solariotmobile.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.solariotmobile.BuildConfig
import com.example.solariotmobile.utils.NetworkUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SettingRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {

    private companion object {
        val SERVER_ADDRESS = stringPreferencesKey("server_address")
        val SERVER_PORT = stringPreferencesKey("server_port")
        val NETWORK_PROTOCOL = stringPreferencesKey("network_protocol")

        /** Written in plain text by older versions of the app: deleted by [deleteLegacySecrets]. */
        val LEGACY_SECRET_KEYS = listOf("jwt_token", "jwt_refresh_token", "username", "password")
            .map { stringPreferencesKey(it) }
    }

    val getServerAddress: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[SERVER_ADDRESS] ?: ""
        }

    val getServerPort: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[SERVER_PORT] ?: ""
        }

    val getNetworkProtocol: Flow<String> = dataStore.data
        .map { preferences ->
            preferences[NETWORK_PROTOCOL] ?: NetworkUtils.DEFAULT_PROTOCOL
        }

    /**
     * @return the server base URL built from the saved settings, e.g. `http://192.168.1.10:8080`.
     */
    suspend fun getBaseUrl(): String = NetworkUtils.buildBaseUrl(
        // Release builds are HTTPS only, even if an older version saved "http".
        protocol = getNetworkProtocol.first()
            .takeIf { NetworkUtils.isProtocolAllowed(it, cleartextAllowed = BuildConfig.DEBUG) }
            ?: NetworkUtils.DEFAULT_PROTOCOL,
        address = getServerAddress.first(),
        port = getServerPort.first()
    )

    suspend fun saveServerSettings(
        serverAddress: String,
        serverPort: String,
        networkProtocol: String
    ) {
        dataStore.edit { preferences ->
            preferences[SERVER_ADDRESS] = serverAddress
            preferences[SERVER_PORT] = serverPort
            preferences[NETWORK_PROTOCOL] = networkProtocol
        }
    }

    /**
     * Older versions stored the tokens and the password in plain text in this file (and in backups).
     * Tokens now live encrypted in [com.example.solariotmobile.domain.auth.TokenStore]; the password is never stored.
     */
    suspend fun deleteLegacySecrets() {
        dataStore.edit { prefs -> LEGACY_SECRET_KEYS.forEach { prefs.remove(it) } }
    }
}
