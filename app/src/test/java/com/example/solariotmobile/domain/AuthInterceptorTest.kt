package com.example.solariotmobile.domain

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.solariotmobile.repository.SettingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AuthInterceptorTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val settings by lazy {
        SettingRepository(PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("settings.preferences_pb").also { it.delete() } })
    }

    @After
    fun tearDown() = scope.cancel()

    /** Sends a request through the interceptor without network and returns what would be sent. */
    private fun sentRequest(): Request {
        var captured: Request? = null
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(settings))
            .addInterceptor { chain ->
                captured = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("".toResponseBody())
                    .build()
            }
            .build()
        client.newCall(Request.Builder().url("http://localhost/temperatures/stream").build()).execute().close()
        return captured!!
    }

    @Test
    fun `sends the access token, not the refresh token`() {
        runBlocking { settings.saveToken(token = "access-jwt", refreshToken = "refresh-jwt") }

        assertEquals("Bearer access-jwt", sentRequest().header("Authorization"))
    }

    @Test
    fun `no header when logged out`() {
        assertNull(sentRequest().header("Authorization"))
    }
}
