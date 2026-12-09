package com.uvitos.babenitor.alerts

import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceAlertsTest {

    private val start = 100_000L
    private val camKey = DeviceAlerts.key(Esp32Device.Camara)
    private val audioKey = DeviceAlerts.key(Esp32Device.AudioTemp)

    private fun camera(lastSeen: Long, ageMillis: Long = 500L) = CameraTelemetry(
        link = DeviceLink(host = "10.0.0.2", everSeen = lastSeen > 0, connected = true, lastSeenAtMillis = lastSeen),
        status = CameraStatus(
            present = true, x = 0.5f, y = 0.5f, confidence = 0.9f, posture = Posture.BocaArriba,
            postureConfidence = 0.8f, faceDown = false, nearEdge = false, outsideCrib = false, ageMillis = ageMillis
        )
    )

    private fun audio(lastSeen: Long) = AudioTempTelemetry(
        link = DeviceLink(host = "10.0.0.3", everSeen = lastSeen > 0, connected = true, lastSeenAtMillis = lastSeen),
        status = AudioTempStatus(36.8f, null, null, SoundState.Tranquilo, 300L)
    )

    private fun evaluate(cam: CameraTelemetry, aud: AudioTempTelemetry, now: Long) =
        DeviceAlerts.evaluate(Esp32TelemetrySnapshot(camera = cam, audioTemp = aud), now, start)

    @Test
    fun boardThatStopsAnsweringIsDisconnectedAfter15Seconds() {
        val lastSeen = start + 5_000L
        assertTrue(evaluate(camera(lastSeen), audio(lastSeen), lastSeen + 14_999L).isEmpty())

        val alerts = evaluate(camera(lastSeen), audio(lastSeen + 10_000L), lastSeen + DISCONNECTED_AFTER_MS)
        assertEquals(setOf(camKey), alerts.keys)
        val alert = alerts.getValue(camKey)
        assertEquals("Dispositivo de cámara desconectado", alert.title)
        assertEquals(
            "Dispositivo de cámara desconectado: el monitoreo de ubicación y movimiento no está activo.",
            alert.detail
        )
        assertEquals(AlertCategory.Conexion, alert.category)
        assertTrue(alert.bypassPause)
    }

    @Test
    fun audioBoardTextNamesSoundAndTemperature() {
        val alert = evaluate(camera(start + 20_000L), audio(start + 1_000L), start + 20_000L).getValue(audioKey)
        assertEquals(
            "Dispositivo de sonido y temperatura desconectado: el monitoreo de sonido y temperatura no está activo.",
            alert.detail
        )
    }

    @Test
    fun boardThatNeverAnsweredIsReportedAfterTheSearchGrace() {
        assertTrue(evaluate(camera(0L), audio(0L), start + SEARCH_GRACE_MS - 1).isEmpty())
        assertEquals(setOf(camKey, audioKey), evaluate(camera(0L), audio(0L), start + SEARCH_GRACE_MS).keys)
    }

    @Test
    fun repliesFromBeforeMonitoringStartedDoNotCount() {
        // Monitoring was stopped and started again: the old reply must not raise an alert at once...
        val old = start - 60_000L
        assertTrue(evaluate(camera(old), audio(old), start + 5_000L).isEmpty())
        // ...but it does not keep the board "connected" past the search grace either.
        assertEquals(setOf(camKey, audioKey), evaluate(camera(old), audio(old), start + SEARCH_GRACE_MS).keys)
    }

    @Test
    fun boardThatAnswersWithOldReadingsIsNotWatching() {
        val now = start + 40_000L
        val alerts = evaluate(camera(now, ageMillis = STALE_AFTER_MS + 1), audio(now), now)
        assertEquals(
            "Dispositivo de cámara sin datos recientes: el monitoreo de ubicación y movimiento no está activo.",
            alerts.getValue(camKey).detail
        )
        assertTrue(evaluate(camera(now, ageMillis = STALE_AFTER_MS), audio(now), now).isEmpty())
    }

    @Test
    fun reconnectionNoticeUsesTheSameWords() {
        assertEquals("Dispositivo de cámara conectado de nuevo", DeviceAlerts.reconnected(Esp32Device.Camara).title)
        assertEquals(
            "Dispositivo de sonido y temperatura conectado de nuevo",
            DeviceAlerts.reconnected(Esp32Device.AudioTemp).title
        )
        assertEquals(Esp32Device.Camara, DeviceAlerts.deviceOf(camKey))
        assertNull(DeviceAlerts.deviceOf(AlertEngine.KEY_CRYING))
    }

    @Test
    fun disconnectionIsOneEventUntilTheBoardComesBack() {
        val tracker = AlertTracker()
        val lastSeen = start + 1_000L
        val fired = (16_000L..60_000L step 2_000L).mapNotNull { t ->
            evaluate(camera(lastSeen), audio(lastSeen + t), lastSeen + t)[camKey]?.let { tracker.raise(camKey, it, lastSeen + t) }
        }
        assertEquals(1, fired.size)
        // The board answers again: the condition is gone, so the caller clears it and posts the notice.
        assertTrue(evaluate(camera(start + 70_000L), audio(start + 70_000L), start + 70_000L).isEmpty())
        assertTrue(tracker.clear(camKey))
    }
}
