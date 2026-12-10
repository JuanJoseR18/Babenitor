package com.uvitos.babenitor.model

import java.util.Calendar
import java.util.Locale
import java.util.UUID

/** UI-facing connection state, derived from both boards by [MonitorRepository]. */
enum class ConnectionState(val label: String) {
    Buscando("Buscando dispositivos…"),
    Connected("2 dispositivos conectados"),
    CameraOffline("1 dispositivo conectado"),
    AudioTempOffline("1 dispositivo conectado"),
    Stale("Sin datos recientes"),
    Offline("Sin conexión")
}

val ConnectionState.cameraAvailable: Boolean
    get() = this == ConnectionState.Connected || this == ConnectionState.AudioTempOffline

val ConnectionState.temperatureAvailable: Boolean
    get() = this == ConnectionState.Connected || this == ConnectionState.CameraOffline

val ConnectionState.dataFresh: Boolean
    get() = this != ConnectionState.Stale && this != ConnectionState.Offline &&
        this != ConnectionState.Buscando

/**
 * Live audio needs the audio board's `/audio` stream, which is not written yet.
 * Switch this to `temperatureAvailable && dataFresh` once it exists.
 */
const val LIVE_AUDIO_SUPPORTED = false

val ConnectionState.liveAudioAvailable: Boolean
    get() = LIVE_AUDIO_SUPPORTED && temperatureAvailable && dataFresh

enum class ZoneType(val label: String) {
    Segura("Zona segura"),
    Riesgo("Zona de riesgo")
}

data class ZoneRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) {
    /** True when the point (0..1 of the whole camera frame) is inside this rectangle. */
    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= left + width && y >= top && y <= top + height
}

data class Zone(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ZoneType,
    val rule: String,
    val area: ZoneRect
)

/** [safety] alerts use the loud "Seguridad del bebé" channel and are never held back by a pause. */
enum class AlertCategory(val label: String, val safety: Boolean = false) {
    PosicionAnormal("Posición anormal", safety = true),
    Caida("Caída", safety = true),
    MovimientoAnormal("Movimiento anormal", safety = true),
    Llanto("Llanto"),
    Sonido("Sonido fuerte"),
    Zona("Zona"),
    Temperatura("Temperatura"),
    Conexion("Conexión");

    companion object {
        /** Reads a stored name; history saved before HU-13 still says "BocaAbajo". */
        fun fromStored(name: String): AlertCategory? =
            if (name == "BocaAbajo") PosicionAnormal else entries.firstOrNull { it.name == name }
    }
}

enum class SoundState { Tranquilo, Llanto, SonidoFuerte, NoDisponible }

data class AlertItem(
    val id: Int,
    val title: String,
    val detail: String,
    val time: String,
    val occurredAtMillis: Long,
    val category: AlertCategory,
    val unread: Boolean = false,
    val isToday: Boolean = true
)

fun formatClockTime(millis: Long): String {
    val calendar = Calendar.getInstance().apply { timeInMillis = millis }
    val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
    val suffix = if (hour24 < 12) "a. m." else "p. m."
    val hour12 = when (hour24 % 12) {
        0 -> 12
        else -> hour24 % 12
    }
    return String.format(
        Locale.getDefault(),
        "%d:%02d %s",
        hour12,
        calendar.get(Calendar.MINUTE),
        suffix
    )
}

fun isSameCalendarDay(aMillis: Long, bMillis: Long): Boolean {
    val first = Calendar.getInstance().apply { timeInMillis = aMillis }
    val second = Calendar.getInstance().apply { timeInMillis = bMillis }
    return first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
        first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)
}

fun timeAfterMinutes(minutes: Int): Long =
    Calendar.getInstance().apply { add(Calendar.MINUTE, minutes) }.timeInMillis
