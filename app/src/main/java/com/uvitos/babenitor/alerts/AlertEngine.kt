package com.uvitos.babenitor.alerts

import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import java.util.Locale
import kotlin.math.roundToInt

/** Board data older than this is not trusted for alerts and shows as "Sin datos recientes". */
const val STALE_AFTER_MS = 30_000L

/**
 * Normal body temperature of the baby, in °C, both ends included (HU-06).
 * Provisional values around a baby's average of about 37 °C: to be confirmed by the pediatrician.
 */
const val TEMP_NORMAL_MIN_C = 36.5f
const val TEMP_NORMAL_MAX_C = 37.5f

/** "37,2 °C": one decimal, Spanish decimal comma. */
fun formatCelsius(celsius: Float): String =
    String.format(Locale.forLanguageTag("es-CO"), "%.1f °C", celsius)

/**
 * True when [celsius] is outside the normal range. It compares the value rounded
 * to one decimal, the one the caregiver sees, so "37,5 °C" never alerts.
 */
fun temperatureOutOfRange(celsius: Float): Boolean {
    val shown = (celsius * 10f).roundToInt() / 10f
    return shown < TEMP_NORMAL_MIN_C || shown > TEMP_NORMAL_MAX_C
}

/** How long the app shows "Buscando dispositivos…" before it says "Sin conexión". */
const val SEARCH_GRACE_MS = 20_000L

data class AlertCondition(
    val title: String,
    val detail: String,
    val category: AlertCategory,
    /** True for alerts that "pause alerts" must never hold back (safety, devices). */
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
 * Safety alerts from the camera's movement events (HU-13 to HU-15). The camera
 * debounces them, so they count at once, and a pause never holds them back.
 */
fun safetyConditions(camera: CameraStatus): Map<String, AlertCondition> {
    // Most urgent first: Inicio shows the first one.
    val result = linkedMapOf<String, AlertCondition>()
    if (camera.fall) {
        result[AlertEngine.KEY_FALL] = AlertCondition(
            title = "Posible caída del bebé",
            detail = "La cámara detectó una posible caída. Revisa al bebé ahora.",
            category = AlertCategory.Caida,
            bypassPause = true
        )
    }
    // Never "convulsión" or any diagnosis: the app only says what the camera saw.
    if (camera.abnormalMotion) {
        result[AlertEngine.KEY_ABNORMAL_MOTION] = AlertCondition(
            title = "Movimiento anormal del bebé: revísalo",
            detail = "La cámara ve movimientos bruscos y repetidos que no paran.",
            category = AlertCategory.MovimientoAnormal,
            bypassPause = true
        )
    }
    if (camera.abnormalPosture) {
        result[AlertEngine.KEY_ABNORMAL_POSTURE] = AlertCondition(
            title = "Posición anormal del bebé",
            detail = if (camera.faceDown) "La cámara ve al bebé boca abajo. Revisa la cuna."
            else "La cámara ve al bebé en una posición anormal. Revisa la cuna.",
            category = AlertCategory.PosicionAnormal,
            bypassPause = true
        )
    }
    return result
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
 * misplaced detection does not fire an alert. Safety events are already debounced
 * by the camera firmware, so they count at once.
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
        if (camera != null) active += safetyConditions(camera)

        if (camera != null && camera.present) {
            zoneConditions(camera.x, camera.y, zones).forEach { (key, condition) ->
                seenKeys += key
                val since = trueSince.getOrPut(key) { nowMillis }
                if (nowMillis - since >= zoneDwellMillis) active[key] = condition
            }
        }
        trueSince.keys.retainAll(seenKeys)

        val audioTemp = freshAudioTempStatus(snapshot)
        // A null reading is "Temperatura no disponible" and never alerts.
        audioTemp?.temperatureCelsius?.takeIf(::temperatureOutOfRange)?.let { celsius ->
            val side = if (celsius > TEMP_NORMAL_MAX_C) "por encima" else "por debajo"
            active[KEY_TEMPERATURE] = AlertCondition(
                title = "Temperatura fuera de rango: ${formatCelsius(celsius)}",
                detail = "La temperatura del bebé está $side del rango normal " +
                    "(${formatCelsius(TEMP_NORMAL_MIN_C)} a ${formatCelsius(TEMP_NORMAL_MAX_C)}).",
                category = AlertCategory.Temperatura
            )
        }

        when (audioTemp?.soundState) {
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
        const val KEY_ABNORMAL_POSTURE = "posicion_anormal"
        const val KEY_FALL = "caida"
        const val KEY_ABNORMAL_MOTION = "movimiento_anormal"
        const val KEY_OUTSIDE_SAFE = "zona_fuera_segura"
        const val KEY_RISK_PREFIX = "zona_riesgo_"
        const val KEY_CRYING = "llanto"
        const val KEY_LOUD = "sonido_fuerte"
        const val KEY_TEMPERATURE = "temperatura"
    }
}
