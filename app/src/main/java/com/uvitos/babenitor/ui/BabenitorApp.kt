package com.uvitos.babenitor.ui

import com.uvitos.babenitor.data.*
import com.uvitos.babenitor.model.*
import com.uvitos.babenitor.ui.screens.*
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uvitos.babenitor.ui.theme.AccentBlue
import com.uvitos.babenitor.ui.theme.AccentIndigo
import com.uvitos.babenitor.ui.theme.BabenitorTheme
import com.uvitos.babenitor.ui.theme.TextSecondaryDark
import com.uvitos.babenitor.ui.theme.TextSecondaryLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    Inicio("Inicio"),
    Zonas("Zonas"),
    Alertas("Alertas"),
    Ajustes("Ajustes")
}

private fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.Inicio -> Icons.Default.Home
    AppTab.Zonas -> Icons.Default.Map
    AppTab.Alertas -> Icons.Default.Notifications
    AppTab.Ajustes -> Icons.Default.Settings
}

@Composable
fun BabenitorApp(alertToOpen: Int? = null, onAlertOpened: () -> Unit = {}) {
    val repo = MonitorRepository
    var currentTab by remember { mutableStateOf(AppTab.Inicio) }
    val darkTheme by repo.darkTheme.collectAsStateWithLifecycle()
    val connection by repo.connection.collectAsStateWithLifecycle()
    val telemetry by repo.telemetry.collectAsStateWithLifecycle()
    val zones by repo.zones.collectAsStateWithLifecycle()
    val alerts by repo.alerts.collectAsStateWithLifecycle()
    val pausedUntilMillis by repo.pausedUntil.collectAsStateWithLifecycle()
    var listening by remember { mutableStateOf(false) }

    // Re-check the Android permission whenever the app comes back to the foreground.
    var permissionCheck by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) {
        permissionCheck++
        onPauseOrDispose { }
    }
    val notificationPermissionGranted = remember(permissionCheck) { repo.canPostNotifications() }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(Unit) {
        repo.messages.collect { notify(it) }
    }

    // A tapped notification opens Alertas; the screen then shows that alert.
    LaunchedEffect(alertToOpen) {
        if (alertToOpen != null) currentTab = AppTab.Alertas
    }

    LaunchedEffect(connection) {
        if (!connection.liveAudioAvailable) listening = false
    }

    fun toggleListening() {
        if (!listening && !connection.liveAudioAvailable) {
            notify("El audio en vivo aún no está disponible.")
            return
        }
        listening = !listening
        scope.launch { repo.bridge.setLiveAudio(listening) }
    }

    // Refresh "hace X s" labels and the 24 h window.
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val cutoffMillis = nowMillis - 24L * 60L * 60L * 1000L
    val visibleAlerts = alerts.filter { it.occurredAtMillis >= cutoffMillis }
    val pausedLabel = pausedUntilMillis?.let(::formatClockTime)

    BabenitorTheme(darkTheme = darkTheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    containerColor = if (darkTheme) com.uvitos.babenitor.ui.theme.CardDark
                    else com.uvitos.babenitor.ui.theme.CardLight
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
                        telemetry = telemetry,
                        zones = zones,
                        pausedUntil = pausedLabel,
                        listening = listening,
                        notificationPermissionGranted = notificationPermissionGranted,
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
                            repo.saveZones(updated)
                            notify("Cambios guardados")
                        },
                        onNotify = { notify(it) }
                    )

                    AppTab.Alertas -> AlertsScreen(
                        alerts = visibleAlerts,
                        alertToOpen = alertToOpen,
                        onAlertOpened = onAlertOpened,
                        pausedUntil = pausedLabel,
                        onBack = { currentTab = AppTab.Inicio },
                        onPause = { repo.pauseAlerts(it) },
                        onResume = { repo.resumeAlerts() },
                        onMarkAllRead = {
                            repo.markAllRead()
                            notify("Todas las alertas están marcadas como leídas")
                        },
                        onAlertClick = { id -> repo.markRead(id) }
                    )

                    AppTab.Ajustes -> SettingsScreen(
                        darkTheme = darkTheme,
                        notificationPermissionGranted = notificationPermissionGranted,
                        telemetry = telemetry,
                        nowMillis = nowMillis,
                        onBack = { currentTab = AppTab.Inicio },
                        onDarkThemeChange = { repo.setDarkTheme(it) },
                        manualHost = { repo.manualHost(it) },
                        onManualHostChange = { device, host ->
                            repo.setManualHost(device, host)
                            notify(if (host.isNullOrBlank()) "Se usará la búsqueda automática." else "Dirección guardada.")
                        },
                        onProbe = { host -> repo.bridge.probe(host) }
                    )
                }
            }
        }
    }
}
