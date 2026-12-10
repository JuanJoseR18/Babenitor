package com.uvitos.babenitor.alerts

import com.uvitos.babenitor.model.AlertCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertTrackerTest {

    private val crying = AlertCondition("El bebé está llorando", "Llanto detectado.", AlertCategory.Llanto)
    private val faceDown = AlertCondition("Posición anormal del bebé", "Revisa la cuna.", AlertCategory.PosicionAnormal, bypassPause = true)
    private val disconnected = AlertCondition("Dispositivo de cámara desconectado", "Cámara desconectada.", AlertCategory.Conexion, bypassPause = true)

    private fun pausedTracker(until: Long = 900_000L) = AlertTracker().apply { pause(until) }

    @Test
    fun eventThatStartsAndEndsDuringPauseIsNeverNotified() {
        val tracker = pausedTracker()
        assertNull(tracker.raise("llanto", crying, 1_000L))
        assertTrue(tracker.clear("llanto"))
        assertTrue(tracker.resume(1_000_000L).isEmpty())
    }

    @Test
    fun eventStillActiveWhenPauseEndsIsNotifiedWithItsStartTime() {
        val tracker = pausedTracker()
        assertNull(tracker.raise("llanto", crying, 5_000L))
        val fired = tracker.resume(1_000_000L)
        assertEquals(listOf(FiredAlert(crying, 5_000L)), fired)
        // Already notified: it does not come back on a later resume.
        tracker.pause(2_000_000L)
        assertTrue(tracker.resume(1_000_000L).isEmpty())
    }

    @Test
    fun disconnectionDuringPauseIsNotifiedAtOnce() {
        val tracker = pausedTracker()
        assertEquals(FiredAlert(disconnected, 1_000L), tracker.raise("dispositivo_Camara", disconnected, 1_000L))
        assertTrue(tracker.resume(1_000_000L).isEmpty())
    }

    @Test
    fun faceDownDuringPauseIsNotifiedAtOnce() {
        val tracker = pausedTracker()
        assertNotNull(tracker.raise("posicion_anormal", faceDown, 1_000L))
        assertTrue(tracker.resume(1_000_000L).isEmpty())
    }

    @Test
    fun continuousEventIsNotifiedOnlyOnce() {
        val tracker = AlertTracker()
        assertEquals(FiredAlert(crying, 0L), tracker.raise("llanto", crying, 0L))
        for (t in 1_000L..10_000L step 1_000L) assertNull(tracker.raise("llanto", crying, t))
        assertTrue(tracker.isActive("llanto"))
    }

    @Test
    fun eventIsNotifiedAgainOnlyAfterItEndsAndStartsAgain() {
        val tracker = AlertTracker()
        assertNotNull(tracker.raise("llanto", crying, 0L))
        assertTrue(tracker.clear("llanto"))
        assertFalse(tracker.clear("llanto"))
        assertEquals(FiredAlert(crying, 61_000L), tracker.raise("llanto", crying, 61_000L))
    }

    @Test
    fun sameEventAgainWithinTheIntervalIsGrouped() {
        val tracker = AlertTracker()
        assertNotNull(tracker.raise("llanto", crying, 0L))
        tracker.clear("llanto")
        assertNull(tracker.raise("llanto", crying, 10_000L))   // llanto, tranquilo, llanto
        assertTrue(tracker.isActive("llanto"))
        tracker.clear("llanto")
        assertNull(tracker.raise("llanto", crying, 59_999L))
        tracker.clear("llanto")
        assertEquals(FiredAlert(crying, 61_000L), tracker.raise("llanto", crying, 61_000L))
    }

    @Test
    fun differentEventsAreNotGrouped() {
        val tracker = AlertTracker()
        val zone = AlertCondition("El bebé salió de la zona segura", "Fuera.", AlertCategory.Zona)
        assertNotNull(tracker.raise("llanto", crying, 0L))
        assertNotNull(tracker.raise("zona_fuera_segura", zone, 1_000L))
    }

    @Test
    fun anAlertHeldByThePauseIsNeverGroupedAway() {
        val tracker = pausedTracker(until = 30_000L)
        assertNull(tracker.raise("llanto", crying, 0L))       // held
        tracker.clear("llanto")                               // ended during the pause: dropped
        assertTrue(tracker.resume(30_000L).isEmpty())
        assertEquals(FiredAlert(crying, 35_000L), tracker.raise("llanto", crying, 35_000L))
    }

    @Test
    fun alertNotifiedOnResumeStartsTheInterval() {
        val tracker = pausedTracker(until = 30_000L)
        assertNull(tracker.raise("llanto", crying, 0L))
        assertEquals(1, tracker.resume(30_000L).size)
        tracker.clear("llanto")
        assertNull(tracker.raise("llanto", crying, 50_000L))
        tracker.clear("llanto")
        assertNotNull(tracker.raise("llanto", crying, 90_000L))
    }

    @Test
    fun safetyAndDisconnectionAlertsAreNeverGrouped() {
        val tracker = AlertTracker()
        assertNotNull(tracker.raise("posicion_anormal", faceDown, 0L))
        tracker.clear("posicion_anormal")
        assertNotNull(tracker.raise("posicion_anormal", faceDown, 5_000L))
        assertNotNull(tracker.raise("dispositivo_Camara", disconnected, 0L))
        tracker.clear("dispositivo_Camara")
        assertNotNull(tracker.raise("dispositivo_Camara", disconnected, 5_000L))
    }

    @Test
    fun pauseThatAlreadyExpiredDoesNotHoldAlerts() {
        val tracker = pausedTracker(until = 1_000L)
        assertFalse(tracker.isPaused(1_000L))
        assertNotNull(tracker.raise("llanto", crying, 1_000L))
    }

    @Test
    fun resumeWithoutHeldEventsNotifiesNothing() {
        val tracker = pausedTracker()
        assertTrue(tracker.resume(1_000_000L).isEmpty())
        assertNull(tracker.pausedUntilMillis)
    }
}
