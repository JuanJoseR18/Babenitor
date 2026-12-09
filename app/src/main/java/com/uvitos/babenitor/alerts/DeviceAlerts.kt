package com.uvitos.babenitor.alerts

import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*

/** A board with no good reply for this long counts as disconnected. Provisional (audit P8). */
const val DISCONNECTED_AFTER_MS = 15_000L

/**
 * HU-10: tells the caregiver when a board stops watching the baby, and when it comes back.
 *
 * A board's monitoring is not active when:
 * - it has not answered for [DISCONNECTED_AFTER_MS] since its last good reply, or, if it
 *   has not answered since monitoring started, for [SEARCH_GRACE_MS] since then;
 * - it answers, but its readings are older than [STALE_AFTER_MS], so the alert rules
 *   ignore them (for example, the camera's model was paused with `/do-inference?inf=0`).
 *
 * These alerts are never held back by a pause. Pure Kotlin, so it can be unit tested.
 */
object DeviceAlerts {

    fun key(device: Esp32Device): String = "dispositivo_${device.name}"

    fun deviceOf(key: String): Esp32Device? = Esp32Device.entries.firstOrNull { key(it) == key }

    fun evaluate(
        snapshot: Esp32TelemetrySnapshot,
        nowMillis: Long,
        startedAtMillis: Long
    ): Map<String, AlertCondition> = buildMap {
        check(Esp32Device.Camara, snapshot.camera.link, snapshot.camera.status?.ageMillis, nowMillis, startedAtMillis)
            ?.let { put(key(Esp32Device.Camara), it) }
        check(Esp32Device.AudioTemp, snapshot.audioTemp.link, snapshot.audioTemp.status?.ageMillis, nowMillis, startedAtMillis)
            ?.let { put(key(Esp32Device.AudioTemp), it) }
    }

    /** The notice for when a board's monitoring is active again. */
    fun reconnected(device: Esp32Device): AlertCondition = AlertCondition(
        title = "Dispositivo de ${name(device)} conectado de nuevo",
        detail = "El monitoreo de ${watches(device)} está activo de nuevo.",
        category = AlertCategory.Conexion,
        bypassPause = true
    )

    private fun check(
        device: Esp32Device,
        link: DeviceLink,
        ageMillis: Long?,
        nowMillis: Long,
        startedAtMillis: Long
    ): AlertCondition? {
        val seenSinceStart = link.lastSeenAtMillis >= startedAtMillis && link.lastSeenAtMillis > 0L
        val silentFor = nowMillis - if (seenSinceStart) link.lastSeenAtMillis else startedAtMillis
        val limit = if (seenSinceStart) DISCONNECTED_AFTER_MS else SEARCH_GRACE_MS
        return when {
            silentFor >= limit -> notWatching(device, "desconectado")
            seenSinceStart && ageMillis != null && ageMillis > STALE_AFTER_MS -> notWatching(device, "sin datos recientes")
            else -> null
        }
    }

    private fun notWatching(device: Esp32Device, state: String): AlertCondition {
        val title = "Dispositivo de ${name(device)} $state"
        return AlertCondition(
            title = title,
            detail = "$title: el monitoreo de ${watches(device)} no está activo.",
            category = AlertCategory.Conexion,
            bypassPause = true
        )
    }

    private fun name(device: Esp32Device): String = when (device) {
        Esp32Device.Camara -> "cámara"
        Esp32Device.AudioTemp -> "sonido y temperatura"
    }

    private fun watches(device: Esp32Device): String = when (device) {
        Esp32Device.Camara -> "ubicación y movimiento"
        Esp32Device.AudioTemp -> "sonido y temperatura"
    }
}
