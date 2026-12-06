package ua.kpi.geopower.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.geopower.ui.components.MetricTile
import ua.kpi.geopower.ui.components.PowerSemiGaugeCanvas
import ua.kpi.geopower.ui.components.StatusBadge
import ua.kpi.geopower.ui.components.toColor
import ua.kpi.geopower.ui.theme.GeoMineralTeal
import ua.kpi.geopower.ui.theme.StatusNormalColor
import ua.kpi.geopower.ui.theme.StatusWarningColor
import ua.kpi.geopower.viewmodel.LiveTelemetryViewModel
import ua.kpi.geopower.viewmodel.StreamHealth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LiveTelemetryScreen(
    liveViewModel: LiveTelemetryViewModel
) {
    val wells by liveViewModel.availableWells.collectAsStateWithLifecycle()
    val selectedId by liveViewModel.selectedWellId.collectAsStateWithLifecycle()
    val combined by liveViewModel.combinedTelemetry.collectAsStateWithLifecycle()
    val health by liveViewModel.streamHealth.collectAsStateWithLifecycle()
    val retryCount by liveViewModel.retryCount.collectAsStateWithLifecycle()
    val noiseCount by liveViewModel.filteredNoiseCount.collectAsStateWithLifecycle()

    var wellMenuExpanded by remember { mutableStateOf(false) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val activeWell = wells.find { it.id == selectedId } ?: wells.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { wellMenuExpanded = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Джерело демонстраційної телеметрії",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = activeWell?.name ?: "Очікування списку свердловин...",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Обрати свердловину")
                    }
                }

                DropdownMenu(
                    expanded = wellMenuExpanded,
                    onDismissRequest = { wellMenuExpanded = false }
                ) {
                    wells.forEach { well ->
                        DropdownMenuItem(
                            text = { Text("${well.name} (${well.stationType})") },
                            onClick = {
                                liveViewModel.selectWell(well.id)
                                wellMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        val packet = combined
        if (packet == null) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Очікуємо демонстраційні дані…")
                    }
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Модельована потужність",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            StatusBadge(status = packet.sensor.status)
                        }

                        PowerSemiGaugeCanvas(
                            currentKw = packet.combinedPowerKw,
                            maxKw = packet.sensor.maxPowerKw,
                            statusColor = packet.sensor.status.toColor(),
                            subtitle = "КВП ${"%.1f".format(packet.sensor.utilizationPercent)}% • макс. ${"%.0f".format(packet.sensor.maxPowerKw)} кВт"
                        )

                        val sign = if (packet.deviationFromBaseKw >= 0) "+" else ""
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Відхилення: $sign${"%.1f".format(packet.deviationFromBaseKw)} кВт",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Оновлено: ${timeFmt.format(Date(packet.sensor.timestampMs))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Температура (щосекунди)",
                            value = "${"%.1f".format(packet.sensor.temperatureC)} °C",
                            accentColor = packet.sensor.status.toColor(),
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Тиск пари (щосекунди)",
                            value = "${"%.1f".format(packet.sensor.pressureBar)} бар",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Витрата флюїду",
                            value = "${"%.1f".format(packet.sensor.flowRateKgS)} кг/с",
                            accentColor = GeoMineralTeal,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Приріст бінарного циклу (1,5 с)",
                            value = "+${"%.0f".format(packet.forecast.binaryCycleBonusKw)} кВт",
                            accentColor = GeoMineralTeal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Запас до 235 °C",
                            value = "${"%.1f".format(packet.sensor.thermalReserveC)} °C",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Умовна оцінка довіри",
                            value = "${packet.forecast.modelConfidencePercent}%",
                            accentColor = GeoMineralTeal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val (icon, tint, title, details) = when (val h = health) {
                        is StreamHealth.Active -> StreamUiMeta(
                            Icons.Default.CheckCircle,
                            StatusNormalColor,
                            "Потік телеметрії працює",
                            "Відхилено імпульсів: $noiseCount • Повторних спроб: $retryCount"
                        )
                        is StreamHealth.Retrying -> StreamUiMeta(
                            Icons.Default.Refresh,
                            StatusWarningColor,
                            "Відновлення потоку (спроба ${h.attempt})",
                            h.reason
                        )
                        is StreamHealth.NoiseFiltered -> StreamUiMeta(
                            Icons.Default.FilterAlt,
                            GeoMineralTeal,
                            "Відсіяно шумовий імпульс (#${h.filteredCount})",
                            "Показник ${"%.1f".format(h.lastValueKw)} кВт нижчий за поріг 25 кВт."
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { liveViewModel.triggerSimulatedSensorFault() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Імітувати збій потоку")
                    }
                }
            }
        }
    }
}

private data class StreamUiMeta(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: androidx.compose.ui.graphics.Color,
    val title: String,
    val details: String
)