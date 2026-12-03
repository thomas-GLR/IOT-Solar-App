package com.example.solariotmobile.repository

import android.util.Log
import com.example.solariotmobile.data.TemperatureDto
import com.example.solariotmobile.di.SseClient
import com.example.solariotmobile.utils.reconnectDelayMillis
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException
import java.lang.reflect.Type
import javax.inject.Inject

/** The server ended the stream normally (e.g. its 10-minute lifetime): reconnect immediately. */
class StreamClosed : IOException("SSE stream closed by the server")

/** The server refused the token, even after a refresh: never retry, the user must log in again. */
class Unauthorized : IOException("SSE stream unauthorized (401)")

/**
 * Live "last temperatures" of every reading device.
 * We use an interface for tests as in tests, the constructor is called directly with the fake.
 * The ViewModel only sees the interface, so it works the same way with either one.
 */
interface TemperatureStream {
    /**
     * Emits the latest reading of every device: once right after each (re)connection, then after
     * every new reading saved by the server. Reconnects on its own after a close or a network
     * failure, and fails with [Unauthorized] when the session is no longer valid.
     */
    fun temperatureUpdates(): Flow<List<TemperatureDto>>
}

class SseTemperatureStream @Inject constructor(
    private val settings: SettingRepository,
    @SseClient private val client: OkHttpClient,
    private val gson: Gson
) : TemperatureStream {

    override fun temperatureUpdates(): Flow<List<TemperatureDto>> = connect().retryTemperatureStream()

    /** One SSE connection. Completes exceptionally when the connection ends, whatever the reason. */
    private fun connect(): Flow<List<TemperatureDto>> = callbackFlow {
        // Read on every (re)connection: the server address may have changed. The access token is
        // added by AuthInterceptor on each request, so it is always the latest one.
        val request = Request.Builder()
            .url("${settings.getBaseUrl()}/temperatures/stream")
            .header("Accept", "text/event-stream")
            .build()

        val source = EventSources.createFactory(client).newEventSource(request, object : EventSourceListener() {
            override fun onOpen(eventSource: EventSource, response: Response) {
                Log.i(TAG, "Temperature stream connected")
            }

            // ":heartbeat" comments are never passed to onEvent by OkHttp-sse.
            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                if (type != EVENT_LAST_TEMPERATURES) return
                try {
                    trySend(parseLastTemperatures(gson, data))
                } catch (e: JsonParseException) {
                    Log.w(TAG, "Invalid '$EVENT_LAST_TEMPERATURES' payload", e)
                }
            }

            override fun onClosed(eventSource: EventSource) {
                close(StreamClosed())
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                close(
                    if (response?.code == 401) Unauthorized()
                    else IOException("Temperature stream failed (HTTP ${response?.code})", t)
                )
            }
        })

        awaitClose { source.cancel() }
    }

    private companion object {
        const val TAG = "SseTemperatureStream"
        const val EVENT_LAST_TEMPERATURES = "last-temperatures"
    }
}

private val temperatureListType: Type = object : TypeToken<List<TemperatureDto>>() {}.type

/**
 * Parses the payload of a `last-temperatures` event (same shape as `GET /temperatures/last-temperatures`).
 *
 * @throws JsonParseException if the payload is not a valid temperature list.
 */
internal fun parseLastTemperatures(gson: Gson, data: String): List<TemperatureDto> =
    gson.fromJson<List<TemperatureDto>?>(data, temperatureListType)
        ?: throw JsonParseException("Empty '$data' payload")

/**
 * Reconnection rules of the temperature stream (OkHttp-sse never reconnects on its own):
 * - [StreamClosed]: reconnect immediately;
 * - [Unauthorized] or any non-network error: stop and rethrow to the collector;
 * - other [IOException]: reconnect after an exponential backoff, reset once data is received again.
 *
 * Unlike `retryWhen`, the attempt counter goes back to 0 after a successful emission.
 */
internal fun <T> Flow<T>.retryTemperatureStream(
    delayFor: (failures: Int) -> Long = ::reconnectDelayMillis
): Flow<T> = flow {
    var failures = 0
    while (true) {
        try {
            collect { value ->
                failures = 0
                emit(value)
            }
            // The upstream completed without error: treat it as a normal close.
        } catch (e: Unauthorized) {
            throw e
        } catch (e: StreamClosed) {
            Log.i("TemperatureStreamRetry", "Stream closed by the server, reconnecting")
        } catch (e: IOException) {
            val wait = delayFor(failures++)
            Log.w("TemperatureStreamRetry", "Stream failed, reconnecting in $wait ms", e)
            delay(wait)
        }
    }
}
