package com.uvitos.babenitor.data

import com.uvitos.babenitor.alerts.*
import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Single source of truth shared by the screens and [MonitorService]: telemetry,
 * connection state, zones, alert history and the alert rules.
 *
 * Everything here runs on the main thread, so state changes need no locking.
 */
object MonitorRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var prefs: AppPreferences
    private lateinit var notifier: AlertNotifier
    lateinit var bridge: Esp32Bridge
        private set

    private val engine = AlertEngine()
    private var initialized = false
    private var monitoringStartedAt = 0L

    private val tracker = AlertTracker()
    private var pauseJob: Job? = null

    private val _connection = MutableStateFlow(ConnectionState.Buscando)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _zones = MutableStateFlow<List<Zone>>(emptyList())
    val zones: StateFlow<List<Zone>> = _zones.asStateFlow()

    private val _alerts = MutableStateFlow<List<AlertItem>>(emptyList())
    val alerts: StateFlow<List<AlertItem>> = _alerts.asStateFlow()

    private val _pausedUntil = MutableStateFlow<Long?>(null)
    val pausedUntil: StateFlow<Long?> = _pausedUntil.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(true)
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _darkTheme = MutableStateFlow(false)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _monitoring = MutableStateFlow(false)
    val monitoring: StateFlow<Boolean> = _monitoring.asStateFlow()

    /** One-off messages for the snackbar. */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    val telemetry: StateFlow<Esp32TelemetrySnapshot> get() = bridge.telemetry

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        prefs = AppPreferences(app)
        notifier = AlertNotifier(app).also { it.createChannels() }
        bridge = HttpEsp32Bridge(app, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        Esp32Device.entries.forEach { bridge.setManualHost(it, prefs.manualHost(it)) }

        _zones.value = prefs.loadZones()
        _alerts.value = prefs.loadAlerts()
        _notificationsEnabled.value = prefs.notificationsEnabled
        _darkTheme.value = prefs.darkTheme

        scope.launch { bridge.telemetry.collect { onSnapshot(it) } }
        // Re-evaluate without new data too, so "Buscando" and stale data time out.
        scope.launch {
            while (true) {
                delay(2_000)
                if (_monitoring.value) onSnapshot(bridge.telemetry.value)
            }
        }
    }

    // ------------------------------------------------------------ monitoring

    fun startMonitoring() {
        if (_monitoring.value) return
        monitoringStartedAt = System.currentTimeMillis()
        _connection.value = ConnectionState.Buscando
        _monitoring.value = true
        bridge.start()
    }

    fun stopMonitoring() {
        if (!_monitoring.value) return
        _monitoring.value = false
        bridge.stop()
        _connection.value = ConnectionState.Offline
    }

    private fun onSnapshot(snapshot: Esp32TelemetrySnapshot) {
        if (!_monitoring.value) return
        val now = System.currentTimeMillis()
        _connection.value = deriveConnection(snapshot, now, monitoringStartedAt)

        val conditions = engine.evaluate(snapshot, _zones.value, now) +
            DeviceAlerts.evaluate(snapshot, now, monitoringStartedAt)
        tracker.activeKeys.filter { it !in conditions }.forEach { key ->
            tracker.clear(key)
            DeviceAlerts.deviceOf(key)?.let { addAlert(FiredAlert(DeviceAlerts.reconnected(it), now)) }
        }
        conditions.forEach { (key, c) -> raiseAlertOnce(key, c, now) }
    }

    // ------------------------------------------------------------ alerts

    private fun raiseAlertOnce(key: String, condition: AlertCondition, nowMillis: Long) {
        tracker.raise(key, condition, nowMillis)?.let(::addAlert)
    }

    private fun addAlert(fired: FiredAlert) {
        val (title, detail, category) = fired.condition
        val occurredAtMillis = fired.occurredAtMillis
        val id = (_alerts.value.maxOfOrNull { it.id } ?: 0) + 1
        val alert = AlertItem(
            id = id,
            title = title,
            detail = detail,
            time = formatClockTime(occurredAtMillis),
            occurredAtMillis = occurredAtMillis,
            category = category,
            unread = true,
            isToday = true
        )
        _alerts.value = listOf(alert) + _alerts.value
        prefs.saveAlerts(_alerts.value)
        // Face down is always notified, even with alert notifications switched off.
        if (_notificationsEnabled.value || category == AlertCategory.BocaAbajo) notifier.postAlert(alert)
    }

    /** Ends the pause and notifies only the held events that are still active. */
    private fun endPause() {
        _pausedUntil.value = null
        tracker.resume().forEach(::addAlert)
    }

    fun pauseAlerts(minutes: Int) {
        val until = timeAfterMinutes(minutes)
        tracker.pause(until)
        _pausedUntil.value = until
        pauseJob?.cancel()
        pauseJob = scope.launch {
            delay(until - System.currentTimeMillis())
            endPause()
            _messages.tryEmit("Las alertas se reanudaron.")
        }
        _messages.tryEmit("Alertas en pausa hasta ${formatClockTime(until)}. La alerta de boca abajo sigue activa.")
    }

    fun resumeAlerts() {
        pauseJob?.cancel()
        endPause()
        _messages.tryEmit("Las alertas se reanudaron.")
    }

    fun markAllRead() {
        _alerts.value = _alerts.value.map { it.copy(unread = false) }
        prefs.saveAlerts(_alerts.value)
    }

    fun markRead(id: Int) {
        _alerts.value = _alerts.value.map { if (it.id == id) it.copy(unread = false) else it }
        prefs.saveAlerts(_alerts.value)
    }

    // ------------------------------------------------------------ settings

    fun saveZones(zones: List<Zone>) {
        _zones.value = zones
        prefs.saveZones(zones)
        scope.launch { bridge.publishZones(zones) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _notificationsEnabled.value = enabled
        prefs.notificationsEnabled = enabled
    }

    fun setDarkTheme(enabled: Boolean) {
        _darkTheme.value = enabled
        prefs.darkTheme = enabled
    }

    fun manualHost(device: Esp32Device): String? = prefs.manualHost(device)

    fun setManualHost(device: Esp32Device, host: String?) {
        prefs.setManualHost(device, host)
        bridge.setManualHost(device, host)
    }

    fun canPostNotifications(): Boolean = notifier.canPost()

    /** Short text for the persistent notification. */
    fun monitoringSummary(state: ConnectionState = _connection.value): String = when (state) {
        ConnectionState.Buscando -> "Buscando dispositivos en la red de la casa…"
        ConnectionState.Connected -> "Cámara y sensor conectados"
        ConnectionState.AudioTempOffline -> "Cámara conectada · sensor de sonido sin conexión"
        ConnectionState.CameraOffline -> "Cámara sin conexión · sensor de sonido conectado"
        ConnectionState.Stale -> "Sin datos recientes de los dispositivos"
        ConnectionState.Offline -> "Sin conexión con los dispositivos"
    }
}
