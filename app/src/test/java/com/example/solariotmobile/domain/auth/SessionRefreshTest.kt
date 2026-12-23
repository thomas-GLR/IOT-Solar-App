package com.example.solariotmobile.domain.auth

import com.example.solariotmobile.data.auth.AuthTokens
import com.example.solariotmobile.domain.AuthInterceptor
import com.example.solariotmobile.domain.AuthService
import com.example.solariotmobile.domain.TokenAuthenticator
import com.example.solariotmobile.testutil.preferencesDataStore
import com.example.solariotmobile.testutil.tokenResponse
import com.example.solariotmobile.testutil.tokenStore
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * AUTH_CONTRACT.md §3–§4 end to end: real OkHttp client (interceptor + authenticator), real Retrofit
 * AuthService, fake API.
 */
class SessionRefreshTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val server = MockWebServer()
    private val api = FakeApi()

    private lateinit var tokens: TokenStore
    private lateinit var session: SessionManager
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server.dispatcher = api
        server.start()
        tokens = tokenStore(preferencesDataStore(scope, folder))
        session = SessionManager(tokens) { authService(server.url("/").toString()) }
        client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(tokens))
            .authenticator(TokenAuthenticator(session))
            .build()
        runBlocking { tokens.save(tokenResponse(access = "access-old", refresh = "refresh-old"), persist = true) }
    }

    @After
    fun tearDown() {
        server.close()
        scope.cancel()
    }

    @Test
    fun `a 401 refreshes once with a JSON object body and replays the request with the new token`() {
        val code = get("/temperatures/last-temperatures")

        assertEquals(200, code)
        assertEquals(listOf("""{"refreshToken":"refresh-old"}"""), api.refreshBodies)
        assertEquals("Bearer access-new", api.lastDataAuthorization)
        assertEquals(AuthTokens("access-new", "refresh-new", 1_000_000L + 900_000L), current())
    }

    @Test
    fun `parallel 401s trigger exactly one refresh`() = runBlocking {
        api.refreshDelayMs = 300

        val codes = (1..5).map { async(Dispatchers.IO) { get("/temperatures/last-temperatures") } }.awaitAll()

        assertEquals(List(5) { 200 }, codes)
        assertEquals(1, api.refreshCalls.get())
    }

    @Test
    fun `a refused refresh token clears the tokens and ends the session`() = runBlocking {
        api.refreshStatus = 401
        val events = Collections.synchronizedList(mutableListOf<SessionEvent>())
        val collector = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) { session.events.collect { events += it } }

        val code = get("/temperatures/last-temperatures")

        assertEquals(401, code)
        assertNull(current())
        // The event is emitted before get() returns; give the collector a moment to run.
        repeat(50) { if (events.isEmpty()) Thread.sleep(10) }
        assertEquals(listOf(SessionEvent.Expired), events.toList())
        collector.cancel()
    }

    @Test
    fun `a network error or 429 on refresh keeps the tokens`() {
        api.refreshStatus = 429

        assertEquals(401, get("/temperatures/last-temperatures"))
        assertEquals("refresh-old", current()?.refreshToken)
    }

    @Test
    fun `a 403 never triggers a refresh`() {
        assertEquals(403, get("/forbidden"))
        assertEquals(0, api.refreshCalls.get())
    }

    @Test
    fun `a 401 on an auth endpoint never triggers a refresh`() {
        assertEquals(401, get("/auth/login"))
        assertEquals(0, api.refreshCalls.get())
    }

    @Test
    fun `logout revokes the refresh token on the server, then clears the tokens`() {
        runBlocking { session.logout() }

        assertEquals(listOf("""{"refreshToken":"refresh-old"}"""), api.logoutBodies)
        assertNull(current())
    }

    @Test
    fun `logout clears the tokens even when the server cannot be reached`() {
        server.close()

        runBlocking { session.logout() }

        assertNull(current())
    }

    private fun get(path: String): Int =
        client.newCall(Request.Builder().url(server.url(path)).build()).execute().use { it.code }

    private fun current() = runBlocking { tokens.current() }

    private fun authService(baseUrl: String): AuthService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .addConverterFactory(GsonConverterFactory.create(Gson()))
        .client(OkHttpClient())
        .build()
        .create(AuthService::class.java)

    /** Accepts only `access-new`; `/auth/refresh` swaps `refresh-old` for the new pair. */
    private class FakeApi : Dispatcher() {
        val refreshCalls = AtomicInteger()
        val refreshBodies: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val logoutBodies: MutableList<String> = Collections.synchronizedList(mutableListOf())
        @Volatile var refreshStatus = 200
        @Volatile var refreshDelayMs = 0L
        @Volatile var lastDataAuthorization: String? = null

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.url.encodedPath
            val body = request.body?.utf8().orEmpty()
            return when (path) {
                "/auth/refresh" -> {
                    refreshCalls.incrementAndGet()
                    refreshBodies += body
                    Thread.sleep(refreshDelayMs)
                    if (refreshStatus != 200) json(refreshStatus, """{"status":$refreshStatus}""")
                    else json(200, """{"token":"access-new","refreshToken":"refresh-new","type":"Bearer","expiresIn":900,"refreshExpiresIn":2592000,"username":"alice"}""")
                }
                "/auth/logout" -> {
                    logoutBodies += body
                    MockResponse.Builder().code(204).build()
                }
                "/auth/login" -> json(401, """{"status":401}""")
                "/forbidden" -> json(403, """{"status":403}""")
                else -> {
                    val authorization = request.headers["Authorization"]
                    if (authorization == "Bearer access-new") {
                        lastDataAuthorization = authorization
                        json(200, "[]")
                    } else {
                        MockResponse.Builder().code(401).addHeader("WWW-Authenticate", "Bearer").build()
                    }
                }
            }
        }

        private fun json(code: Int, body: String) = MockResponse.Builder()
            .code(code)
            .addHeader("Content-Type", "application/json")
            .body(body)
            .build()
    }
}
