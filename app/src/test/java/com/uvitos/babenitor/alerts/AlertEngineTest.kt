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
        abnormalPosture: Boolean = faceDown,
        fall: Boolean = false,
        abnormalMotion: Boolean = false,
        ageMillis: Long = 500L,
        connected: Boolean = true
    ) = CameraTelemetry(
        link = DeviceLink(host = "10.0.0.2", everSeen = true, connected = connected, lastSeenAtMillis = 1L),
        status = CameraStatus(
            present = present, x = x, y = y, confidence = 0.9f,
            posture = if (faceDown) Posture.BocaAbajo else Posture.BocaArriba, postureConfidence = 0.8f,
            faceDown = faceDown, nearEdge = false, outsideCrib = false, ageMillis = ageMillis,
            abnormalPosture = abnormalPosture, fall = fall, abnormalMotion = abnormalMotion
        )
    )

    private fun audio(
        sound: SoundState = SoundState.Tranquilo,
        temperature: Float? = 36.8f,
        ageMillis: Long = 100L,
        connected: Boolean = true
    ) = AudioTempTelemetry(
        link = DeviceLink(host = "10.0.0.3", everSeen = true, connected = connected, lastSeenAtMillis = 1L),
        status = AudioTempStatus(temperature, null, null, sound, ageMillis)
    )

    /** What the engine raises for one `/status` body of the audio board, with no camera. */
    private fun alertsForAudioBody(body: String): Map<String, AlertCondition> {
        val status = Esp32Json.parseAudioTempStatus(body)
        val link = DeviceLink(host = "10.0.0.3", everSeen = true, connected = true, lastSeenAtMillis = 1L)
        return AlertEngine().evaluate(
            snapshot(camera(present = false), AudioTempTelemetry(link, status)), emptyList(), 0L
        )
    }

    private fun snapshot(cam: CameraTelemetry = camera(), audio: AudioTempTelemetry = AudioTempTelemetry()) =
        Esp32TelemetrySnapshot(camera = cam, audioTemp = audio, receivedAtMillis = 1L)

    private val crib = Zone(id = "cuna", name = "Cuna", type = ZoneType.Segura, rule = "",
        area = ZoneRect(0.2f, 0.2f, 0.4f, 0.4f))
    private val playpen = Zone(id = "corral", name = "Corral", type = ZoneType.Segura, rule = "",
        area = ZoneRect(0.65f, 0.6f, 0.3f, 0.35f))
    private val window = Zone(id = "ventana", name = "Ventana", type = ZoneType.Riesgo, rule = "",
        area = ZoneRect(0.7f, 0.0f, 0.3f, 0.3f))

    @Test
    fun abnormalPostureCountsAtOnceAndBypassesPause() {
        val result = AlertEngine().evaluate(snapshot(camera(abnormalPosture = true)), emptyList(), 0L)
        val condition = result[AlertEngine.KEY_ABNORMAL_POSTURE]!!
        assertEquals("Posición anormal del bebé", condition.title)
        assertEquals(AlertCategory.PosicionAnormal, condition.category)
        assertTrue(condition.bypassPause)
    }

    @Test
    fun faceDownIsAnAbnormalPosture() {
        val condition = AlertEngine().evaluate(snapshot(camera(faceDown = true)), emptyList(), 0L)
            .getValue(AlertEngine.KEY_ABNORMAL_POSTURE)
        assertEquals("Posición anormal del bebé", condition.title)
        assertTrue(condition.detail.contains("boca abajo"))
    }

    @Test
    fun noPostureEventGivesNoSafetyAlert() {
        assertTrue(AlertEngine().evaluate(snapshot(camera()), emptyList(), 0L).isEmpty())
    }

    @Test
    fun abnormalPostureIgnoredWhenCameraDataIsStaleOrDisconnected() {
        val engine = AlertEngine()
        assertTrue(engine.evaluate(snapshot(camera(abnormalPosture = true, ageMillis = 31_000)), emptyList(), 0L).isEmpty())
        assertTrue(engine.evaluate(snapshot(camera(abnormalPosture = true, connected = false)), emptyList(), 0L).isEmpty())
    }

    @Test
    fun fallCountsAtOnceAndBypassesPause() {
        val condition = AlertEngine().evaluate(snapshot(camera(fall = true)), emptyList(), 0L)
            .getValue(AlertEngine.KEY_FALL)
        assertEquals("Posible caída del bebé", condition.title)
        assertEquals(AlertCategory.Caida, condition.category)
        assertTrue(condition.bypassPause)
    }

    @Test
    fun fallIgnoredWithoutEventOrWithOldData() {
        val engine = AlertEngine()
        assertNull(engine.evaluate(snapshot(camera()), emptyList(), 0L)[AlertEngine.KEY_FALL])
        assertNull(engine.evaluate(snapshot(camera(fall = true, ageMillis = 31_000)), emptyList(), 0L)[AlertEngine.KEY_FALL])
        assertNull(engine.evaluate(snapshot(camera(fall = true, connected = false)), emptyList(), 0L)[AlertEngine.KEY_FALL])
    }

    @Test
    fun abnormalMotionCountsAtOnceAndBypassesPause() {
        val condition = AlertEngine().evaluate(snapshot(camera(abnormalMotion = true)), emptyList(), 0L)
            .getValue(AlertEngine.KEY_ABNORMAL_MOTION)
        assertEquals("Movimiento anormal del bebé: revísalo", condition.title)
        assertEquals(AlertCategory.MovimientoAnormal, condition.category)
        assertTrue(condition.bypassPause)
    }

    @Test
    fun abnormalMotionIgnoredWithoutEventOrWithOldData() {
        val engine = AlertEngine()
        assertNull(engine.evaluate(snapshot(camera()), emptyList(), 0L)[AlertEngine.KEY_ABNORMAL_MOTION])
        assertNull(engine.evaluate(snapshot(camera(abnormalMotion = true, ageMillis = 31_000)), emptyList(), 0L)[AlertEngine.KEY_ABNORMAL_MOTION])
    }

    @Test
    fun noSafetyTextGivesADiagnosis() {
        val all = AlertEngine().evaluate(
            snapshot(camera(abnormalPosture = true, fall = true, abnormalMotion = true)), emptyList(), 0L
        )
        assertEquals(3, all.size)
        all.values.forEach {
            assertFalse(it.title.contains("convuls", ignoreCase = true))
            assertFalse(it.detail.contains("convuls", ignoreCase = true))
        }
    }

    @Test
    fun leavingSafeZoneNeedsDwellTime() {
        val engine = AlertEngine(zoneDwellMillis = 3_000)
        val outside = snapshot(camera(x = 0.9f, y = 0.9f))
        assertTrue(engine.evaluate(outside, listOf(crib), 0L).isEmpty())
        assertTrue(engine.evaluate(outside, listOf(crib), 2_000L).isEmpty())
        val fired = engine.evaluate(outside, listOf(crib), 3_000L)
        assertEquals(setOf(AlertEngine.KEY_OUTSIDE_SAFE), fired.keys)
        assertEquals("El bebé salió de la zona segura", fired.getValue(AlertEngine.KEY_OUTSIDE_SAFE).title)
        assertEquals(AlertCategory.Zona, fired.getValue(AlertEngine.KEY_OUTSIDE_SAFE).category)
    }

    @Test
    fun briefExitResetsDwellTimer() {
        val engine = AlertEngine(zoneDwellMillis = 3_000)
        engine.evaluate(snapshot(camera(x = 0.9f, y = 0.9f)), listOf(crib), 0L)
        engine.evaluate(snapshot(camera(x = 0.4f, y = 0.4f)), listOf(crib), 1_000L)   // back inside
        assertTrue(engine.evaluate(snapshot(camera(x = 0.9f, y = 0.9f)), listOf(crib), 3_500L).isEmpty())
    }

    @Test
    fun babyInOneOfTwoSafeZonesGivesNoAlert() {
        val engine = AlertEngine(zoneDwellMillis = 0)
        assertTrue(engine.evaluate(snapshot(camera(x = 0.4f, y = 0.4f)), listOf(crib, playpen), 0L).isEmpty())
        assertTrue(engine.evaluate(snapshot(camera(x = 0.8f, y = 0.8f)), listOf(crib, playpen), 0L).isEmpty())
    }

    @Test
    fun movingBetweenSafeZonesIsNotLeaving() {
        val engine = AlertEngine(zoneDwellMillis = 3_000)
        val zones = listOf(crib, playpen)
        var t = 0L
        listOf(0.4f to 0.4f, 0.8f to 0.8f, 0.4f to 0.4f, 0.8f to 0.8f).forEach { (x, y) ->
            repeat(3) {
                assertTrue(engine.evaluate(snapshot(camera(x = x, y = y)), zones, t).isEmpty())
                t += 2_500L
            }
        }
    }

    @Test
    fun leavingEverySafeZoneGivesOneAlert() {
        val engine = AlertEngine(zoneDwellMillis = 0)
        val result = engine.evaluate(snapshot(camera(x = 0.1f, y = 0.9f)), listOf(crib, playpen), 0L)
        assertEquals(setOf(AlertEngine.KEY_OUTSIDE_SAFE), result.keys)
    }

    @Test
    fun outsideSafeZonesAlertsEvenIfNeverInside() {
        val engine = AlertEngine(zoneDwellMillis = 3_000)
        val outside = snapshot(camera(x = 0.1f, y = 0.9f))
        assertTrue(engine.evaluate(outside, listOf(crib, playpen), 0L).isEmpty())
        assertEquals(setOf(AlertEngine.KEY_OUTSIDE_SAFE), engine.evaluate(outside, listOf(crib, playpen), 3_000L).keys)
    }

    @Test
    fun goingBackInEndsTheEventAndLeavingAgainStartsANewOne() {
        val engine = AlertEngine(zoneDwellMillis = 3_000)
        val outside = snapshot(camera(x = 0.9f, y = 0.9f))
        engine.evaluate(outside, listOf(crib), 0L)
        assertTrue(AlertEngine.KEY_OUTSIDE_SAFE in engine.evaluate(outside, listOf(crib), 3_000L))
        assertTrue(engine.evaluate(snapshot(camera(x = 0.4f, y = 0.4f)), listOf(crib), 5_000L).isEmpty())
        assertTrue(engine.evaluate(outside, listOf(crib), 7_000L).isEmpty())
        assertTrue(AlertEngine.KEY_OUTSIDE_SAFE in engine.evaluate(outside, listOf(crib), 10_000L))
    }

    @Test
    fun enteringRiskZoneFiresWithItsName() {
        val engine = AlertEngine(zoneDwellMillis = 0)
        val result = engine.evaluate(snapshot(camera(x = 0.8f, y = 0.1f)), listOf(crib, window), 0L)
        assertEquals("Zona de riesgo: Ventana", result.getValue("zona_riesgo_ventana").title)
        assertTrue(AlertEngine.KEY_OUTSIDE_SAFE in result)
        assertEquals(2, result.size)
    }

    @Test
    fun noZoneAlertsWhenBabyNotDetected() {
        val engine = AlertEngine(zoneDwellMillis = 0)
        assertTrue(engine.evaluate(snapshot(camera(present = false, x = 0.9f, y = 0.9f)), listOf(crib), 0L).isEmpty())
    }

    @Test
    fun noZoneAlertsWithoutZones() {
        val engine = AlertEngine(zoneDwellMillis = 0)
        assertTrue(engine.evaluate(snapshot(camera(x = 0.9f, y = 0.9f)), emptyList(), 0L).isEmpty())
    }

    @Test
    fun cryingComesFromAudioBoard() {
        val result = AlertEngine().evaluate(snapshot(audio = audio(SoundState.Llanto)), emptyList(), 0L)
        assertEquals(setOf(AlertEngine.KEY_CRYING), result.keys)
    }

    @Test
    fun soundStateFromTheBoardMapsToItsAlert() {
        val crying = alertsForAudioBody("""{"sound_state":"crying","age_ms":200}""")
        assertEquals(setOf(AlertEngine.KEY_CRYING), crying.keys)
        assertEquals("El bebé está llorando", crying.getValue(AlertEngine.KEY_CRYING).title)
        assertEquals(AlertCategory.Llanto, crying.getValue(AlertEngine.KEY_CRYING).category)

        val loud = alertsForAudioBody("""{"sound_state":"loud","age_ms":200}""")
        assertEquals(setOf(AlertEngine.KEY_LOUD), loud.keys)
        assertEquals("Sonido fuerte en la habitación", loud.getValue(AlertEngine.KEY_LOUD).title)
        assertEquals(AlertCategory.Sonido, loud.getValue(AlertEngine.KEY_LOUD).category)
    }

    @Test
    fun quietOrUnknownSoundGivesNoAlert() {
        assertTrue(alertsForAudioBody("""{"sound_state":"quiet","age_ms":200}""").isEmpty())
        assertTrue(alertsForAudioBody("""{"sound_state":"whatever","age_ms":200}""").isEmpty())
        assertTrue(alertsForAudioBody("""{"age_ms":200}""").isEmpty())
    }

    @Test
    fun oldOrDisconnectedAudioGivesNoSoundAlert() {
        val engine = AlertEngine()
        val noBaby = camera(present = false)
        assertTrue(engine.evaluate(snapshot(noBaby, audio(SoundState.Llanto, ageMillis = 31_000L)), emptyList(), 0L).isEmpty())
        assertTrue(engine.evaluate(snapshot(noBaby, audio(SoundState.SonidoFuerte, ageMillis = 31_000L)), emptyList(), 0L).isEmpty())
        assertTrue(engine.evaluate(snapshot(noBaby, audio(SoundState.Llanto, connected = false)), emptyList(), 0L).isEmpty())
    }

    @Test
    fun cryingAndLoudSoundAreDifferentEvents() {
        val engine = AlertEngine()
        val noBaby = camera(present = false)
        val crying = engine.evaluate(snapshot(noBaby, audio(SoundState.Llanto)), emptyList(), 0L)
        val loud = engine.evaluate(snapshot(noBaby, audio(SoundState.SonidoFuerte)), emptyList(), 1_000L)
        assertTrue(crying.keys.intersect(loud.keys).isEmpty())
    }

    private fun temperatureAlert(celsius: Float?, ageMillis: Long = 100L, connected: Boolean = true) =
        AlertEngine().evaluate(
            snapshot(camera(present = false), audio(temperature = celsius, ageMillis = ageMillis, connected = connected)),
            emptyList(), 0L
        )[AlertEngine.KEY_TEMPERATURE]

    @Test
    fun temperatureAboveRangeAlertsWithItsValue() {
        val condition = temperatureAlert(38.1f)!!
        assertEquals("Temperatura fuera de rango: 38,1 °C", condition.title)
        assertEquals(AlertCategory.Temperatura, condition.category)
        assertTrue(condition.detail.contains("por encima"))
    }

    @Test
    fun temperatureBelowRangeAlerts() {
        val condition = temperatureAlert(35.9f)!!
        assertEquals("Temperatura fuera de rango: 35,9 °C", condition.title)
        assertTrue(condition.detail.contains("por debajo"))
    }

    @Test
    fun temperatureInsideRangeAndOnItsEndsGivesNoAlert() {
        assertNull(temperatureAlert(TEMP_NORMAL_MIN_C))
        assertNull(temperatureAlert(37.0f))
        assertNull(temperatureAlert(TEMP_NORMAL_MAX_C))
        assertNull(temperatureAlert(37.54f))   // shown as "37,5 °C"
    }

    @Test
    fun invalidOrOldTemperatureGivesNoAlert() {
        assertNull(temperatureAlert(null))
        assertNull(temperatureAlert(39f, ageMillis = 31_000L))
        assertNull(temperatureAlert(39f, connected = false))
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
