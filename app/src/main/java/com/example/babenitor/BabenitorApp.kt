package com.example.babenitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.babenitor.ui.theme.AccentBlue
import com.example.babenitor.ui.theme.AccentIndigo
import com.example.babenitor.ui.theme.BabenitorTheme
import com.example.babenitor.ui.theme.TextSecondaryDark
import com.example.babenitor.ui.theme.TextSecondaryLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    Inicio("Inicio"),
    Zonas("Zonas"),
    Alertas("Alertas"),
    Ajustes("Ajustes")
}

private data class PendingAlert(
    val title: String,
    val detail: String,
    val category: AlertCategory
)

private fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.Inicio -> Icons.Default.Home
    AppTab.Zonas -> Icons.Default.Map
    AppTab.Alertas -> Icons.Default.Notifications
    AppTab.Ajustes -> Icons.Default.Settings
}

@Composable
fun BabenitorApp() {
    var currentTab by remember { mutableStateOf(AppTab.Inicio) }
    var darkTheme by remember { mutableStateOf(false) }
    var connection by remember { mutableStateOf(ConnectionState.Connected) }
    var babyDetected by remember { mutableStateOf(true) }
    var soundState by remember { mutableStateOf(SoundState.Tranquilo) }
    var notificationsEnabled by remember { mutableStateOf(true) }
    var alertsPausedUntilMillis by remember { mutableStateOf<Long?>(null) }
    var listening by remember { mutableStateOf(false) }
    var zones by remember { mutableStateOf(defaultZones()) }
    var alerts by remember { mutableStateOf(defaultAlerts()) }
    var nextAlertId by remember { mutableStateOf(7) }
    var activeEventKeys by remember { mutableStateOf(emptySet<String>()) }
    var pendingAlerts by remember { mutableStateOf(emptyMap<String, PendingAlert>()) }

    val esp32Bridge = remember { Esp32BridgeFactory.create() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun addAlert(title: String, detail: String, category: AlertCategory) {
        val now = System.currentTimeMillis()
        val id = nextAlertId
        nextAlertId = id + 1
        alerts = listOf(
            AlertItem(
                id = id,
                title = title,
                detail = detail,
                time = formatClockTime(now),
                occurredAtMillis = now,
                category = category,
                unread = true,
                isToday = isSameCalendarDay(now, now)
            )
        ) + alerts
    }

    fun flushPendingAlerts() {
        pendingAlerts.values.forEach { addAlert(it.title, it.detail, it.category) }
        pendingAlerts = emptyMap()
    }

    fun isPaused(): Boolean =
        alertsPausedUntilMillis?.let { it > System.currentTimeMillis() } == true

    fun raiseAlertOnce(key: String, title: String, detail: String, category: AlertCategory) {
        if (key in activeEventKeys) return
        activeEventKeys = activeEventKeys + key

        if (isPaused()) {
            pendingAlerts = pendingAlerts + (key to PendingAlert(title, detail, category))
            return
        }
        addAlert(title, detail, category)
    }

    fun clearEvent(key: String) {
        activeEventKeys = activeEventKeys - key
    }

    fun handleConnectionChange(newState: ConnectionState) {
        val previous = connection
        if (previous == newState) return
        connection = newState
        if (!newState.liveAudioAvailable) listening = false

        when {
            newState == ConnectionState.Offline -> {
                raiseAlertOnce(
                    key = "phone_offline",
                    title = "Sin conexión con Babenitor",
                    detail = "El celular perdió la conexión con la red de la casa.",
                    category = AlertCategory.Conexion
                )
            }

            newState == ConnectionState.Stale -> {
                // "Sin datos recientes" is a UI state, not a device disconnection.
            }

            !previous.cameraAvailable && newState.cameraAvailable -> {
                clearEvent("camera_offline")
                addAlert(
                    "Conexión recuperada",
                    "Dispositivo de cámara conectado de nuevo",
                    AlertCategory.Conexion
                )
            }

            previous.cameraAvailable && !newState.cameraAvailable -> {
                raiseAlertOnce(
                    key = "camera_offline",
                    title = "Desconexión",
                    detail = "Dispositivo de cámara desconectado: el monitoreo de ubicación y sonido no está activo.",
                    category = AlertCategory.Conexion
                )
            }

            !previous.temperatureAvailable && newState.temperatureAvailable -> {
                addAlert(
                    "Conexión recuperada",
                    "Dispositivo de temperatura conectado de nuevo",
                    AlertCategory.Conexion
                )
            }

            previous.temperatureAvailable && !newState.temperatureAvailable -> {
                raiseAlertOnce(
                    key = "temperature_offline",
                    title = "Desconexión",
                    detail = "Dispositivo de temperatura desconectado: el monitoreo de temperatura no está activo.",
                    category = AlertCategory.Conexion
                )
            }
        }
    }

    fun handleSoundStateChange(newState: SoundState) {
        val previous = soundState
        soundState = newState
        when (newState) {
            SoundState.Llanto -> raiseAlertOnce(
                key = "llanto",
                title = "El bebé está llorando",
                detail = "Llanto detectado en la habitación.",
                category = AlertCategory.Llanto
            )

            SoundState.SonidoFuerte -> raiseAlertOnce(
                key = "sonido_fuerte",
                title = "Sonido fuerte en la habitación",
                detail = "Se superó el umbral de sonido dentro del cuarto.",
                category = AlertCategory.Sonido
            )

            SoundState.Tranquilo, SoundState.NoDisponible -> {
                clearEvent("llanto")
                clearEvent("sonido_fuerte")
            }
        }
        if (previous == SoundState.NoDisponible && newState != SoundState.NoDisponible) {
            addAlert(
                "Conexión recuperada",
                "El micrófono volvió a enviar audio",
                AlertCategory.Conexion
            )
        }
    }

    fun toggleListening() {
        if (!listening && !connection.liveAudioAvailable) {
            notify("El audio en vivo solo está disponible conectado al Wi-Fi de la casa.")
            return
        }
        listening = !listening
        if (esp32Bridge.isReady) {
            scope.launch { esp32Bridge.setLiveAudio(listening) }
        }
    }

    fun pauseAlerts(minutes: Int) {
        val until = timeAfterMinutes(minutes)
        alertsPausedUntilMillis = until
        if (esp32Bridge.isReady) {
            scope.launch { esp32Bridge.setAlertsPaused(until) }
        }
        notify("Alertas en pausa hasta ${formatClockTime(until)}")
    }

    fun resumeAlerts() {
        alertsPausedUntilMillis = null
        if (esp32Bridge.isReady) {
            scope.launch { esp32Bridge.setAlertsPaused(null) }
        }
        flushPendingAlerts()
        notify("Las alertas se reanudaron.")
    }

    LaunchedEffect(alertsPausedUntilMillis) {
        val until = alertsPausedUntilMillis ?: return@LaunchedEffect
        while (true) {
            val remaining = until - System.currentTimeMillis()
            if (remaining <= 0L) {
                alertsPausedUntilMillis = null
                flushPendingAlerts()
                notify("Las alertas se reanudaron.")
                break
            }
            delay(minOf(remaining, 1_000L))
        }
    }

    // No ESP-32 transport is started here. This collector becomes active only
    // when a real bridge implementation is supplied by Esp32BridgeFactory.
    LaunchedEffect(esp32Bridge) {
        if (!esp32Bridge.isReady) return@LaunchedEffect
        esp32Bridge.telemetry.collect { snapshot ->
            val lastSeen = maxOf(
                snapshot.camera.lastSeenAtMillis,
                snapshot.temperature.lastSeenAtMillis
            )
            val fresh = System.currentTimeMillis() - lastSeen <= 30_000L
            connection = when {
                !fresh -> ConnectionState.Stale
                !snapshot.camera.connected -> ConnectionState.CameraOffline
                !snapshot.temperature.connected -> ConnectionState.TemperatureOffline
                else -> ConnectionState.Connected
            }
            babyDetected = snapshot.camera.babyDetected ?: false
            handleSoundStateChange(snapshot.camera.soundState ?: SoundState.NoDisponible)
        }
    }

    val nowMillis = System.currentTimeMillis()
    val cutoffMillis = nowMillis - 24L * 60L * 60L * 1000L
    val visibleAlerts = alerts.filter { it.occurredAtMillis in cutoffMillis..nowMillis }
    val pausedLabel = alertsPausedUntilMillis?.let(::formatClockTime)

    BabenitorTheme(darkTheme = darkTheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    containerColor = if (darkTheme) com.example.babenitor.ui.theme.CardDark
                    else com.example.babenitor.ui.theme.CardLight
                ) {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(tabIcon(tab), contentDescription = null) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AccentIndigo,
                                selectedTextColor = AccentIndigo,
                                unselectedIconColor = if (darkTheme) TextSecondaryDark else TextSecondaryLight,
                                unselectedTextColor = if (darkTheme) TextSecondaryDark else TextSecondaryLight,
                                indicatorColor = AccentBlue.copy(alpha = 0.18f)
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(Modifier.padding(innerPadding)) {
                when (currentTab) {
                    AppTab.Inicio -> HomeScreen(
                        connection = connection,
                        babyDetected = babyDetected,
                        soundState = soundState,
                        zones = zones,
                        pausedUntil = pausedLabel,
                        listening = listening,
                        notificationsEnabled = notificationsEnabled,
                        lastAlert = visibleAlerts.maxByOrNull { it.occurredAtMillis },
                        onListenClick = { toggleListening() },
                        onOpenAlerts = { currentTab = AppTab.Alertas },
                        onOpenZones = { currentTab = AppTab.Zonas },
                        onOpenSettings = { currentTab = AppTab.Ajustes }
                    )

                    AppTab.Zonas -> ZonesScreen(
                        zones = zones,
                        connection = connection,
                        onBack = { currentTab = AppTab.Inicio },
                        onSaveZones = { updated ->
                            zones = updated
                            if (esp32Bridge.isReady) {
                                scope.launch { esp32Bridge.publishZones(updated) }
                            }
                            notify("Cambios guardados")
                        },
                        onNotify = { notify(it) }
                    )

                    AppTab.Alertas -> AlertsScreen(
                        alerts = visibleAlerts,
                        pausedUntil = pausedLabel,
                        onBack = { currentTab = AppTab.Inicio },
                        onMarkAllRead = {
                            alerts = alerts.map { it.copy(unread = false) }
                            notify("Todas las alertas están marcadas como leídas")
                        },
                        onAlertClick = { id ->
                            alerts = alerts.map { if (it.id == id) it.copy(unread = false) else it }
                        }
                    )

                    AppTab.Ajustes -> SettingsScreen(
                        darkTheme = darkTheme,
                        onBack = { currentTab = AppTab.Inicio },
                        onDarkThemeChange = { darkTheme = it }
                    )
                }
            }
        }
    }
}
