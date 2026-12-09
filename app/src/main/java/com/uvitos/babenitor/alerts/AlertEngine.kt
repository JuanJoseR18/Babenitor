package com.uvitos.babenitor.alerts

import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*

/** Board data older than this is not trusted for alerts and shows as "Sin datos recientes". */
const val STALE_AFTER_MS = 30_000L

/** How long the app shows "Buscando dispositivos…" before it says "Sin conexión". */
const val SEARCH_GRACE_MS = 20_000L

data class AlertCondition(
    val title: String,
    val detail: String,
    val category: AlertCategory,
    /** True for alerts that "pause alerts" must never hold back (face down, devices). */
    val bypassPause: Boolean = false
)

fun deriveConnection(
    snapshot: Esp32TelemetrySnapshot,
    nowMillis: Long,
    startedAtMillis: Long
): ConnectionState {
    val cam = snapshot.camera.link.connected
    val audio = snapshot.audioTemp.link.connected
    val anySeen = snapshot.camera.link.everSeen || snapshot.audioTemp.link.everSeen
    if (!cam && !audio) {
        return if (!anySeen && nowMillis - startedAtMillis < SEARCH_GRACE_MS) ConnectionState.Buscando
        else ConnectionState.Offline
    }
    val camStale = cam && (snapshot.camera.status?.ageMillis ?: 0L) > STALE_AFTER_MS
    val audioStale = audio && (snapshot.audioTemp.status?.ageMillis ?: 0L) > STALE_AFTER_MS
    if ((!cam || camStale) && (!audio || audioStale)) return ConnectionState.Stale
    return when {
        cam && audio -> ConnectionState.Connected
        cam -> ConnectionState.AudioTempOffline
        else -> ConnectionState.CameraOffline
    }
}

/** Camera data that is recent enough to raise or clear alerts, or null. */
fun freshCameraStatus(snapshot: Esp32TelemetrySnapshot): CameraStatus? =
    snapshot.camera.status?.takeIf {
        snapshot.camera.link.connected && it.ageMillis <= STALE_AFTER_MS
    }

fun freshAudioTempStatus(snapshot: Esp32TelemetrySnapshot): AudioTempStatus? =
    snapshot.audioTemp.status?.takeIf {
        snapshot.audioTemp.link.connected && it.ageMillis <= STALE_AFTER_MS
    }

/**
 * Zone alerts for a detected baby at ([x], [y]), before the dwell time (HU-02).
 *
 * Safe zones count as one area: the alert fires when safe zones exist and the
 * baby is in none of them, even if it was never inside one (user decision for
 * step 10), and moving from one safe zone to another is not leaving. Each risk
 * zone the baby is in is its own event.
 */
fun zoneConditions(x: Float, y: Float, zones: List<Zone>): Map<String, AlertCondition> {
    val result = linkedMapOf<String, AlertCondition>()
    val safeZones = zones.filter { it.type == ZoneType.Segura }
    if (safeZones.isNotEmpty() && safeZones.none { it.area.contains(x, y) }) {
        result[AlertEngine.KEY_OUTSIDE_SAFE] = AlertCondition(
            title = "El bebé salió de la zona segura",
            detail = "La cámara ve al bebé fuera de todas las zonas seguras.",
            category = AlertCategory.Zona
        )
    }
    zones.filter { it.type == ZoneType.Riesgo && it.area.contains(x, y) }.forEach { zone ->
        result[AlertEngine.KEY_RISK_PREFIX + zone.id] = AlertCondition(
            title = "Zona de riesgo: ${zone.name}",
            detail = "La cámara ve al bebé dentro de «${zone.name}».",
            category = AlertCategory.Zona
        )
    }
    return result
}

/**
 * Turns telemetry into the set of alert conditions that are true right now,
 * keyed by a stable event key. The caller raises a key once when it appears and
 * clears it when it disappears.
 *
 * Zone conditions must hold for [zoneDwellMillis] before they count, so one
 * misplaced detection does not fire an alert. Face down is already debounced by
 * the camera firmware, so it counts at once.
 */
class AlertEngine(private val zoneDwellMillis: Long = 3_000L) {
    private val trueSince = mutableMapOf<String, Long>()

    fun evaluate(
        snapshot: Esp32TelemetrySnapshot,
        zones: List<Zone>,
        nowMillis: Long
    ): Map<String, AlertCondition> {
        val active = linkedMapOf<String, AlertCondition>()
        val seenKeys = mutableSetOf<String>()

        val camera = freshCameraStatus(snapshot)
        if (camera != null && camera.faceDown) {
            active[KEY_FACE_DOWN] = AlertCondition(
                title = "Bebé boca abajo",
                detail = "La cámara detectó al bebé boca abajo. Revisa la cuna.",
                category = AlertCategory.BocaAbajo,
                bypassPause = true
            )
        }

        if (camera != null && camera.present) {
            zoneConditions(camera.x, camera.y, zones).forEach { (key, condition) ->
                seenKeys += key
                val since = trueSince.getOrPut(key) { nowMillis }
                if (nowMillis - since >= zoneDwellMillis) active[key] = condition
            }
        }
        trueSince.keys.retainAll(seenKeys)

        when (freshAudioTempStatus(snapshot)?.soundState) {
            SoundState.Llanto -> active[KEY_CRYING] = AlertCondition(
                title = "El bebé está llorando",
                detail = "Llanto detectado en la habitación.",
                category = AlertCategory.Llanto
            )
            SoundState.SonidoFuerte -> active[KEY_LOUD] = AlertCondition(
                title = "Sonido fuerte en la habitación",
                detail = "Se superó el umbral de sonido dentro del cuarto.",
                category = AlertCategory.Sonido
            )
            else -> Unit
        }
        return active
    }

    companion object {
        const val KEY_FACE_DOWN = "boca_abajo"
        const val KEY_OUTSIDE_SAFE = "zona_fuera_segura"
        const val KEY_RISK_PREFIX = "zona_riesgo_"
        const val KEY_CRYING = "llanto"
        const val KEY_LOUD = "sonido_fuerte"
    }
}
