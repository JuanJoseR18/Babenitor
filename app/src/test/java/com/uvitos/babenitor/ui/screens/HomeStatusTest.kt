package com.uvitos.babenitor.ui.screens

import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeStatusTest {

    private val now = 1_700_000_000_000L

    private fun camera(
        present: Boolean = true,
        x: Float = 0.5f,
        y: Float = 0.5f,
        ageMillis: Long = 500L,
        connected: Boolean = true,
        lastSeen: Long = now
    ) = CameraTelemetry(
        link = DeviceLink(host = "10.0.0.2", everSeen = true, connected = connected, lastSeenAtMillis = lastSeen),
        status = CameraStatus(
            present = present, x = x, y = y, confidence = 0.9f,
            posture = Posture.BocaArriba, postureConfidence = 0.8f,
            faceDown = false, nearEdge = false, outsideCrib = false, ageMillis = ageMillis
        )
    )

    private fun audio(
        temperature: Float? = 36.8f,
        sound: SoundState = SoundState.Tranquilo,
        ageMillis: Long = 500L,
        connected: Boolean = true,
        lastSeen: Long = now
    ) = AudioTempTelemetry(
        link = DeviceLink(host = "10.0.0.3", everSeen = true, connected = connected, lastSeenAtMillis = lastSeen),
        status = AudioTempStatus(
            temperatureCelsius = temperature, humidity = null, soundDb = null,
            soundState = sound, ageMillis = ageMillis
        )
    )

    private fun status(cam: CameraTelemetry = camera(), aud: AudioTempTelemetry = audio(), zones: List<Zone> = emptyList()) =
        homeStatus(Esp32TelemetrySnapshot(camera = cam, audioTemp = aud, receivedAtMillis = now), zones)

    @Test
    fun freshDataShowsReadingsAndTheTimeOfTheLastUpdate() {
        val crib = Zone(id = "cuna", name = "Cuna", type = ZoneType.Segura, rule = "",
            area = ZoneRect(0.2f, 0.2f, 0.6f, 0.6f))
        val result = status(zones = listOf(crib))
        assertEquals("En Cuna", result.location)
        assertEquals("Boca arriba", result.posture)
        assertEquals("36,8 °C", result.temperature)
        assertEquals("Tranquilo", result.sound)
        assertEquals("Última actualización: ${formatClockTime(now - 500L)}", result.lastUpdate)
    }

    @Test
    fun oldCameraDataSaysNoRecentDataWithTheTimeOfTheLastReading() {
        val result = status(cam = camera(ageMillis = 31_000L))
        val expected = "Sin datos recientes (último dato: ${formatClockTime(now - 31_000L)})"
        assertEquals(expected, result.location)
        assertEquals(expected, result.posture)
    }

    @Test
    fun babyNotVisibleSaysNotDetectedInsteadOfTheLastZone() {
        val result = status(cam = camera(present = false))
        assertEquals("No detectado", result.location)
        assertEquals("—", result.posture)
    }

    @Test
    fun audioBoardDownSaysNoRecentDataForTemperatureAndSound() {
        val lastSeen = now - 20_000L
        val result = status(aud = audio(connected = false, lastSeen = lastSeen, ageMillis = 0L))
        val expected = "Sin datos recientes (último dato: ${formatClockTime(lastSeen)})"
        assertEquals(expected, result.temperature)
        assertEquals(expected, result.sound)
    }

    @Test
    fun invalidTemperatureWithTheBoardConnectedSaysNotAvailable() {
        val result = status(aud = audio(temperature = null))
        assertEquals("Temperatura no disponible", result.temperature)
        assertEquals("Tranquilo", result.sound)
    }

    @Test
    fun boardThatNeverAnsweredHasNoTime() {
        val result = homeStatus(Esp32TelemetrySnapshot(), emptyList())
        assertEquals("Sin datos recientes", result.location)
        assertEquals("Sin datos recientes", result.temperature)
        assertEquals("Todavía no se recibieron datos", result.lastUpdate)
    }
}
