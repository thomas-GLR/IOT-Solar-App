package com.example.solariotmobile.ui.screens.temperatureScreen

import com.example.solariotmobile.data.ChartTemperature
import com.example.solariotmobile.data.ReadingDeviceName.BOTTOM
import com.example.solariotmobile.data.ReadingDeviceName.MIDDLE
import com.example.solariotmobile.data.ReadingDeviceName.TOP
import com.example.solariotmobile.testutil.temperature
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class ChartTemperaturesTest {

    private val t0 = LocalDateTime.of(2026, 12, 6, 10, 0)

    @Test
    fun `keeps only the selected device, oldest first`() {
        val readings = listOf(
            temperature(BOTTOM, t0.plusHours(2), value = 18.0),
            temperature(TOP, t0, value = 25.0),
            temperature(BOTTOM, t0, value = 16.0),
            temperature(MIDDLE, t0.plusHours(1), value = 20.0),
            temperature(BOTTOM, t0.plusHours(1), value = 17.0)
        )

        assertEquals(
            listOf(
                ChartTemperature(16.0, t0),
                ChartTemperature(17.0, t0.plusHours(1)),
                ChartTemperature(18.0, t0.plusHours(2))
            ),
            toChartTemperatures(readings, BOTTOM)
        )
    }

    @Test
    fun `no reading for the device gives an empty chart`() {
        assertEquals(emptyList<ChartTemperature>(), toChartTemperatures(listOf(temperature(TOP, t0)), MIDDLE))
    }
}
