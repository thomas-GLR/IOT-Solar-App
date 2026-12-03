package com.example.solariotmobile.repository

import com.example.solariotmobile.data.ReadingDeviceName
import com.example.solariotmobile.di.SerializationModule
import com.google.gson.JsonParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime

class TemperatureStreamParsingTest {

    private val gson = SerializationModule.provideGson()

    @Test
    fun `parses the last-temperatures payload sent by the server`() {
        val payload = """
            [
              {"id": 812, "value": 21.5, "collectionDate": "2026-12-06T10:00:03", "readingDeviceName": "TOP"},
              {"id": 813, "value": 19.0, "collectionDate": "2026-12-06T10:00:04", "readingDeviceName": "MIDDLE"},
              {"id": 814, "value": 17.2, "collectionDate": "2026-12-06T10:00:05", "readingDeviceName": "BOTTOM"}
            ]
        """.trimIndent()

        val readings = parseLastTemperatures(gson, payload)

        assertEquals(3, readings.size)
        with(readings[0]) {
            assertEquals(812, id)
            assertEquals(21.5, temperature, 0.0)
            assertEquals(LocalDateTime.of(2026, 12, 6, 10, 0, 3), collectionDate)
            assertEquals(ReadingDeviceName.TOP, readingDeviceName)
        }
        assertEquals(ReadingDeviceName.BOTTOM, readings[2].readingDeviceName)
    }

    @Test
    fun `an empty array is a valid payload`() {
        assertEquals(emptyList<Any>(), parseLastTemperatures(gson, "[]"))
    }

    @Test
    fun `invalid payloads are rejected`() {
        assertThrows(JsonParseException::class.java) { parseLastTemperatures(gson, "{not json") }
        assertThrows(JsonParseException::class.java) { parseLastTemperatures(gson, "null") }
    }
}
