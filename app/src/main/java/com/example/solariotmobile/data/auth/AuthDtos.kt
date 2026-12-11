package com.example.solariotmobile.data.auth

/**
 * `AuthResponse` of the API (login, refresh, password change). Both tokens are opaque to the app:
 * the access token is a JWT that must never be parsed client-side.
 */
data class TokenResponse(
    val token: String,
    val refreshToken: String,
    val type: String? = null,
    /** Lifetime of [token], in seconds. */
    val expiresIn: Long = 0,
    /** Lifetime of [refreshToken], in seconds. */
    val refreshExpiresIn: Long = 0,
    val username: String? = null
)

/** Body of `POST /auth/refresh` and `POST /auth/logout`: always a JSON object, never a bare string. */
data class RefreshTokenRequest(val refreshToken: String)

data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)

/** `GET /users/me`. */
data class UserMeDto(val username: String, val roles: List<String> = emptyList()) {
    /** A freshly registered account: every data endpoint answers 403 until an admin promotes it. */
    val isPendingValidation: Boolean get() = roles.isNotEmpty() && roles.all { it == ROLE_NEW }

    private companion object {
        const val ROLE_NEW = "ROLE_NEW"
    }
}

/** The token pair stored on the device, always written together (one encrypted blob). */
data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
    /** Epoch millis after which [accessToken] is expired. 0 when unknown. */
    val accessExpiresAtMillis: Long = 0
)
