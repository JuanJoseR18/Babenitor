package com.uvitos.babenitor.esp32

import com.uvitos.babenitor.model.*
import kotlinx.coroutines.flow.StateFlow

/**
 * Integration boundary for the two ESP-32 boards.
 *
 * - [Esp32Device.Camara]: ESP32-CAM. Baby position, posture and the face-down alert.
 * - [Esp32Device.AudioTemp]: second board. Sound level, crying and room temperature.
 *
 * Screens never talk to the boards; they read [MonitorRepository], which reads an
 * [Esp32Bridge]. The real implementation is [HttpEsp32Bridge].
 */
enum class Esp32Device(val label: String, val serviceType: String, val mdnsName: String) {
    Camara("Cámara", "camera", "babe-cam"),
    AudioTemp("Sonido y temperatura", "audio", "babe-audio")
}

enum class Posture(val label: String) {
    BocaArriba("Boca arriba"),
    BocaAbajo("Boca abajo"),
    Desconocida("Sin determinar");

    companion object {
        fun fromWire(value: String?): Posture = when (value) {
            "face_up" -> BocaArriba
            "face_down" -> BocaAbajo
            else -> Desconocida
        }
    }
}

/** How the app found the board's address. */
enum class AddressSource { Ninguna, Descubierta, Manual }

data class DeviceLink(
    val host: String? = null,
    val source: AddressSource = AddressSource.Ninguna,
    /** True after the board answered at least once since the app started. */
    val everSeen: Boolean = false,
    val connected: Boolean = false,
    val consecutiveFailures: Int = 0,
    /** Phone clock when the last good reply arrived. */
    val lastSeenAtMillis: Long = 0L
)

/** Parsed `/status` of the camera board. Coordinates are 0..1 of the whole frame. */
data class CameraStatus(
    val present: Boolean,
    val x: Float,
    val y: Float,
    val confidence: Float,
    val posture: Posture,
    val postureConfidence: Float,
    val faceDown: Boolean,
    val nearEdge: Boolean,
    val outsideCrib: Boolean,
    /** How old the board's own result was when it answered. */
    val ageMillis: Long,
    /** Unnatural posture event (HU-13). Face down also counts as one. */
    val abnormalPosture: Boolean = false,
    /** Fall event (HU-14). */
    val fall: Boolean = false,
    /** Sudden, repetitive and sustained movement event (HU-15). */
    val abnormalMotion: Boolean = false
)

/** Parsed `/status` of the audio/temperature board (API agreed in task.md). */
data class AudioTempStatus(
    val temperatureCelsius: Float?,
    val humidity: Float?,
    val soundDb: Float?,
    val soundState: SoundState,
    val ageMillis: Long
)

data class CameraTelemetry(
    val link: DeviceLink = DeviceLink(),
    val status: CameraStatus? = null
)

data class AudioTempTelemetry(
    val link: DeviceLink = DeviceLink(),
    val status: AudioTempStatus? = null
)

data class Esp32TelemetrySnapshot(
    val camera: CameraTelemetry = CameraTelemetry(),
    val audioTemp: AudioTempTelemetry = AudioTempTelemetry(),
    val receivedAtMillis: Long = 0L
)

/** Reply of `GET /info`. */
data class DeviceInfo(val type: String, val name: String, val firmware: String)

interface Esp32Bridge {
    /** Latest telemetry from both boards. */
    val telemetry: StateFlow<Esp32TelemetrySnapshot>

    /** Start discovery and polling. Calling it again while running does nothing. */
    fun start()

    /** Stop discovery and polling. */
    fun stop()

    /** Set (or clear with null) a manual IP/host that overrides discovery. */
    fun setManualHost(device: Esp32Device, host: String?)

    /** One-off `GET /info` against [host], for the "test connection" button. */
    suspend fun probe(host: String): Result<DeviceInfo>

    /** Download a JPEG from the camera board (`/capture`). Null when unavailable. */
    suspend fun fetchCameraImage(path: String): ByteArray?

    /** Zones are evaluated in the app, so this is a no-op for now. */
    suspend fun publishZones(zones: List<Zone>) = Unit

    /** Live audio needs the audio board's `/audio` stream, which does not exist yet. */
    suspend fun setLiveAudio(active: Boolean) = Unit
}
