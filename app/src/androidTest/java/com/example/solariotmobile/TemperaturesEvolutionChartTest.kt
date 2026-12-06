package com.example.solariotmobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.solariotmobile.data.ReadingDeviceName
import com.example.solariotmobile.data.TemperatureDto
import com.example.solariotmobile.ui.screens.temperatureScreen.TemperaturesEvolution
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class TemperaturesEvolutionChartTest {

    @get:Rule
    val compose = createComposeRule()

    private val noData = "Aucune donnée de température disponible"
    private val today = LocalDate.now().atTime(10, 0)

    private fun readings(device: ReadingDeviceName) = listOf(
        TemperatureDto(1, 20.0, today, device),
        TemperatureDto(2, 21.0, today.plusMinutes(5), device)
    )

    /**
     * Coming back to the screen: the ViewModel already holds the data and the new fetch returns
     * an equal list. The chart used to stay on "no data" because nothing was recomputed.
     */
    @Test
    fun chartShowsDataWhenTheRefetchReturnsTheSameList() {
        val data = readings(ReadingDeviceName.BOTTOM)
        compose.setContent {
            var temperatures by mutableStateOf(data)
            TemperaturesEvolution(false, "", temperatures) { _, _, _ ->
                temperatures = data.toList()   // equal content, as returned by the server
            }
        }

        compose.onNodeWithText(noData).assertDoesNotExist()
    }

    /** The highlighted device button and the plotted device used to start out of sync (Bas vs Haut). */
    @Test
    fun highlightedDeviceIsTheOneDisplayed() {
        compose.setContent {
            TemperaturesEvolution(false, "", readings(ReadingDeviceName.BOTTOM)) { _, _, _ -> }
        }

        compose.onNodeWithText(ReadingDeviceName.BOTTOM.value).assertIsSelected()
        compose.onNodeWithText(noData).assertDoesNotExist()

        compose.onNodeWithText(ReadingDeviceName.TOP.value).performClick()
        compose.onNodeWithText(ReadingDeviceName.TOP.value).assertIsSelected()
        compose.onNodeWithText(ReadingDeviceName.BOTTOM.value).assertIsNotSelected()
        compose.onNodeWithText(noData).assertExists()   // no TOP readings in this data set
    }
}
