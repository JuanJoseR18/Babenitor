package com.uvitos.babenitor.ui.screens

import com.uvitos.babenitor.alerts.*
import com.uvitos.babenitor.esp32.*
import com.uvitos.babenitor.ui.components.*
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.uvitos.babenitor.ui.theme.AccentIndigo
import com.uvitos.babenitor.ui.theme.RiskRed
import com.uvitos.babenitor.ui.theme.SafeGreen
import com.uvitos.babenitor.ui.theme.WarningAmber
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    notificationPermissionGranted: Boolean,
    telemetry: Esp32TelemetrySnapshot,
    nowMillis: Long,
    onBack: () -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    manualHost: (Esp32Device) -> String?,
    onManualHostChange: (Esp32Device, String?) -> Unit,
    onProbe: suspend (String) -> Result<DeviceInfo>
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        BabenitorTopAppBar(title = "Ajustes", onBack = onBack)

        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            SectionTitle("Dispositivos")
            Text(
                text = "La app busca las placas sola en el Wi-Fi de la casa. Si no las encuentra, " +
                    "escribe su dirección IP (aparece en el monitor serie de la placa).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            DeviceCard(
                device = Esp32Device.Camara,
                link = telemetry.camera.link,
                nowMillis = nowMillis,
                savedHost = manualHost(Esp32Device.Camara),
                onManualHostChange = onManualHostChange,
                onProbe = onProbe
            )
            Spacer(Modifier.height(12.dp))
            DeviceCard(
                device = Esp32Device.AudioTemp,
                link = telemetry.audioTemp.link,
                nowMillis = nowMillis,
                savedHost = manualHost(Esp32Device.AudioTemp),
                onManualHostChange = onManualHostChange,
                onProbe = onProbe
            )

            Spacer(Modifier.height(20.dp))
            SectionTitle("Notificaciones")
            SectionCard {
                Text(
                    text = "Babenitor te avisa de todas las alertas mientras vigila. Para descansar un " +
                        "rato puedes pausarlas desde Alertas; la pausa termina sola, y las alertas de " +
                        "seguridad (posición, caída y movimiento) y de desconexión llegan siempre.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
                if (!notificationPermissionGranted) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Android tiene bloqueadas las notificaciones de Babenitor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskRed,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            } else {
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(android.net.Uri.fromParts("package", context.packageName, null))
                            }
                            context.startActivity(intent)
                        }) { Text("Permitir") }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("Temperatura del bebé")
            SectionCard {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        text = "Rango normal: ${formatCelsius(TEMP_NORMAL_MIN_C)} a ${formatCelsius(TEMP_NORMAL_MAX_C)}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Babenitor te avisa si la temperatura sale de este rango. Es un valor " +
                            "provisional: lo confirma el pediatra.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionTitle("Apariencia")
            SectionCard {
                SwitchRow(
                    title = "Modo oscuro",
                    subtitle = "Cambia entre las versiones clara y oscura.",
                    checked = darkTheme,
                    onCheckedChange = onDarkThemeChange
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = AccentIndigo,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DeviceCard(
    device: Esp32Device,
    link: DeviceLink,
    nowMillis: Long,
    savedHost: String?,
    onManualHostChange: (Esp32Device, String?) -> Unit,
    onProbe: suspend (String) -> Result<DeviceInfo>
) {
    var hostField by remember(device, savedHost) { mutableStateOf(savedHost.orEmpty()) }
    var probeResult by remember(device) { mutableStateOf<String?>(null) }
    var probing by remember(device) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hostValid = hostField.isBlank() || LocalHost.isLocal(hostField)

    val (statusText, statusColor) = when {
        link.connected -> "Conectado" to SafeGreen
        link.host == null -> "No encontrado" to WarningAmber
        else -> "Sin respuesta" to RiskRed
    }

    SectionCard {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = device.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(statusText, statusColor.copy(alpha = 0.16f), statusColor)
            }
            val detail = buildString {
                append(
                    when (link.source) {
                        AddressSource.Manual -> "Dirección manual: ${link.host}"
                        AddressSource.Descubierta -> "Encontrado en la red: ${link.host}"
                        AddressSource.Ninguna -> "Buscando «${device.mdnsName}» en la red…"
                    }
                )
                if (link.lastSeenAtMillis > 0L) {
                    append(" · último dato hace ${((nowMillis - link.lastSeenAtMillis) / 1000L).coerceAtLeast(0L)} s")
                }
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
            )
            OutlinedTextField(
                value = hostField,
                onValueChange = { hostField = it; probeResult = null },
                label = { Text("IP manual (opcional)") },
                placeholder = { Text("192.168.1.50") },
                isError = !hostValid,
                supportingText = if (hostValid) null else {
                    { Text("Escribe la dirección de la placa en la red de tu casa, por ejemplo 192.168.1.50.") }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !probing && hostValid && (hostField.isNotBlank() || link.host != null),
                    onClick = {
                        val target = hostField.ifBlank { link.host.orEmpty() }
                        probing = true
                        probeResult = "Probando $target…"
                        scope.launch {
                            probeResult = onProbe(target).fold(
                                onSuccess = { info ->
                                    if (info.type == device.serviceType) {
                                        "Responde: ${info.name} (firmware ${info.firmware})"
                                    } else {
                                        "Responde, pero es otro dispositivo (tipo «${info.type}»)."
                                    }
                                },
                                onFailure = { "No responde en $target." }
                            )
                            probing = false
                        }
                    }
                ) { Text("Probar") }
                OutlinedButton(
                    enabled = hostValid && hostField.trim() != savedHost.orEmpty(),
                    onClick = { onManualHostChange(device, LocalHost.normalize(hostField)) }
                ) { Text("Guardar") }
                if (savedHost != null) {
                    TextButton(onClick = {
                        hostField = ""
                        onManualHostChange(device, null)
                    }) { Text("Buscar sola") }
                }
            }
            probeResult?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}
