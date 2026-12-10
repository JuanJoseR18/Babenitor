package com.uvitos.babenitor.ui.screens

import com.uvitos.babenitor.alerts.*
import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import com.uvitos.babenitor.ui.components.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uvitos.babenitor.ui.theme.AccentBlue
import com.uvitos.babenitor.ui.theme.AccentIndigo
import com.uvitos.babenitor.ui.theme.RiskRed
import com.uvitos.babenitor.ui.theme.SafeGreen
import com.uvitos.babenitor.ui.theme.WarningAmber

@Composable
fun HomeScreen(
    connection: ConnectionState,
    telemetry: Esp32TelemetrySnapshot,
    zones: List<Zone>,
    pausedUntil: String?,
    listening: Boolean,
    notificationPermissionGranted: Boolean,
    lastAlert: AlertItem?,
    onListenClick: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenZones: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val scrollState = rememberScrollState()
    val offline = connection == ConnectionState.Offline
    val audioAvailable = connection.liveAudioAvailable

    val camera = freshCameraStatus(telemetry)
    val audioTemp = freshAudioTempStatus(telemetry)
    val babyDetected = camera?.present == true
    // The camera's safety event to show at the top, if any (same rule as the alerts).
    val safetyEvent = camera?.let { safetyConditions(it).values.firstOrNull() }
    val safetyProblem = safetyEvent != null
    val soundState = audioTemp?.soundState ?: SoundState.NoDisponible
    val soundAvailable = audioTemp != null && soundState != SoundState.NoDisponible
    val zoneProblem = camera?.takeIf { it.present }
        ?.let { zoneConditions(it.x, it.y, zones).isNotEmpty() } == true

    val status = homeStatus(telemetry, zones)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Habitación del bebé",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.size(44.dp),
                shape = MaterialTheme.shapes.large,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue.copy(alpha = 0.18f),
                    contentColor = AccentIndigo
                )
            ) {
                Icon(Icons.Default.Person, contentDescription = "Ajustes")
            }
        }

        Spacer(Modifier.height(12.dp))
        val connectionError = connection == ConnectionState.Offline ||
            connection == ConnectionState.CameraOffline ||
            connection == ConnectionState.AudioTempOffline ||
            connection == ConnectionState.Stale
        StatusPill(
            text = connection.label,
            containerColor = if (connectionError) RiskRed.copy(alpha = 0.16f)
            else SafeGreen.copy(alpha = 0.16f),
            contentColor = if (connectionError) RiskRed else SafeGreen
        )

        Spacer(Modifier.height(14.dp))
        if (safetyEvent != null) {
            SafetyBanner(safetyEvent.title)
            Spacer(Modifier.height(10.dp))
        }
        connectionBanner(connection)?.let { (message, icon) ->
            DemoBanner(
                text = message,
                icon = icon,
                containerColor = RiskRed.copy(alpha = 0.12f),
                contentColor = RiskRed,
                actionLabel = "Revisar",
                onAction = onOpenSettings
            )
            Spacer(Modifier.height(10.dp))
        }
        if (zones.isEmpty()) {
            DemoBanner(
                text = "No hay zonas configuradas: no recibirás alertas de ubicación.",
                containerColor = WarningAmber.copy(alpha = 0.14f),
                contentColor = WarningAmber,
                actionLabel = "Configurar",
                onAction = onOpenZones
            )
            Spacer(Modifier.height(10.dp))
        }
        pausedBanner(pausedUntil)?.let {
            DemoBanner(text = it, icon = pausedIcon())
            Spacer(Modifier.height(10.dp))
        }
        if (!notificationPermissionGranted) {
            DemoBanner(
                text = "Las notificaciones están desactivadas: no recibirás alertas.",
                containerColor = WarningAmber.copy(alpha = 0.14f),
                contentColor = WarningAmber,
                actionLabel = "Activar",
                onAction = onOpenSettings
            )
            Spacer(Modifier.height(10.dp))
        }

        if (!offline) {
            SectionCard {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        text = "Estado actual",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(
                        icon = Icons.Default.Place,
                        label = "Ubicación",
                        value = status.location,
                        valueColor = if (camera == null) RiskRed else MaterialTheme.colorScheme.onSurface
                    )
                    InfoRow(
                        icon = Icons.Default.Person,
                        label = "Posición",
                        value = status.posture,
                        valueColor = when {
                            camera == null -> RiskRed
                            safetyProblem -> RiskRed
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    InfoRow(
                        icon = Icons.Default.Info,
                        label = "Temperatura",
                        value = status.temperature,
                        valueColor = audioTemp?.temperatureCelsius
                            ?.takeUnless(::temperatureOutOfRange)
                            ?.let { MaterialTheme.colorScheme.onSurface } ?: RiskRed
                    )
                    InfoRow(
                        icon = Icons.Default.VolumeUp,
                        label = "Sonido",
                        value = status.sound,
                        valueColor = if (!soundAvailable) RiskRed else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val safe = camera != null && babyDetected && !safetyProblem && !zoneProblem
                        StatusPill(
                            text = when {
                                camera == null -> "Sin datos"
                                safetyProblem -> "Revisar ahora"
                                !babyDetected -> "No detectado"
                                zoneProblem -> "Revisar zona"
                                else -> "Segura"
                            },
                            containerColor = when {
                                safe -> SafeGreen.copy(alpha = 0.16f)
                                safetyProblem -> RiskRed.copy(alpha = 0.16f)
                                else -> WarningAmber.copy(alpha = 0.16f)
                            },
                            contentColor = when {
                                safe -> SafeGreen
                                safetyProblem -> RiskRed
                                else -> WarningAmber
                            }
                        )
                        StatusPill(
                            text = when (soundState) {
                                SoundState.Llanto -> "Llanto"
                                SoundState.SonidoFuerte -> "Sonido fuerte"
                                SoundState.Tranquilo -> if (soundAvailable) "Normal" else "—"
                                SoundState.NoDisponible -> "—"
                            },
                            containerColor = AccentBlue.copy(alpha = 0.16f),
                            contentColor = AccentIndigo
                        )
                        StatusPill(
                            text = if (zones.isEmpty()) "Sin zonas" else "${zones.size} zonas",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (audioAvailable) {
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = onListenClick,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentIndigo,
                                contentColor = androidx.compose.ui.graphics.Color.White
                            )
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(if (listening) "Detener" else "Escuchar")
                        }
                        if (listening) {
                            Text(
                                text = "Escuchando la habitación en vivo…",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentIndigo,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }

                    Text(
                        text = status.lastUpdate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionCard(
            modifier = Modifier.clickable { onOpenAlerts() }
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    tint = RiskRed,
                    modifier = Modifier.size(28.dp)
                )
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(
                        text = "Última alerta: ${lastAlert?.title?.lowercase() ?: "sin alertas"}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = lastAlert?.let {
                            "${if (it.isToday) "Hoy" else "Ayer"}, ${it.time}"
                        } ?: "No hubo alertas en las últimas 24 horas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = "Babenitor es una ayuda para la vigilancia y no reemplaza la supervisión de un adulto " +
                "ni es un dispositivo médico o de seguridad certificado.",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun SafetyBanner(title: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = RiskRed, contentColor = Color.White)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(32.dp))
            Column(Modifier.padding(start = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Revisa la cuna ahora.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
