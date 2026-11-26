package com.example.babenitor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.babenitor.ui.theme.AccentBlue
import com.example.babenitor.ui.theme.AccentIndigo
import com.example.babenitor.ui.theme.RiskRed
import com.example.babenitor.ui.theme.SafeGreen
import com.example.babenitor.ui.theme.WarningAmber

private val CameraBackdrop = Color(0xFF20273D)
private val CameraFloor = Color(0xFF303A57)

@Composable
fun HomeScreen(
    connection: ConnectionState,
    babyDetected: Boolean,
    soundState: SoundState,
    zones: List<Zone>,
    pausedUntil: String?,
    listening: Boolean,
    notificationsEnabled: Boolean,
    lastAlert: AlertItem?,
    onListenClick: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenZones: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val scrollState = rememberScrollState()
    val offline = connection == ConnectionState.Offline
    val stale = !connection.dataFresh
    val cameraAvailable = connection.cameraAvailable
    val temperatureAvailable = connection.temperatureAvailable
    val audioAvailable = connection.liveAudioAvailable

    val locationValue = when {
        !cameraAvailable || stale -> "Sin datos recientes"
        !babyDetected -> "No detectado"
        else -> zones.firstOrNull { it.type == ZoneType.Segura }?.name?.let { "En $it" }
            ?: "En la habitación"
    }
    val temperatureValue =
        if (!temperatureAvailable || stale) "Temperatura no disponible" else "36,7 °C"
    val soundValue = when {
        !audioAvailable -> "Audio no disponible"
        soundState == SoundState.Llanto -> "Llanto"
        soundState == SoundState.SonidoFuerte -> "Sonido fuerte"
        else -> "Tranquilo"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Buenas noches",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Habitación del bebé",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
            connection == ConnectionState.TemperatureOffline ||
            connection == ConnectionState.Stale
        StatusPill(
            text = connection.label,
            containerColor = if (connectionError) RiskRed.copy(alpha = 0.16f)
            else SafeGreen.copy(alpha = 0.16f),
            contentColor = if (connectionError) RiskRed else SafeGreen
        )

        Spacer(Modifier.height(14.dp))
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
        if (!notificationsEnabled) {
            DemoBanner(
                text = "Las notificaciones están desactivadas: no recibirás alertas.",
                containerColor = WarningAmber.copy(alpha = 0.14f),
                contentColor = WarningAmber,
                actionLabel = "Activar",
                onAction = onOpenSettings
            )
            Spacer(Modifier.height(10.dp))
        }

        CameraPreviewCard(
            connection = connection,
            babyDetected = babyDetected,
            zones = zones
        )
        Spacer(Modifier.height(14.dp))

        if (!offline) {
            SectionCard {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Estado actual",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            text = "Cuna · Habitación",
                            containerColor = AccentBlue.copy(alpha = 0.16f),
                            contentColor = AccentIndigo
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    InfoRow(
                        icon = Icons.Default.Place,
                        label = "Ubicación",
                        value = locationValue,
                        valueColor = if (!cameraAvailable || stale) RiskRed else MaterialTheme.colorScheme.onSurface
                    )
                    InfoRow(
                        icon = Icons.Default.Info,
                        label = "Temperatura",
                        value = temperatureValue,
                        valueColor = if (!temperatureAvailable || stale) RiskRed else MaterialTheme.colorScheme.onSurface
                    )
                    InfoRow(
                        icon = Icons.Default.VolumeUp,
                        label = "Sonido",
                        value = soundValue,
                        valueColor = if (!audioAvailable) RiskRed else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = when {
                                !cameraAvailable || stale -> "Sin datos"
                                !babyDetected -> "No detectado"
                                else -> "Segura"
                            },
                            containerColor = if (cameraAvailable && babyDetected && !stale) {
                                SafeGreen.copy(alpha = 0.16f)
                            } else {
                                WarningAmber.copy(alpha = 0.16f)
                            },
                            contentColor = if (cameraAvailable && babyDetected && !stale) {
                                SafeGreen
                            } else {
                                WarningAmber
                            }
                        )
                        StatusPill(
                            text = when (soundState) {
                                SoundState.Llanto -> "Llanto"
                                SoundState.SonidoFuerte -> "Sonido fuerte"
                                SoundState.Tranquilo -> if (audioAvailable) "Normal" else "—"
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

                    val updateLabel = when {
                        stale -> "Último dato recibido hace más de 30 s"
                        else -> "Actualizado hace 5 s"
                    }
                    Text(
                        text = updateLabel,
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
    }
}

@Composable
private fun CameraPreviewCard(
    connection: ConnectionState,
    babyDetected: Boolean,
    zones: List<Zone>
) {
    val available = connection.cameraAvailable && connection.dataFresh
    val statusMessage = when {
        connection == ConnectionState.Offline -> "Sin conexión con Babenitor"
        connection == ConnectionState.Stale -> "Sin datos recientes"
        !connection.cameraAvailable -> "Cámara desconectada"
        !babyDetected -> "No detectado"
        else -> null
    }

    SectionCard {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Cámara de la habitación",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = if (statusMessage == null) "EN VIVO" else "SIN SEÑAL",
                    containerColor = if (statusMessage == null) {
                        SafeGreen.copy(alpha = 0.16f)
                    } else {
                        RiskRed.copy(alpha = 0.16f)
                    },
                    contentColor = if (statusMessage == null) SafeGreen else RiskRed
                )
            }
            Spacer(Modifier.height(10.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CameraBackdrop)
            ) {
                val width = maxWidth
                val height = maxHeight

                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.90f)
                        .fillMaxHeight(0.55f)
                        .background(
                            CameraFloor,
                            RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                        )
                )
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = height * 0.10f)
                        .size(width * 0.28f, height * 0.05f)
                        .background(Color(0xFF3B4669), RoundedCornerShape(4.dp))
                )
                Box(
                    Modifier
                        .offset(x = width * 0.10f, y = height * 0.62f)
                        .size(width * 0.22f, height * 0.10f)
                        .background(Color(0xFF5A4B3C), RoundedCornerShape(6.dp))
                )

                if (available && statusMessage == null) {
                    zones.forEach { zone ->
                        CameraZoneOverlay(zone.area, width, height, zone.type)
                    }
                    Box(
                        Modifier
                            .offset(x = width * 0.46f, y = height * 0.55f)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(SafeGreen)
                    )
                }

                if (statusMessage != null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = RiskRed,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = if (statusMessage == null) {
                    "Vista local · no se guardan grabaciones"
                } else {
                    "La imagen no está disponible en este momento."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CameraZoneOverlay(
    area: ZoneRect,
    width: Dp,
    height: Dp,
    type: ZoneType
) {
    val color = if (type == ZoneType.Segura) SafeGreen else RiskRed
    Box(
        modifier = Modifier
            .offset(x = width * area.left, y = height * area.top)
            .size(width * area.width, height * area.height)
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
    )
}
