package com.example.solariotmobile.repository

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RetryTemperatureStreamTest {

    /** Each collection of the source is one connection, played by the next script. */
    private class ScriptedSource(vararg scripts: suspend FlowCollector<Int>.() -> Unit) {
        private val scripts = scripts.toList()
        var connections = 0
            private set
        private val hang: suspend FlowCollector<Int>.() -> Unit = { awaitCancellation() }
        val flow = flow {
            val script = scripts.getOrElse(connections) { hang }
            connections++
            script()
        }
    }

    @Test
    fun `a normal close reconnects immediately`() = runTest {
        val source = ScriptedSource({ throw StreamClosed() }, { emit(1); awaitCancellation() })
        val received = mutableListOf<Int>()

        backgroundScope.launch { source.flow.retryTemperatureStream().collect { received += it } }
        runCurrent()

        assertEquals(2, source.connections)
        assertEquals(listOf(1), received)
        assertEquals(0, currentTime)
    }

    @Test
    fun `a 401 stops the stream and reaches the collector`() = runTest {
        val source = ScriptedSource({ throw Unauthorized() })

        try {
            source.flow.retryTemperatureStream().collect()
            fail("Unauthorized expected")
        } catch (e: Unauthorized) {
            // expected
        }

        assertEquals(1, source.connections)
    }

    @Test
    fun `network failures reconnect with an exponential backoff`() = runTest {
        val source = ScriptedSource({ throw IOException("down") }, { throw IOException("still down") })

        backgroundScope.launch { source.flow.retryTemperatureStream().collect() }
        runCurrent()
        assertEquals(1, source.connections)

        advanceTimeBy(2_999); runCurrent()
        assertEquals(1, source.connections)
        advanceTimeBy(1); runCurrent()
        assertEquals(2, source.connections)

        advanceTimeBy(5_999); runCurrent()
        assertEquals(2, source.connections)
        advanceTimeBy(1); runCurrent()
        assertEquals(3, source.connections)
    }

    @Test
    fun `the backoff starts again after data is received`() = runTest {
        val source = ScriptedSource(
            { throw IOException("down") },
            { emit(1); throw IOException("down again") }
        )

        backgroundScope.launch { source.flow.retryTemperatureStream().collect() }
        advanceTimeBy(3_000); runCurrent()
        assertEquals(2, source.connections)

        // 3 s again, not 6 s.
        advanceTimeBy(3_000); runCurrent()
        assertEquals(3, source.connections)
    }

    @Test
    fun `other errors are not retried`() = runTest {
        val source = ScriptedSource({ throw IllegalStateException("bug") })

        val error = runCatching { source.flow.retryTemperatureStream().collect() }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertEquals(1, source.connections)
    }
}
