package com.uvitos.babenitor.ui.screens

import com.uvitos.babenitor.alerts.*
import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.model.*
import com.uvitos.babenitor.ui.components.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.uvitos.babenitor.ui.theme.AccentBlue
import com.uvitos.babenitor.ui.theme.AccentIndigo
import com.uvitos.babenitor.ui.theme.RiskRed
import com.uvitos.babenitor.ui.theme.SafeGreen
import com.uvitos.babenitor.ui.theme.WarningAmber
import java.util.Locale

private val CameraBackdrop = Color(0xFF20273D)

@Composable
fun HomeScreen(
    connection: ConnectionState,
    telemetry: Esp32TelemetrySnapshot,
    nowMillis: Long,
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
    val audioAvailable = connection.liveAudioAvailable

    val camera = freshCameraStatus(telemetry)
    val audioTemp = freshAudioTempStatus(telemetry)
    val babyDetected = camera?.present == true
    val faceDown = camera?.faceDown == true
    val soundState = audioTemp?.soundState ?: SoundState.NoDisponible
    val soundAvailable = audioTemp != null && soundState != SoundState.NoDisponible
    val zoneHere = camera?.takeIf { it.present }?.let { c -> zones.firstOrNull { it.area.contains(c.x, c.y) } }
    val zoneProblem = camera?.takeIf { it.present }?.let { c ->
        zones.any { z ->
            val inside = z.area.contains(c.x, c.y)
            (z.type == ZoneType.Segura && !inside) || (z.type == ZoneType.Riesgo && inside)
        }
    } == true

    val locationValue = when {
        camera == null -> "Sin datos recientes"
        !babyDetected -> "No detectado"
        zoneHere != null -> "En ${zoneHere.name}"
        else -> "En la habitación"
    } + if (camera?.nearEdge == true && babyDetected) " · cerca del borde" else ""
    val postureValue = when {
        camera == null -> "Sin datos recientes"
        !babyDetected -> "—"
        else -> camera.posture.label
    }
    val temperatureValue = audioTemp?.temperatureCelsius
        ?.let { String.format(Locale.forLanguageTag("es-CO"), "%.1f °C", it) }
        ?: "Temperatura no disponible"
    val soundValue = when {
        !soundAvailable -> "Audio no disponible"
        soundState == SoundState.Llanto -> "Llanto"
        soundState == SoundState.SonidoFuerte -> "Sonido fuerte"
        else -> "Tranquilo"
    }
    val lastSeen = maxOf(telemetry.camera.link.lastSeenAtMillis, telemetry.audioTemp.link.lastSeenAtMillis)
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
            connection == ConnectionState.AudioTempOffline ||
            connection == ConnectionState.Stale
        StatusPill(
            text = connection.label,
            containerColor = if (connectionError) RiskRed.copy(alpha = 0.16f)
            else SafeGreen.copy(alpha = 0.16f),
            contentColor = if (connectionError) RiskRed else SafeGreen
        )

        Spacer(Modifier.height(14.dp))
        if (faceDown) {
            FaceDownBanner()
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
            camera = camera,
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
                        icon = Icons.Default.Person,
                        label = "Posición",
                        value = postureValue,
                        valueColor = when {
                            camera == null -> RiskRed
                            faceDown -> RiskRed
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    InfoRow(
                        icon = Icons.Default.Info,
                        label = "Temperatura",
                        value = temperatureValue,
                        valueColor = if (audioTemp?.temperatureCelsius == null) RiskRed else MaterialTheme.colorScheme.onSurface
                    )
                    InfoRow(
                        icon = Icons.Default.VolumeUp,
                        label = "Sonido",
                        value = soundValue,
                        valueColor = if (!soundAvailable) RiskRed else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val safe = camera != null && babyDetected && !faceDown && !zoneProblem
                        StatusPill(
                            text = when {
                                camera == null -> "Sin datos"
                                !babyDetected -> "No detectado"
                                faceDown -> "Boca abajo"
                                zoneProblem -> "Revisar zona"
                                else -> "Segura"
                            },
                            containerColor = when {
                                safe -> SafeGreen.copy(alpha = 0.16f)
                                faceDown -> RiskRed.copy(alpha = 0.16f)
                                else -> WarningAmber.copy(alpha = 0.16f)
                            },
                            contentColor = when {
                                safe -> SafeGreen
                                faceDown -> RiskRed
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

                    val updateLabel = when {
                        lastSeen == 0L -> "Todavía no se recibieron datos"
                        stale -> "Último dato recibido hace más de 30 s"
                        else -> "Actualizado hace ${((nowMillis - lastSeen) / 1000L).coerceAtLeast(0L)} s"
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
private fun FaceDownBanner() {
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
                    text = "Bebé boca abajo",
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

@Composable
private fun CameraPreviewCard(
    connection: ConnectionState,
    camera: CameraStatus?,
    zones: List<Zone>
) {
    val statusMessage = when {
        connection == ConnectionState.Buscando -> "Buscando la cámara…"
        connection == ConnectionState.Offline -> "Sin conexión con Babenitor"
        !connection.cameraAvailable -> "Cámara desconectada"
        camera == null -> "Sin datos recientes"
        else -> null
    }
    val image = rememberCameraImage(CAMERA_IMAGE_DEBUG, enabled = statusMessage == null)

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

            // The camera frame is 320x240; zones and the baby position are 0..1 of it.
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CameraBackdrop)
            ) {
                val width = maxWidth
                val height = maxHeight

                if (statusMessage == null) {
                    if (image != null) {
                        Image(
                            bitmap = image,
                            contentDescription = "Imagen de la cámara",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.FillBounds
                        )
                    } else {
                        Text(
                            text = "Cargando imagen…",
                            modifier = Modifier.align(Alignment.Center),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                    zones.forEach { zone ->
                        CameraZoneOverlay(zone.area, width, height, zone.type)
                    }
                    if (camera != null && camera.present) {
                        val dot = 16.dp
                        Box(
                            Modifier
                                .offset(x = width * camera.x - dot / 2, y = height * camera.y - dot / 2)
                                .size(dot)
                                .clip(CircleShape)
                                .background(if (camera.faceDown) RiskRed else SafeGreen)
                                .border(2.dp, Color.White, CircleShape)
                        )
                    }
                } else {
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
