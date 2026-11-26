package com.example.babenitor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Integration seam for the two ESP-32 devices.
 *
 * The Android app only talks to this interface. When the firmware/network
 * layer is ready, provide a real [Esp32Bridge] implementation in
 * [Esp32BridgeFactory]; no screen needs to know how the devices are reached.
 */
enum class Esp32Device { Camara, Temperatura }

data class Esp32DeviceTelemetry(
    val device: Esp32Device,
    val connected: Boolean,
    val lastSeenAtMillis: Long,
    val babyDetected: Boolean? = null,
    val soundState: SoundState? = null,
    val temperatureCelsius: Float? = null
)

data class Esp32TelemetrySnapshot(
    val camera: Esp32DeviceTelemetry,
    val temperature: Esp32DeviceTelemetry,
    val receivedAtMillis: Long
)

interface Esp32Bridge {
    /** False until the real Wi-Fi/HTTP/MQTT transport is implemented. */
    val isReady: Boolean

    /** Latest telemetry emitted by the devices. */
    val telemetry: StateFlow<Esp32TelemetrySnapshot>

    /** Send the configured zones to the camera device. */
    suspend fun publishZones(zones: List<Zone>)

    /** Start or stop the local-only live audio stream. */
    suspend fun setLiveAudio(active: Boolean)

    /** Keep the pause window in sync with the devices. */
    suspend fun setAlertsPaused(untilMillis: Long?)
}

object Esp32BridgeFactory {
    fun create(): Esp32Bridge = PendingEsp32Bridge
}

/**
 * Placeholder implementation. It deliberately does not open sockets, discover
 * devices, or send commands. Calls are guarded by [Esp32Bridge.isReady] in the
 * app, so the prototype keeps working locally.
 */
private object PendingEsp32Bridge : Esp32Bridge {
    override val isReady: Boolean = false

    private val _telemetry = MutableStateFlow(
        Esp32TelemetrySnapshot(
            camera = Esp32DeviceTelemetry(
                device = Esp32Device.Camara,
                connected = false,
                lastSeenAtMillis = 0L
            ),
            temperature = Esp32DeviceTelemetry(
                device = Esp32Device.Temperatura,
                connected = false,
                lastSeenAtMillis = 0L
            ),
            receivedAtMillis = 0L
        )
    )
    override val telemetry: StateFlow<Esp32TelemetrySnapshot> = _telemetry

    override suspend fun publishZones(zones: List<Zone>) = notReady()
    override suspend fun setLiveAudio(active: Boolean) = notReady()
    override suspend fun setAlertsPaused(untilMillis: Long?) = notReady()

    private fun notReady(): Nothing =
        throw UnsupportedOperationException(
            "La conexión con ESP-32 se habilitará en la siguiente etapa."
        )
}
