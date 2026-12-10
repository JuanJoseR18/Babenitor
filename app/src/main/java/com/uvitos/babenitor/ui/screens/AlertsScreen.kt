package com.uvitos.babenitor.ui.screens

import com.uvitos.babenitor.model.*
import com.uvitos.babenitor.ui.components.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uvitos.babenitor.ui.theme.AccentBlue
import com.uvitos.babenitor.ui.theme.AccentIndigo
import com.uvitos.babenitor.ui.theme.RiskRed

private enum class AlertFilter { Todas, Hoy, Ayer }

@Composable
fun AlertsScreen(
    alerts: List<AlertItem>,
    alertToOpen: Int?,
    onAlertOpened: () -> Unit,
    pausedUntil: String?,
    onBack: () -> Unit,
    onPause: (Int) -> Unit,
    onResume: () -> Unit,
    onMarkAllRead: () -> Unit,
    onAlertClick: (Int) -> Unit
) {
    var filter by remember { mutableStateOf(AlertFilter.Todas) }
    var selectedAlert by remember { mutableStateOf<AlertItem?>(null) }

    LaunchedEffect(alertToOpen) {
        if (alertToOpen == null) return@LaunchedEffect
        alerts.firstOrNull { it.id == alertToOpen }?.let {
            selectedAlert = it
            onAlertClick(it.id)
        }
        onAlertOpened()
    }

    val unreadCount = alerts.count { it.unread }
    val todayCount = alerts.count { it.isToday }
    val yesterdayCount = alerts.size - todayCount
    val filtered = when (filter) {
        AlertFilter.Todas -> alerts
        AlertFilter.Hoy -> alerts.filter { it.isToday }
        AlertFilter.Ayer -> alerts.filter { !it.isToday }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        BabenitorTopAppBar(
            title = "Alertas",
            onBack = onBack,
            actions = {
                if (unreadCount > 0) {
                    TextButton(onClick = onMarkAllRead) {
                        Text("Marcar leídas")
                    }
                }
            }
        )

        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            val pausedText = pausedBanner(pausedUntil)
            if (pausedText != null) {
                DemoBanner(
                    text = "$pausedText. La alerta de boca abajo sigue activa.",
                    icon = pausedIcon(),
                    actionLabel = "Reanudar",
                    onAction = onResume
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Pausar alertas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onPause(15) }) { Text("15 min") }
                    TextButton(onClick = { onPause(30) }) { Text("30 min") }
                    TextButton(onClick = { onPause(60) }) { Text("1 h") }
                }
            }
            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("Hoy", todayCount.toString(), AccentIndigo, Modifier.weight(1f))
                StatCard("Sin revisar", unreadCount.toString(), RiskRed, Modifier.weight(1f))
                StatCard(
                    "Zona",
                    alerts.count { it.category == AlertCategory.Zona }.toString(),
                    AccentBlue,
                    Modifier.weight(1f)
                )
                StatCard(
                    "Boca abajo",
                    alerts.count { it.category == AlertCategory.BocaAbajo }.toString(),
                    RiskRed,
                    Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))
            if (alerts.isNotEmpty()) {
                Text(
                    text = "$todayCount alertas hoy · $unreadCount sin revisar",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == AlertFilter.Todas,
                    onClick = { filter = AlertFilter.Todas },
                    label = { Text("Todas ${alerts.size}") }
                )
                if (todayCount > 0) {
                    FilterChip(
                        selected = filter == AlertFilter.Hoy,
                        onClick = { filter = AlertFilter.Hoy },
                        label = { Text("Hoy $todayCount") }
                    )
                }
                if (yesterdayCount > 0) {
                    FilterChip(
                        selected = filter == AlertFilter.Ayer,
                        onClick = { filter = AlertFilter.Ayer },
                        label = { Text("Ayer $yesterdayCount") }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            if (filtered.isEmpty()) {
                EmptyHistory()
            } else {
                filtered.forEach { alert ->
                    AlertRow(
                        alert = alert,
                        onClick = {
                            selectedAlert = alert
                            onAlertClick(alert.id)
                        }
                    )
                    Spacer(Modifier.height(9.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    selectedAlert?.let { alert ->
        AlertDialog(
            onDismissRequest = { selectedAlert = null },
            title = { Text(alert.title) },
            text = {
                Column {
                    Text(alert.detail, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "${alert.category.label} · ${alert.time}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedAlert = null }) { Text("Cerrar") }
            }
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AlertRow(alert: AlertItem, onClick: () -> Unit) {
    val color = alertColor(alert.category)
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(alertIcon(alert.category), contentDescription = null, tint = color)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(alert.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    alert.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    alert.time,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (alert.unread) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(RiskRed)
                )
            }
        }
    }
}

@Composable
private fun EmptyHistory() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(AccentBlue.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Notifications,
                contentDescription = null,
                tint = AccentIndigo,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "No hubo alertas en las últimas 24 horas.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
