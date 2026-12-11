package com.example.solariotmobile.utils

import java.net.InetAddress

object NetworkUtils {

    const val DEFAULT_PROTOCOL = "https"
    const val CLEARTEXT_PROTOCOL = "http"
    const val DEFAULT_ADDRESS = "localhost"
    const val DEFAULT_PORT = "8080"

    fun isValidIpAddress(ip: String): Boolean {
        return try {
            val address = InetAddress.getByName(ip)
            address.hostAddress == ip && address is java.net.Inet4Address
        } catch (e: Exception) {
            false
        }
    }

    fun isValidPort(port: String): Boolean {
        val portNumber = port.toIntOrNull() ?: return false
        return portNumber in 0..65535
    }

    fun isDomainName(domainName: String): Boolean {
        val domainPattern = Regex("^(?!-)[A-Za-z0-9-]+(\\.[A-Za-z0-9]+)*(\\.[A-Za-z]{2,})$")
        return domainPattern.matches(domainName)
    }

    /**
     * @param serverAddress server IP or domain name.
     * @param serverPort the server port, can be empty if serverAddress is a domain name.
     * @return the server URL.
     */
    fun getServerUrl(serverAddress: String, serverPort: String): String {
        return if (isDomainName(serverAddress)) serverAddress else "${serverAddress}:${serverPort}"
    }

    /**
     * Cleartext `http://` is only for the local development API: release builds reach the API through
     * HTTPS only (see also res/xml/network_security_config.xml).
     */
    fun isProtocolAllowed(protocol: String, cleartextAllowed: Boolean): Boolean =
        protocol == DEFAULT_PROTOCOL || (cleartextAllowed && protocol == CLEARTEXT_PROTOCOL)

    /**
     * Builds the server base URL (without trailing slash), applying the defaults for blank values.
     */
    fun buildBaseUrl(protocol: String, address: String, port: String): String {
        val safeProtocol = protocol.ifBlank { DEFAULT_PROTOCOL }
        val safeAddress = address.ifBlank { DEFAULT_ADDRESS }
        val safePort = port.ifBlank { DEFAULT_PORT }
        return "$safeProtocol://${getServerUrl(safeAddress, safePort)}"
    }
}
