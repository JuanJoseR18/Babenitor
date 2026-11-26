package com.example.babenitor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.babenitor.ui.theme.AccentIndigo
import com.example.babenitor.ui.theme.RiskRed
import com.example.babenitor.ui.theme.SafeGreen
import com.example.babenitor.ui.theme.WarningAmber
import java.util.UUID
import kotlin.math.abs

private val RoomBackground = Color(0xFF232B43)
private val RoomFloor = Color(0xFF34405F)

@Composable
fun ZonesScreen(
    zones: List<Zone>,
    connection: ConnectionState,
    onBack: () -> Unit,
    onSaveZones: (List<Zone>) -> Unit,
    onNotify: (String) -> Unit
) {
    var draftZones by remember(zones) { mutableStateOf(zones) }
    var showEditor by remember { mutableStateOf(false) }
    var editingZoneId by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf(ZoneType.Segura) }
    var pendingArea by remember { mutableStateOf<ZoneRect?>(null) }
    var placingArea by remember { mutableStateOf(false) }

    val cameraAvailable = connection.cameraAvailable
    val offline = connection == ConnectionState.Offline
    val canEdit = cameraAvailable

    fun startNewZone() {
        editingZoneId = null
        newName = ""
        newType = ZoneType.Segura
        pendingArea = null
        placingArea = true
        showEditor = false
        onNotify("Arrastra sobre la imagen para marcar el área.")
    }

    fun startEditZone(zone: Zone) {
        editingZoneId = zone.id
        newName = zone.name
        newType = zone.type
        pendingArea = zone.area
        placingArea = false
        showEditor = true
    }

    fun onAreaSelected(area: ZoneRect) {
        pendingArea = area
        placingArea = false
        showEditor = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        BabenitorTopAppBar(title = "Zonas", onBack = onBack)

        Text(
            text = "Marca en la imagen qué partes de la habitación son seguras y cuáles no.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))

        if (offline) {
            DemoBanner(
                text = "Sin conexión con Babenitor",
                containerColor = RiskRed.copy(alpha = 0.12f),
                contentColor = RiskRed
            )
            Spacer(Modifier.height(14.dp))
        } else if (!cameraAvailable) {
            DemoBanner(
                text = "No se puede mostrar la habitación: la cámara está desconectada.",
                containerColor = RiskRed.copy(alpha = 0.12f),
                contentColor = RiskRed
            )
            Spacer(Modifier.height(14.dp))
        }

        if (draftZones.isEmpty()) {
            DemoBanner(
                text = "No hay zonas configuradas: no recibirás alertas de ubicación.",
                containerColor = WarningAmber.copy(alpha = 0.14f),
                contentColor = WarningAmber
            )
            Spacer(Modifier.height(14.dp))
        }

        RoomPreview(
            zones = draftZones,
            dimmed = !cameraAvailable,
            interactive = canEdit,
            placementActive = placingArea,
            highlightedArea = pendingArea?.takeIf { placingArea || showEditor },
            onAreaSelected = { onAreaSelected(it) }
        )

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusPill("Zona segura", SafeGreen.copy(alpha = 0.16f), SafeGreen)
            StatusPill("Zona de riesgo", RiskRed.copy(alpha = 0.16f), RiskRed)
        }
        if (placingArea) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Arrastra sobre la imagen para marcar el área de la zona.",
                style = MaterialTheme.typography.bodySmall,
                color = AccentIndigo
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Zonas configuradas (${draftZones.size})",
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(10.dp))

        draftZones.forEach { zone ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clickable(enabled = canEdit) { startEditZone(zone) },
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (zone.type == ZoneType.Segura) SafeGreen else RiskRed)
                    )
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(zone.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            zone.rule,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { draftZones = draftZones.filterNot { it.id == zone.id } },
                        enabled = canEdit
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar ${zone.name}")
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = { startNewZone() },
            modifier = Modifier.fillMaxWidth(),
            enabled = canEdit
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Agregar zona")
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onSaveZones(draftZones) },
            modifier = Modifier.fillMaxWidth(),
            enabled = canEdit,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentIndigo,
                contentColor = Color.White
            )
        ) {
            Text("Guardar cambios")
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = {
                showEditor = false
                placingArea = false
                pendingArea = null
            },
            title = { Text(if (editingZoneId == null) "Agregar zona" else "Editar zona") },
            text = {
                Column {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Nombre de la zona") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (pendingArea == null) {
                            "Marca un área en la imagen antes de guardar."
                        } else {
                            "Área marcada en la imagen."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (pendingArea == null) WarningAmber else AccentIndigo
                    )
                    TextButton(
                        onClick = {
                            showEditor = false
                            placingArea = true
                        }
                    ) {
                        Text("Cambiar área")
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = newType == ZoneType.Segura,
                            onClick = { newType = ZoneType.Segura },
                            label = { Text("Segura") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SafeGreen.copy(alpha = 0.18f)
                            )
                        )
                        FilterChip(
                            selected = newType == ZoneType.Riesgo,
                            onClick = { newType = ZoneType.Riesgo },
                            label = { Text("De riesgo") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RiskRed.copy(alpha = 0.18f)
                            )
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val area = pendingArea
                        if (newName.isBlank() || area == null) {
                            onNotify("Marca un área y ponle un nombre antes de guardar.")
                            return@TextButton
                        }
                        val saved = Zone(
                            id = editingZoneId ?: UUID.randomUUID().toString(),
                            name = newName.trim(),
                            type = newType,
                            rule = if (newType == ZoneType.Segura) {
                                "Zona segura · alerta si sale"
                            } else {
                                "Zona de riesgo · alerta si entra"
                            },
                            area = area
                        )
                        draftZones = if (editingZoneId == null) {
                            draftZones + saved
                        } else {
                            draftZones.map { if (it.id == editingZoneId) saved else it }
                        }
                        newName = ""
                        pendingArea = null
                        editingZoneId = null
                        showEditor = false
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showEditor = false
                        placingArea = false
                        pendingArea = null
                    }
                ) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun RoomPreview(
    zones: List<Zone>,
    dimmed: Boolean,
    interactive: Boolean,
    placementActive: Boolean,
    highlightedArea: ZoneRect?,
    onAreaSelected: (ZoneRect) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(RoomBackground)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
    ) {
        val width = maxWidth
        val height = maxHeight

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.88f)
                .fillMaxHeight(0.58f)
                .background(RoomFloor, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = height * 0.08f)
                .size(width * 0.26f, height * 0.05f)
                .background(Color(0xFF3B4669), RoundedCornerShape(4.dp))
        )
        zones.forEach { zone ->
            ZoneBox(
                area = zone.area,
                width = width,
                height = height,
                color = if (zone.type == ZoneType.Segura) SafeGreen else RiskRed,
                dimmed = dimmed,
                label = zone.name
            )
        }
        highlightedArea?.let { area ->
            ZoneBox(
                area = area,
                width = width,
                height = height,
                color = AccentIndigo,
                dimmed = false,
                label = "Nueva zona"
            )
        }

        RoomLabel(
            "Ventana",
            Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 8.dp)
        )
        RoomLabel(
            "Puerta",
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 10.dp)
        )
        RoomLabel(
            "Cuna",
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        )

        if (interactive) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(interactive) {
                        if (!interactive) return@pointerInput
                        var start: Offset? = null
                        var end: Offset? = null
                        detectDragGestures(
                            onDragStart = { offset ->
                                start = offset
                                end = offset
                            },
                            onDrag = { change, _ ->
                                end = change.position
                            },
                            onDragEnd = {
                                val from = start
                                val to = end
                                if (from == null || to == null) return@detectDragGestures
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                if (w <= 0f || h <= 0f) return@detectDragGestures
                                val left = (minOf(from.x, to.x) / w).coerceIn(0f, 1f)
                                val top = (minOf(from.y, to.y) / h).coerceIn(0f, 1f)
                                val areaWidth = (abs(from.x - to.x) / w).coerceIn(0f, 1f - left)
                                val areaHeight = (abs(from.y - to.y) / h).coerceIn(0f, 1f - top)
                                if (areaWidth >= 0.04f && areaHeight >= 0.04f) {
                                    onAreaSelected(ZoneRect(left, top, areaWidth, areaHeight))
                                }
                                start = null
                                end = null
                            },
                            onDragCancel = {
                                start = null
                                end = null
                            }
                        )
                    }
            )
        }

        if (placementActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .background(AccentIndigo.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
            ) {
                Text(
                    text = "Arrastra para marcar el área",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun ZoneBox(
    area: ZoneRect,
    width: Dp,
    height: Dp,
    color: Color,
    dimmed: Boolean,
    label: String
) {
    Box(
        modifier = Modifier
            .offset(x = width * area.left, y = height * area.top)
            .size(width * area.width, height * area.height)
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = if (dimmed) 0.10f else 0.24f))
            .border(2.dp, color.copy(alpha = if (dimmed) 0.4f else 1f), RoundedCornerShape(12.dp))
    ) {
        Text(
            text = label,
            modifier = Modifier
                .padding(6.dp)
                .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = Color.White
        )
    }
}

@Composable
private fun BoxScope.RoomLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.92f)
    )
}
