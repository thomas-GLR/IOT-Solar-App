package com.example.solariotmobile.viewmodel

import com.example.solariotmobile.R
import com.example.solariotmobile.data.AggregationType
import com.example.solariotmobile.data.ReadingDeviceName.BOTTOM
import com.example.solariotmobile.data.ReadingDeviceName.MIDDLE
import com.example.solariotmobile.data.ReadingDeviceName.TOP
import com.example.solariotmobile.repository.Unauthorized
import com.example.solariotmobile.testutil.FakeTemperatureStream
import com.example.solariotmobile.testutil.FakeTemperatureWebService
import com.example.solariotmobile.testutil.MainDispatcherRule
import com.example.solariotmobile.testutil.asRepository
import com.example.solariotmobile.testutil.temperature
import com.example.solariotmobile.utils.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.Response
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class LastTemperaturesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val stream = FakeTemperatureStream()
    private val webService = FakeTemperatureWebService()
    // Lazy: viewModelScope must be created after MainDispatcherRule has replaced Dispatchers.Main.
    private val viewModel by lazy { LastTemperaturesViewModel(webService.asRepository(), stream) }

    private val dayStart = LocalDateTime.of(2026, 12, 6, 0, 0)
    private val dayEnd = dayStart.plusDays(1)
    private fun at(hour: Int, minute: Int = 0, second: Int = 0) = dayStart.withHour(hour).withMinute(minute).withSecond(second)

    /** The 3 devices, all read at [date]. */
    private fun cycle(date: LocalDateTime) = listOf(temperature(TOP, date), temperature(MIDDLE, date), temperature(BOTTOM, date))

    /** Collects both flows like the screen does. */
    private fun TestScope.showScreen() = backgroundScope.launch {
        launch { viewModel.lastTemperatures.collect {} }
        launch { viewModel.evolution.collect {} }
    }

    private fun TestScope.selectToday() {
        viewModel.fetchTemperatures(AggregationType.DAYS, dayStart, dayEnd)
        runCurrent()
    }

    @Test
    fun `loading until the first event, then shows its payload sorted without any API call`() = runTest(mainDispatcherRule.dispatcher) {
        showScreen()
        runCurrent()
        assertEquals(LastTemperaturesUiState.Loading, viewModel.lastTemperatures.value)

        stream.send(listOf(temperature(TOP, at(10)), temperature(BOTTOM, at(10)), temperature(MIDDLE, at(10))))
        runCurrent()

        val state = viewModel.lastTemperatures.value as LastTemperaturesUiState.Success
        assertEquals(listOf(BOTTOM, MIDDLE, TOP), state.temperatures.map { it.readingDeviceName })
        assertEquals(0, webService.lastTemperaturesCalls)
    }

    @Test
    fun `the screen opens a single stream connection`() = runTest(mainDispatcherRule.dispatcher) {
        showScreen()
        runCurrent()

        assertEquals(1, stream.connections)
    }

    @Test
    fun `the stream closes 5 s after the screen stops collecting`() = runTest(mainDispatcherRule.dispatcher) {
        val screen = showScreen()
        runCurrent()
        screen.cancel()

        advanceTimeBy(4_999); runCurrent()
        assertEquals(1, stream.activeConnections)
        advanceTimeBy(2); runCurrent()
        assertEquals(0, stream.activeConnections)
    }

    @Test
    fun `readings arriving close together refresh the chart once, after 3 s of silence`() = runTest(mainDispatcherRule.dispatcher) {
        showScreen()
        runCurrent()
        selectToday()
        assertEquals(1, webService.temperaturesCalls.size)

        stream.send(listOf(temperature(TOP, at(10, 0, 1))))
        advanceTimeBy(1_000)
        stream.send(listOf(temperature(TOP, at(10, 0, 1)), temperature(MIDDLE, at(10, 0, 2))))
        advanceTimeBy(1_000)
        stream.send(cycle(at(10, 0, 3)))

        advanceTimeBy(2_999); runCurrent()
        assertEquals(1, webService.temperaturesCalls.size)
        advanceTimeBy(2); runCurrent()
        assertEquals(2, webService.temperaturesCalls.size)
    }

    @Test
    fun `no chart refresh when the readings are not newer or outside the selected period`() = runTest(mainDispatcherRule.dispatcher) {
        showScreen()
        runCurrent()
        stream.send(cycle(at(10)))
        advanceTimeBy(3_001); runCurrent()

        // User selects a period: the fetch covers the readings already known.
        selectToday()
        assertEquals(1, webService.temperaturesCalls.size)

        stream.send(cycle(at(10)))                       // same readings again (e.g. after a reconnect)
        advanceTimeBy(3_001); runCurrent()
        assertEquals(1, webService.temperaturesCalls.size)

        viewModel.fetchTemperatures(AggregationType.DAYS, dayStart.minusDays(1), dayStart)  // yesterday
        runCurrent()
        stream.send(cycle(at(11)))
        advanceTimeBy(3_001); runCurrent()
        assertEquals(2, webService.temperaturesCalls.size)   // only the user's request
    }

    @Test
    fun `a background refresh never shows the spinner and keeps the chart on failure`() = runTest(mainDispatcherRule.dispatcher) {
        val charted = listOf(temperature(TOP, at(9)))
        webService.temperaturesAnswer = { Response.success(charted) }
        showScreen()
        runCurrent()
        selectToday()

        val gate = CompletableDeferred<Unit>()
        webService.temperaturesAnswer = { gate.await(); throw java.io.IOException("offline") }
        stream.send(cycle(at(10)))
        advanceTimeBy(3_001); runCurrent()

        assertEquals(2, webService.temperaturesCalls.size)
        assertFalse(viewModel.evolution.value.isLoading)

        gate.complete(Unit)
        runCurrent()
        assertEquals(EvolutionUiState(isLoading = false, error = null, temperatures = charted), viewModel.evolution.value)
    }

    @Test
    fun `a superseded request does not hide the loading of the newer one`() = runTest(mainDispatcherRule.dispatcher) {
        val second = CompletableDeferred<Response<List<com.example.solariotmobile.data.TemperatureDto>>>()
        webService.temperaturesAnswer = { call ->
            if (webService.temperaturesCalls.size == 1) awaitCancellation() else second.await()
        }
        showScreen()
        runCurrent()

        viewModel.fetchTemperatures(AggregationType.DAYS, dayStart, dayEnd)
        runCurrent()
        viewModel.fetchTemperatures(AggregationType.DAYS, dayStart.minusDays(1), dayStart)
        runCurrent()
        assertTrue(viewModel.evolution.value.isLoading)

        second.complete(Response.success(emptyList()))
        runCurrent()
        assertFalse(viewModel.evolution.value.isLoading)
    }

    @Test
    fun `an expired session asks to log in again, and retry reconnects`() = runTest(mainDispatcherRule.dispatcher) {
        showScreen()
        runCurrent()

        stream.fail(Unauthorized())
        runCurrent()
        assertEquals(
            LastTemperaturesUiState.Error(UiText.Resource(R.string.error_session_expired), sessionExpired = true),
            viewModel.lastTemperatures.value
        )

        viewModel.retry()
        runCurrent()
        assertEquals(LastTemperaturesUiState.Loading, viewModel.lastTemperatures.value)
        assertEquals(2, stream.connections)

        stream.send(cycle(at(10)))
        runCurrent()
        assertTrue(viewModel.lastTemperatures.value is LastTemperaturesUiState.Success)
    }
}
