package ua.kpi.geopower.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.ui.components.GeothermalCalculatorDialog
import ua.kpi.geopower.ui.components.StatusBadge
import ua.kpi.geopower.ui.components.toColor
import ua.kpi.geopower.ui.theme.GeoMineralTeal
import ua.kpi.geopower.ui.theme.GeoSlateHero
import ua.kpi.geopower.ui.theme.GeoTerracotta
import ua.kpi.geopower.viewmodel.DiagnosticsViewModel
import ua.kpi.geopower.viewmodel.WellsViewModel

@Composable
fun DashboardScreen(
    operatorName: String,
    shiftLabel: String,
    wellsViewModel: WellsViewModel,
    diagnosticsViewModel: DiagnosticsViewModel,
    onOpenWells: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenWellDetails: (Int) -> Unit
) {
    val wellsState by wellsViewModel.uiState.collectAsStateWithLifecycle()
    val incidents by diagnosticsViewModel.incidents.collectAsStateWithLifecycle()
    var showCalculator by remember { mutableStateOf(false) }

    val attentionWells = remember(wellsState.wells) {
        wellsState.wells.filter { it.operationalStatus != OperationalStatus.NORMAL }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = GeoSlateHero
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Оператор: ${operatorName.ifBlank { "Черговий" }}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Text(
                                text = "$shiftLabel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = GeoTerracotta
                        ) {
                            Text(
                                text = "${wellsState.summary.activeWells}/${wellsState.summary.totalWells} акт.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroMetric(
                            label = "Сумарна потужність",
                            value = "${"%.2f".format(wellsState.summary.totalPowerKw / 1000.0)} МВт"
                        )
                        HeroMetric(
                            label = "Сер. температура",
                            value = "${"%.1f".format(wellsState.summary.averageTemperatureC)} °C"
                        )
                        HeroMetric(
                            label = "Сер. тиск",
                            value = "${"%.1f".format(wellsState.summary.averagePressureBar)} бар"
                        )
                    }

                    FilledTonalButton(
                        onClick = { showCalculator = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Інженерний калькулятор свердловини")
                    }
                }
            }
        }

        item {
            Text(
                text = "Функціональні модулі",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleQuickTile(
                        title = "Свердловини",
                        subtitle = "Записів: ${wellsState.totalCount}",
                        icon = Icons.Default.Bolt,
                        accent = GeoTerracotta,
                        onClick = onOpenWells,
                        modifier = Modifier.weight(1f)
                    )
                    ModuleQuickTile(
                        title = "Мапа свердловин",
                        subtitle = "Координати свердловин",
                        icon = Icons.Default.Map,
                        accent = GeoMineralTeal,
                        onClick = onOpenMap,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleQuickTile(
                        title = "Телеметрія",
                        subtitle = "Демонстраційні дані",
                        icon = Icons.Default.WifiTethering,
                        accent = Color(0xFF0277BD),
                        onClick = onOpenLive,
                        modifier = Modifier.weight(1f)
                    )
                    ModuleQuickTile(
                        title = "Аналітика",
                        subtitle = "Історія та прогноз",
                        icon = Icons.AutoMirrored.Filled.ShowChart,
                        accent = Color(0xFFD97706),
                        onClick = onOpenAnalytics,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDiagnostics),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Sensors,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Діагностика та сповіщення",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Сенсори пристрою • ${incidents.size} подій у журналі",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        if (attentionWells.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = OperationalStatus.CRITICAL.toColor(),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Потребують уваги (${attentionWells.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = onOpenWells) {
                        Text("Усі")
                    }
                }
            }

            items(attentionWells.take(3), key = { it.id }) { well ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenWellDetails(well.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, well.operationalStatus.toColor().copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = well.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${"%.1f".format(well.temperatureC)} °C • ${"%.1f".format(well.pressureBar)} бар • ${"%.0f".format(well.currentPowerKw)} кВт",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(status = well.operationalStatus)
                    }
                }
            }
        }
    }

    if (showCalculator) {
        GeothermalCalculatorDialog(onDismiss = { showCalculator = false })
    }
}

@Composable
private fun HeroMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.68f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
    }
}

@Composable
private fun ModuleQuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.padding(8.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}