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
    private val noConnection = DeviceAlerts.NO_CONNECTION_KEY

    private fun camera(lastSeen: Long, ageMillis: Long = 500L) = CameraTelemetry(
        link = DeviceLink(host = "10.0.0.2", everSeen = lastSeen > 0, connected = true, lastSeenAtMillis = lastSeen),
        status = CameraStatus(
            present = true, x = 0.5f, y = 0.5f, confidence = 0.9f, posture = Posture.BocaArriba,
            postureConfidence = 0.8f, faceDown = false, nearEdge = false, outsideCrib = false, ageMillis = ageMillis
        )
    )

    private fun audio(lastSeen: Long, ageMillis: Long = 300L) = AudioTempTelemetry(
        link = DeviceLink(host = "10.0.0.3", everSeen = lastSeen > 0, connected = true, lastSeenAtMillis = lastSeen),
        status = AudioTempStatus(36.8f, null, null, SoundState.Tranquilo, ageMillis)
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
        assertEquals(setOf(noConnection), evaluate(camera(0L), audio(0L), start + SEARCH_GRACE_MS).keys)
    }

    @Test
    fun repliesFromBeforeMonitoringStartedDoNotCount() {
        // Monitoring was stopped and started again: the old reply must not raise an alert at once...
        val old = start - 60_000L
        assertTrue(evaluate(camera(old), audio(old), start + 5_000L).isEmpty())
        // ...but it does not keep the board "connected" past the search grace either.
        assertEquals(setOf(noConnection), evaluate(camera(old), audio(old), start + SEARCH_GRACE_MS).keys)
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

    @Test
    fun noBoardAnsweringIsOneNoConnectionAlert() {
        val lastSeen = start + 5_000L
        val alerts = evaluate(camera(lastSeen), audio(lastSeen), lastSeen + DISCONNECTED_AFTER_MS)
        assertEquals(setOf(noConnection), alerts.keys)
        val alert = alerts.getValue(noConnection)
        assertEquals("Sin conexión con Babenitor", alert.title)
        assertEquals(AlertCategory.Conexion, alert.category)
        assertTrue(alert.bypassPause)
    }

    @Test
    fun oneBoardSilentAndTheOtherWithOldReadingsAreTwoBoardAlerts() {
        val now = start + 40_000L
        val alerts = evaluate(camera(start + 1_000L), audio(now, ageMillis = STALE_AFTER_MS + 1), now)
        assertEquals(setOf(camKey, audioKey), alerts.keys)
    }

    @Test
    fun noticesWhenEventsEnd() {
        val none = emptyMap<String, AlertCondition>()
        assertEquals("Conexión con Babenitor recuperada", DeviceAlerts.noticeWhenCleared(noConnection, none)?.title)
        assertEquals("Dispositivo de cámara conectado de nuevo", DeviceAlerts.noticeWhenCleared(camKey, none)?.title)
        // The camera alert gives way to "Sin conexión": the camera did not come back.
        val stillOff = mapOf(noConnection to DeviceAlerts.evaluate(Esp32TelemetrySnapshot(), start + SEARCH_GRACE_MS, start).getValue(noConnection))
        assertNull(DeviceAlerts.noticeWhenCleared(camKey, stillOff))
        // Other alerts are not the business of this object.
        assertNull(DeviceAlerts.noticeWhenCleared(AlertEngine.KEY_CRYING, none))
    }

    /** Same steps as MonitorRepository.onSnapshot, for the device alerts only. */
    private fun runFor(tracker: AlertTracker, cam: CameraTelemetry, aud: AudioTempTelemetry, now: Long): List<String> {
        val conditions = evaluate(cam, aud, now)
        val posted = mutableListOf<String>()
        tracker.activeKeys.filter { it !in conditions }.forEach { key ->
            tracker.clear(key)
            DeviceAlerts.noticeWhenCleared(key, conditions)?.let { posted += it.title }
        }
        conditions.forEach { (key, c) -> tracker.raise(key, c, now)?.let { posted += it.condition.title } }
        return posted
    }

    @Test
    fun phoneLeavesWifiAfterTheCameraFailed() {
        val tracker = AlertTracker()
        val camLast = start + 1_000L
        // The camera stops; the audio board keeps answering.
        assertEquals(
            listOf("Dispositivo de cámara desconectado"),
            runFor(tracker, camera(camLast), audio(start + 20_000L), start + 20_000L)
        )
        // The phone leaves the Wi-Fi: the audio board goes silent too. One alert, no false "back".
        val audioLast = start + 25_000L
        assertEquals(
            listOf("Sin conexión con Babenitor"),
            runFor(tracker, camera(camLast), audio(audioLast), audioLast + DISCONNECTED_AFTER_MS)
        )
        assertTrue(runFor(tracker, camera(camLast), audio(audioLast), audioLast + 60_000L).isEmpty())
        // Back on Wi-Fi, both answer: one notice.
        val back = audioLast + 70_000L
        assertEquals(listOf("Conexión con Babenitor recuperada"), runFor(tracker, camera(back), audio(back), back))
        assertTrue(tracker.activeKeys.isEmpty())
    }
}
