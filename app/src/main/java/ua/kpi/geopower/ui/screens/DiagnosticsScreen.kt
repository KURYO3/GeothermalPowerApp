package ua.kpi.geopower.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.geopower.notifications.AlertNotificationHelper
import ua.kpi.geopower.ui.components.GaugePalette
import ua.kpi.geopower.ui.components.GeothermalVectorGauge
import ua.kpi.geopower.ui.components.MetricTile
import ua.kpi.geopower.ui.theme.StatusCriticalColor
import ua.kpi.geopower.ui.theme.StatusNormalColor
import ua.kpi.geopower.viewmodel.DiagnosticsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    diagnosticsViewModel: DiagnosticsViewModel
) {
    val context = LocalContext.current
    val uiState by diagnosticsViewModel.uiState.collectAsStateWithLifecycle()
    val settings by diagnosticsViewModel.settings.collectAsStateWithLifecycle()
    val incidents by diagnosticsViewModel.incidents.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedPalette by remember { mutableStateOf(GaugePalette.TERRACOTTA) }
    var compactGauge by remember { mutableStateOf(false) }
    var gaugeScale by remember { mutableFloatStateOf(1.0f) }
    var hasNotifPerm by remember {
        mutableStateOf(AlertNotificationHelper.hasNotificationPermission(context))
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Осцилограф і сенсори") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Тривоги (${incidents.size})") }
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Індикатор моделі вібрації",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GaugePalette.entries.forEach { pal ->
                                    FilterChip(
                                        selected = selectedPalette == pal,
                                        onClick = { selectedPalette = pal },
                                        label = { Text(pal.title, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            GeothermalVectorGauge(
                                accelX = uiState.accelX,
                                accelY = uiState.accelY,
                                gyroZ = uiState.gyroZ,
                                isAlert = uiState.isVibrationAlert,
                                palette = selectedPalette,
                                sizeDp = if (compactGauge) 160.dp else 215.dp,
                                scaleMultiplier = gaugeScale
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = compactGauge,
                                    onClick = { compactGauge = true },
                                    label = { Text("Компактний") }
                                )
                                FilterChip(
                                    selected = !compactGauge,
                                    onClick = { compactGauge = false },
                                    label = { Text("Розширений") }
                                )
                            }

                            Text(
                                text = "Масштаб вектора: ${"%.1f".format(gaugeScale)}×",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Slider(
                                value = gaugeScale,
                                onValueChange = { gaugeScale = it },
                                valueRange = 0.5f..2.5f
                            )

                            OutlinedButton(
                                onClick = { diagnosticsViewModel.triggerTestImpulse() },
                                enabled = !uiState.isTestImpulseRunning,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (uiState.isTestImpulseRunning) "Триває демонстраційний імпульс…"
                                    else "Імітувати імпульс вібрації"
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Сенсори пристрою",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = settings.accelerometerEnabled,
                                    onClick = { diagnosticsViewModel.setAccelerometerEnabled(!settings.accelerometerEnabled) },
                                    label = { Text("Акселерометр") }
                                )
                                FilterChip(
                                    selected = settings.gyroscopeEnabled,
                                    onClick = { diagnosticsViewModel.setGyroscopeEnabled(!settings.gyroscopeEnabled) },
                                    label = { Text("Гіроскоп") }
                                )
                            }
                            if (!uiState.hasAccelerometer || !uiState.hasGyroscope) {
                                val missing = buildList {
                                    if (!uiState.hasAccelerometer) add("акселерометр")
                                    if (!uiState.hasGyroscope) add("гіроскоп")
                                }.joinToString(", ")
                                Text(
                                    text = "Недоступні сенсори: $missing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricTile(
                                    label = "Відхилення від прискорення вільного падіння",
                                    value = "${"%.2f".format(uiState.vibrationMs2)} м/с²",
                                    accentColor = if (uiState.isVibrationAlert) StatusCriticalColor else StatusNormalColor,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricTile(
                                    label = "Прискорення в площині XY",
                                    value = "${"%.2f".format(uiState.tiltMagnitude)} м/с²",
                                    modifier = Modifier.weight(1f)
                                )
                                MetricTile(
                                    label = "Кутова швидкість Z",
                                    value = "${"%.2f".format(uiState.gyroZ)} рад/с",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = "Поріг для сповіщення: ${"%.1f".format(settings.vibrationThreshold)} м/с²",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Slider(
                                value = settings.vibrationThreshold,
                                onValueChange = { diagnosticsViewModel.setVibrationThreshold(it) },
                                valueRange = 2.0f..15.0f
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Дозвольте показ сповіщень.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }) { Text("Надати") }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Тестові сповіщення",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = uiState.lastActionHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { diagnosticsViewModel.sendInstantCriticalAlert() },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Тривога")
                                }
                                OutlinedButton(
                                    onClick = { diagnosticsViewModel.scheduleMaintenanceReminder(5L) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Через 5 с")
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Журнал інцидентів (${incidents.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (incidents.isNotEmpty()) {
                            TextButton(onClick = { diagnosticsViewModel.clearIncidents() }) {
                                Text("Очистити")
                            }
                        }
                    }
                }

                if (incidents.isEmpty()) {
                    item {
                        Text(
                            text = "Журнал порожній. Надішліть тестову тривогу й перевірте дії у сповіщенні.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(incidents, key = { it.id }) { inc ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${inc.title} (#${inc.notificationId})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = timeFmt.format(Date(inc.timestampMs)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(inc.message, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "Статус: ${inc.status}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (inc.status.contains("Підтверджено")) StatusNormalColor
                                    else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}