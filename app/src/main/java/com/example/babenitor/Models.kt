package com.example.babenitor

import java.util.Calendar
import java.util.Locale
import java.util.UUID

/**
 * UI-facing connection state. It is derived from the ESP-32 boundary in a later
 * integration step; for now the demo controls can set it explicitly.
 */
enum class ConnectionState(val label: String) {
    Connected("2 dispositivos conectados"),
    CameraOffline("1 dispositivo conectado"),
    TemperatureOffline("1 dispositivo conectado"),
    Stale("Sin datos recientes"),
    Offline("Sin conexión")
}

val ConnectionState.cameraAvailable: Boolean
    get() = this == ConnectionState.Connected || this == ConnectionState.TemperatureOffline

val ConnectionState.temperatureAvailable: Boolean
    get() = this == ConnectionState.Connected || this == ConnectionState.CameraOffline

val ConnectionState.dataFresh: Boolean
    get() = this != ConnectionState.Stale && this != ConnectionState.Offline

val ConnectionState.liveAudioAvailable: Boolean
    get() = cameraAvailable && dataFresh

enum class ZoneType(val label: String) {
    Segura("Zona segura"),
    Riesgo("Zona de riesgo")
}

data class ZoneRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

data class Zone(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ZoneType,
    val rule: String,
    val area: ZoneRect
)

enum class AlertCategory(val label: String) {
    Llanto("Llanto"),
    Sonido("Sonido fuerte"),
    Zona("Zona"),
    Temperatura("Temperatura"),
    Conexion("Conexión")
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

private fun minutesAgo(nowMillis: Long, minutes: Int): Long =
    Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.MINUTE, -minutes)
    }.timeInMillis

fun defaultZones(): List<Zone> = listOf(
    Zone(
        id = "zona-cuna",
        name = "Cuna",
        type = ZoneType.Segura,
        rule = "Zona segura · alerta si sale",
        area = ZoneRect(0.08f, 0.55f, 0.34f, 0.30f)
    ),
    Zone(
        id = "zona-ventana",
        name = "Ventana",
        type = ZoneType.Riesgo,
        rule = "Zona de riesgo · alerta si entra",
        area = ZoneRect(0.14f, 0.10f, 0.30f, 0.24f)
    ),
    Zone(
        id = "zona-puerta",
        name = "Puerta",
        type = ZoneType.Riesgo,
        rule = "Zona de riesgo · alerta si entra",
        area = ZoneRect(0.72f, 0.42f, 0.20f, 0.34f)
    )
)

fun defaultAlerts(nowMillis: Long = System.currentTimeMillis()): List<AlertItem> {
    fun alert(
        id: Int,
        minutesAgoValue: Int,
        title: String,
        detail: String,
        category: AlertCategory,
        unread: Boolean = false
    ): AlertItem {
        val occurredAt = minutesAgo(nowMillis, minutesAgoValue)
        return AlertItem(
            id = id,
            title = title,
            detail = detail,
            time = formatClockTime(occurredAt),
            occurredAtMillis = occurredAt,
            category = category,
            unread = unread,
            isToday = isSameCalendarDay(occurredAt, nowMillis)
        )
    }

    return listOf(
        alert(1, 12, "Llanto detectado", "Llanto continuo durante 45 s", AlertCategory.Llanto, true),
        alert(2, 95, "Sonido fuerte", "82 dB, supera el umbral de 75 dB", AlertCategory.Sonido),
        alert(3, 245, "Zona de riesgo", "El bebé se acercó a «Ventana»", AlertCategory.Zona),
        alert(4, 420, "Temperatura alta", "37,9 °C, fuera del rango normal", AlertCategory.Temperatura),
        alert(5, 1580, "Conexión recuperada", "ESP32#2", AlertCategory.Conexion),
        alert(6, 1710, "Llanto detectado", "Llanto continuo durante 20 s", AlertCategory.Llanto)
    )
}
