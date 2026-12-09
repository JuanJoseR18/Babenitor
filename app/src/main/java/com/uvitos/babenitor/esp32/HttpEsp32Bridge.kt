package com.uvitos.babenitor.esp32

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Talks to both boards over plain HTTP on the home LAN.
 *
 * Addresses come from mDNS (service `_babenitor._tcp`, TXT `type=camera|audio`) or
 * from a manual IP saved in Ajustes; a manual IP wins over discovery. Each board's
 * `/status` is polled every [POLL_INTERVAL_MS]; after [OFFLINE_AFTER_FAILURES]
 * failed polls in a row the board shows as disconnected. The disconnection alert
 * does not use this count: it is decided by time in `alerts/DeviceAlerts.kt`.
 */
class HttpEsp32Bridge(
    context: Context,
    private val scope: CoroutineScope
) : Esp32Bridge {

    private val nsd: NsdManager? = context.applicationContext.getSystemService(NsdManager::class.java)
    private val discovered = ConcurrentHashMap<Esp32Device, String>()
    private val manual = ConcurrentHashMap<Esp32Device, String>()
    private val _telemetry = MutableStateFlow(Esp32TelemetrySnapshot())
    override val telemetry: StateFlow<Esp32TelemetrySnapshot> = _telemetry

    private var job: Job? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val resolveQueue = Channel<NsdServiceInfo>(Channel.UNLIMITED)

    override fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            launch { pollLoop(Esp32Device.Camara) }
            launch { pollLoop(Esp32Device.AudioTemp) }
            launch { resolveLoop() }
            launch { discoveryWatchdog() }
        }
        startDiscovery()
    }

    override fun stop() {
        job?.cancel()
        job = null
        stopDiscovery()
    }

    /** An address outside the home network is ignored, so discovery takes over. */
    override fun setManualHost(device: Esp32Device, host: String?) {
        val clean = LocalHost.normalize(host)
        if (clean == null) manual.remove(device) else manual[device] = clean
    }

    override suspend fun probe(host: String): Result<DeviceInfo> = catchingFailures {
        Esp32Json.parseInfo(String(httpGet(host, "/info"), Charsets.UTF_8))
    }

    override suspend fun fetchCameraImage(path: String): ByteArray? {
        val host = hostFor(Esp32Device.Camara) ?: return null
        return catchingFailures {
            httpGet(host, path, readTimeoutMs = 4_000, maxBytes = HttpLimits.MAX_IMAGE_BYTES)
        }.onFailure { Log.d(TAG, "Camera image $host$path: ${it.message}") }.getOrNull()
    }

    // ------------------------------------------------------------------ polling

    private fun hostFor(device: Esp32Device): String? = manual[device] ?: discovered[device]

    private fun sourceFor(device: Esp32Device): AddressSource = when {
        manual.containsKey(device) -> AddressSource.Manual
        discovered.containsKey(device) -> AddressSource.Descubierta
        else -> AddressSource.Ninguna
    }

    private suspend fun pollLoop(device: Esp32Device) {
        while (currentCoroutineContext().isActive) {
            val host = hostFor(device)
            if (host == null) {
                updateLink(device) { it.copy(host = null, source = AddressSource.Ninguna, connected = false) }
                delay(POLL_INTERVAL_MS)
                continue
            }
            val result = catchingFailures {
                val body = String(httpGet(host, "/status"), Charsets.UTF_8)
                when (device) {
                    Esp32Device.Camara -> Esp32Json.parseCameraStatus(body)
                    Esp32Device.AudioTemp -> Esp32Json.parseAudioTempStatus(body)
                }
            }
            val now = System.currentTimeMillis()
            val source = sourceFor(device)
            result.onSuccess { status ->
                _telemetry.update { snap ->
                    val link = linkOf(snap, device).copy(
                        host = host, source = source, everSeen = true, connected = true,
                        consecutiveFailures = 0, lastSeenAtMillis = now
                    )
                    when (status) {
                        is CameraStatus -> snap.copy(camera = CameraTelemetry(link, status), receivedAtMillis = now)
                        is AudioTempStatus -> snap.copy(audioTemp = AudioTempTelemetry(link, status), receivedAtMillis = now)
                        else -> snap
                    }
                }
            }.onFailure { error ->
                Log.d(TAG, "${device.name} $host: ${error.message}")
                updateLink(device) { old ->
                    val sameHost = old.host == host
                    val failures = if (sameHost) old.consecutiveFailures + 1 else 1
                    old.copy(
                        host = host,
                        source = source,
                        consecutiveFailures = failures,
                        connected = old.connected && sameHost && failures < OFFLINE_AFTER_FAILURES
                    )
                }
            }
            val connected = linkOf(_telemetry.value, device).connected
            delay(if (connected) POLL_INTERVAL_MS else OFFLINE_RETRY_MS)
        }
    }

    private fun linkOf(snap: Esp32TelemetrySnapshot, device: Esp32Device): DeviceLink = when (device) {
        Esp32Device.Camara -> snap.camera.link
        Esp32Device.AudioTemp -> snap.audioTemp.link
    }

    private fun updateLink(device: Esp32Device, change: (DeviceLink) -> DeviceLink) {
        _telemetry.update { snap ->
            when (device) {
                Esp32Device.Camara -> snap.copy(camera = snap.camera.copy(link = change(snap.camera.link)))
                Esp32Device.AudioTemp -> snap.copy(audioTemp = snap.audioTemp.copy(link = change(snap.audioTemp.link)))
            }
        }
    }

    /**
     * Every request goes through here, so this is where traffic is kept on the home
     * network and replies are capped at [maxBytes].
     */
    private suspend fun httpGet(
        host: String,
        path: String,
        readTimeoutMs: Int = 3_000,
        maxBytes: Int = HttpLimits.MAX_JSON_BYTES
    ): ByteArray = withContext(Dispatchers.IO) {
        val localHost = requireNotNull(LocalHost.normalize(host)) { "$host is not on the home network" }
        val conn = URL("http://$localHost$path").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 2_000
            conn.readTimeout = readTimeoutMs
            conn.useCaches = false
            conn.setRequestProperty("Connection", "close")
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) error("HTTP $code")
            conn.inputStream.use { HttpLimits.readAtMost(it, maxBytes) }
        } finally {
            conn.disconnect()
        }
    }

    // ------------------------------------------------------------------ mDNS / NSD

    private fun startDiscovery() {
        val manager = nsd ?: return
        if (discoveryListener != null) return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolveQueue.trySend(serviceInfo)
            }
            // Keep the last known address: the board may come back on the same IP.
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "NSD discovery failed: $errorCode")
                discoveryListener = null
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discoveryListener = listener
        runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { discoveryListener = null }
    }

    private fun stopDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        runCatching { nsd?.stopServiceDiscovery(listener) }
    }

    /** Restarts discovery if it failed to start (e.g. Wi-Fi was off). */
    private suspend fun discoveryWatchdog() {
        while (currentCoroutineContext().isActive) {
            delay(15_000)
            if (discoveryListener == null) startDiscovery()
        }
    }

    /** NsdManager resolves one service at a time on older Android versions. */
    @Suppress("DEPRECATION")
    private suspend fun resolveLoop() {
        for (info in resolveQueue) {
            val resolved = withTimeoutOrNull(5_000) { resolve(info) } ?: continue
            val device = deviceOf(resolved) ?: continue
            val address = resolved.host ?: continue
            val host = if (address is Inet6Address) "[${address.hostAddress}]" else address.hostAddress ?: continue
            val port = resolved.port
            // Ignore anything that is not on the home network.
            discovered[device] = LocalHost.normalize(if (port == 80 || port <= 0) host else "$host:$port") ?: continue
            Log.i(TAG, "Found ${device.name} at ${discovered[device]}")
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(info: NsdServiceInfo): NsdServiceInfo? {
        val manager = nsd ?: return null
        return suspendCancellableCoroutine { cont ->
            runCatching {
                manager.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        if (cont.isActive) cont.resume(serviceInfo)
                    }
                })
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }
    }

    private fun deviceOf(info: NsdServiceInfo): Esp32Device? {
        val type = info.attributes["type"]?.let { String(it, Charsets.UTF_8) }
        Esp32Device.entries.firstOrNull { it.serviceType == type }?.let { return it }
        val name = info.serviceName.orEmpty()
        return Esp32Device.entries.firstOrNull { name.startsWith(it.mdnsName) }
    }

    companion object {
        private const val TAG = "Esp32Bridge"
        private const val SERVICE_TYPE = "_babenitor._tcp."
        const val POLL_INTERVAL_MS = 1_000L
        const val OFFLINE_RETRY_MS = 3_000L
        const val OFFLINE_AFTER_FAILURES = 3
    }
}
