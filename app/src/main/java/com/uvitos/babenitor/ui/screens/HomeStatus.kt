package com.uvitos.babenitor.ui.screens

import com.uvitos.babenitor.alerts.*
import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import java.util.Locale

/** Texts of the "Estado actual" card in Inicio (HU-08). */
data class HomeStatus(
    val location: String,
    val posture: String,
    val temperature: String,
    val sound: String,
    /** "Última actualización: [hora]", or a note that nothing arrived yet. */
    val lastUpdate: String
)

/**
 * Builds the Inicio texts from the telemetry. It uses the same freshness rule as
 * the alert engine, so Inicio never shows a reading that the alerts ignore: a
 * board whose data is old or that stopped answering reads "Sin datos recientes"
 * with the time of its last reading (HU-08 CA-4). Pure Kotlin, so it can be tested.
 */
fun homeStatus(snapshot: Esp32TelemetrySnapshot, zones: List<Zone>): HomeStatus {
    val camera = freshCameraStatus(snapshot)
    val audioTemp = freshAudioTempStatus(snapshot)
    val cameraStale = noRecentData(readingTime(snapshot.camera.link, snapshot.camera.status?.ageMillis))
    val audioStale = noRecentData(readingTime(snapshot.audioTemp.link, snapshot.audioTemp.status?.ageMillis))

    val location = when {
        camera == null -> cameraStale
        !camera.present -> "No detectado"
        else -> {
            val zone = zones.firstOrNull { it.area.contains(camera.x, camera.y) }
            (zone?.let { "En ${it.name}" } ?: "En la habitación") +
                if (camera.nearEdge) " · cerca del borde" else ""
        }
    }
    val posture = when {
        camera == null -> cameraStale
        !camera.present -> "—"
        else -> camera.posture.label
    }
    val temperature = when {
        audioTemp == null -> audioStale
        audioTemp.temperatureCelsius == null -> "Temperatura no disponible"
        else -> String.format(Locale.forLanguageTag("es-CO"), "%.1f °C", audioTemp.temperatureCelsius)
    }
    val sound = when {
        audioTemp == null -> audioStale
        else -> when (audioTemp.soundState) {
            SoundState.Llanto -> "Llanto"
            SoundState.SonidoFuerte -> "Sonido fuerte"
            SoundState.Tranquilo -> "Tranquilo"
            SoundState.NoDisponible -> "Audio no disponible"
        }
    }

    val lastReading = listOfNotNull(
        readingTime(snapshot.camera.link, snapshot.camera.status?.ageMillis),
        readingTime(snapshot.audioTemp.link, snapshot.audioTemp.status?.ageMillis)
    ).maxOrNull()
    val lastUpdate = lastReading?.let { "Última actualización: ${formatClockTime(it)}" }
        ?: "Todavía no se recibieron datos"

    return HomeStatus(location, posture, temperature, sound, lastUpdate)
}

/** When the board's last reading was taken, or null if it never answered. */
private fun readingTime(link: DeviceLink, ageMillis: Long?): Long? =
    link.lastSeenAtMillis.takeIf { it > 0L }?.let { it - (ageMillis ?: 0L) }

private fun noRecentData(lastReadingMillis: Long?): String =
    "Sin datos recientes" + (lastReadingMillis?.let { " (último dato: ${formatClockTime(it)})" } ?: "")
