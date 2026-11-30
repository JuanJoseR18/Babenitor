package com.uvitos.babenitor.alerts

import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertEngineTest {

    private fun camera(
        present: Boolean = true,
        x: Float = 0.5f,
        y: Float = 0.5f,
        faceDown: Boolean = false,
        ageMillis: Long = 500L,
        connected: Boolean = true
    ) = CameraTelemetry(
        link = DeviceLink(host = "10.0.0.2", everSeen = true, connected = connected, lastSeenAtMillis = 1L),
        status = CameraStatus(
            present = present, x = x, y = y, confidence = 0.9f,
            posture = if (faceDown) Posture.BocaAbajo else Posture.BocaArriba, postureConfidence = 0.8f,
            faceDown = faceDown, nearEdge = false, outsideCrib = false, ageMillis = ageMillis
        )
    )

    private fun snapshot(cam: CameraTelemetry = camera(), audio: AudioTempTelemetry = AudioTempTelemetry()) =
        Esp32TelemetrySnapshot(camera = cam, audioTemp = audio, receivedAtMillis = 1L)

    private val crib = Zone(id = "cuna", name = "Cuna", type = ZoneType.Segura, rule = "",
        area = ZoneRect(0.2f, 0.2f, 0.4f, 0.4f))
    private val window = Zone(id = "ventana", name = "Ventana", type = ZoneType.Riesgo, rule = "",
        area = ZoneRect(0.7f, 0.0f, 0.3f, 0.3f))

    @Test
    fun faceDownCountsAtOnceAndBypassesPause() {
        val result = AlertEngine().evaluate(snapshot(camera(faceDown = true)), emptyList(), 0L)
        val condition = result[AlertEngine.KEY_FACE_DOWN]!!
        assertEquals(AlertCategory.BocaAbajo, condition.category)
        assertTrue(condition.bypassPause)
    }

    @Test
    fun faceDownIgnoredWhenCameraDataIsStaleOrDisconnected() {
        val engine = AlertEngine()
        assertTrue(engine.evaluate(snapshot(camera(faceDown = true, ageMillis = 31_000)), emptyList(), 0L).isEmpty())
        assertTrue(engine.evaluate(snapshot(camera(faceDown = true, connected = false)), emptyList(), 0L).isEmpty())
    }

    @Test
    fun leavingSafeZoneNeedsDwellTime() {
        val engine = AlertEngine(zoneDwellMillis = 3_000)
        val outside = snapshot(camera(x = 0.9f, y = 0.9f))
        assertTrue(engine.evaluate(outside, listOf(crib), 0L).isEmpty())
        assertTrue(engine.evaluate(outside, listOf(crib), 2_000L).isEmpty())
        val fired = engine.evaluate(outside, listOf(crib), 3_000L)
        assertEquals(setOf("zona_fuera_cuna"), fired.keys)
    }

    @Test
    fun briefExitResetsDwellTimer() {
        val engine = AlertEngine(zoneDwellMillis = 3_000)
        engine.evaluate(snapshot(camera(x = 0.9f, y = 0.9f)), listOf(crib), 0L)
        engine.evaluate(snapshot(camera(x = 0.4f, y = 0.4f)), listOf(crib), 1_000L)   // back inside
        assertTrue(engine.evaluate(snapshot(camera(x = 0.9f, y = 0.9f)), listOf(crib), 3_500L).isEmpty())
    }

    @Test
    fun enteringRiskZoneFires() {
        val engine = AlertEngine(zoneDwellMillis = 0)
        val result = engine.evaluate(snapshot(camera(x = 0.8f, y = 0.1f)), listOf(crib, window), 0L)
        assertTrue("zona_dentro_ventana" in result)
        assertTrue("zona_fuera_cuna" in result)
    }

    @Test
    fun noZoneAlertsWhenBabyNotDetected() {
        val engine = AlertEngine(zoneDwellMillis = 0)
        assertTrue(engine.evaluate(snapshot(camera(present = false, x = 0.9f, y = 0.9f)), listOf(crib), 0L).isEmpty())
    }

    @Test
    fun cryingComesFromAudioBoard() {
        val audio = AudioTempTelemetry(
            link = DeviceLink(host = "10.0.0.3", everSeen = true, connected = true),
            status = AudioTempStatus(24f, 50f, 70f, SoundState.Llanto, 100L)
        )
        val result = AlertEngine().evaluate(snapshot(audio = audio), emptyList(), 0L)
        assertEquals(setOf(AlertEngine.KEY_CRYING), result.keys)
    }

    @Test
    fun ownsKeyLeavesConnectionEventsAlone() {
        assertTrue(AlertEngine.ownsKey("zona_fuera_x"))
        assertTrue(AlertEngine.ownsKey(AlertEngine.KEY_FACE_DOWN))
        assertFalse(AlertEngine.ownsKey("desconexion_Camara"))
    }

    @Test
    fun connectionStates() {
        val none = Esp32TelemetrySnapshot()
        assertEquals(ConnectionState.Buscando, deriveConnection(none, 5_000L, 0L))
        assertEquals(ConnectionState.Offline, deriveConnection(none, SEARCH_GRACE_MS + 1, 0L))
        assertEquals(ConnectionState.AudioTempOffline, deriveConnection(snapshot(), 0L, 0L))
        assertEquals(ConnectionState.Stale, deriveConnection(snapshot(camera(ageMillis = 40_000)), 0L, 0L))
        val audio = AudioTempTelemetry(DeviceLink(connected = true, everSeen = true),
            AudioTempStatus(null, null, null, SoundState.Tranquilo, 0L))
        assertEquals(ConnectionState.Connected, deriveConnection(snapshot(audio = audio), 0L, 0L))
    }

    @Test
    fun freshCameraStatusRequiresConnection() {
        assertNull(freshCameraStatus(snapshot(camera(connected = false))))
    }
}
