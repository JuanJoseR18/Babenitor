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
 * When neither board answers (the phone left the home Wi-Fi, or both are off), the
 * caregiver gets one "Sin conexión con Babenitor" alert instead of one per board.
 *
 * These alerts are never held back by a pause. Pure Kotlin, so it can be unit tested.
 */
object DeviceAlerts {

    /** Key of the single alert raised when no board answers at all. */
    const val NO_CONNECTION_KEY = "sin_conexion"

    private enum class Problem(val words: String) { Silent("desconectado"), Stale("sin datos recientes") }

    fun key(device: Esp32Device): String = "dispositivo_${device.name}"

    fun deviceOf(key: String): Esp32Device? = Esp32Device.entries.firstOrNull { key(it) == key }

    fun evaluate(
        snapshot: Esp32TelemetrySnapshot,
        nowMillis: Long,
        startedAtMillis: Long
    ): Map<String, AlertCondition> {
        val problems = mapOf(
            Esp32Device.Camara to check(snapshot.camera.link, snapshot.camera.status?.ageMillis, nowMillis, startedAtMillis),
            Esp32Device.AudioTemp to check(snapshot.audioTemp.link, snapshot.audioTemp.status?.ageMillis, nowMillis, startedAtMillis)
        )
        if (problems.values.all { it == Problem.Silent }) return mapOf(NO_CONNECTION_KEY to noConnection())
        return problems.mapNotNull { (device, problem) -> problem?.let { key(device) to notWatching(device, it) } }.toMap()
    }

    /**
     * What to tell the caregiver when the event [key] ends, given the conditions
     * still [active]. A board's alert that gives way to "Sin conexión con
     * Babenitor" has not really come back, so it gets no notice.
     */
    fun noticeWhenCleared(key: String, active: Map<String, AlertCondition>): AlertCondition? = when {
        key == NO_CONNECTION_KEY -> AlertCondition(
            title = "Conexión con Babenitor recuperada",
            detail = "El celular se comunica de nuevo con los dispositivos.",
            category = AlertCategory.Conexion,
            bypassPause = true
        )
        NO_CONNECTION_KEY in active -> null
        else -> deviceOf(key)?.let(::reconnected)
    }

    /** The notice for when a board's monitoring is active again. */
    fun reconnected(device: Esp32Device): AlertCondition = AlertCondition(
        title = "Dispositivo de ${name(device)} conectado de nuevo",
        detail = "El monitoreo de ${watches(device)} está activo de nuevo.",
        category = AlertCategory.Conexion,
        bypassPause = true
    )

    private fun check(
        link: DeviceLink,
        ageMillis: Long?,
        nowMillis: Long,
        startedAtMillis: Long
    ): Problem? {
        val seenSinceStart = link.lastSeenAtMillis >= startedAtMillis && link.lastSeenAtMillis > 0L
        val silentFor = nowMillis - if (seenSinceStart) link.lastSeenAtMillis else startedAtMillis
        val limit = if (seenSinceStart) DISCONNECTED_AFTER_MS else SEARCH_GRACE_MS
        return when {
            silentFor >= limit -> Problem.Silent
            seenSinceStart && ageMillis != null && ageMillis > STALE_AFTER_MS -> Problem.Stale
            else -> null
        }
    }

    private fun notWatching(device: Esp32Device, problem: Problem): AlertCondition {
        val title = "Dispositivo de ${name(device)} ${problem.words}"
        return AlertCondition(
            title = title,
            detail = "$title: el monitoreo de ${watches(device)} no está activo.",
            category = AlertCategory.Conexion,
            bypassPause = true
        )
    }

    private fun noConnection() = AlertCondition(
        title = "Sin conexión con Babenitor",
        detail = "El celular no se comunica con ningún dispositivo: el monitoreo no está activo. " +
            "Revisa que el celular esté conectado al Wi-Fi de la casa.",
        category = AlertCategory.Conexion,
        bypassPause = true
    )

    private fun name(device: Esp32Device): String = when (device) {
        Esp32Device.Camara -> "cámara"
        Esp32Device.AudioTemp -> "sonido y temperatura"
    }

    private fun watches(device: Esp32Device): String = when (device) {
        Esp32Device.Camara -> "ubicación y movimiento"
        Esp32Device.AudioTemp -> "sonido y temperatura"
    }
}
