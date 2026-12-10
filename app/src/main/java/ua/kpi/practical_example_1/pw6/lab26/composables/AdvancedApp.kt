package ua.kpi.practical_example_1.pw6.lab26.composables

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.practical_example_1.pw6.lab26.viewmodel.ChartMetric
import ua.kpi.practical_example_1.pw6.lab26.viewmodel.ResourceMonitorViewModel
import java.util.Locale

// Поточні показники ресурсів, графік історії та перемикач теми.
@Composable
fun AdvancedApp(viewModel: ResourceMonitorViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snap = state.snapshot

    val (chartData, chartColor) = when (state.selectedMetric) {
        ChartMetric.CPU -> state.cpuHistory to Color(0xFFD32F2F)
        ChartMetric.MEMORY -> state.memoryHistory to Color(0xFF2E7D32)
        ChartMetric.BATTERY -> state.batteryHistory to Color(0xFF1565C0)
        ChartMetric.NETWORK -> state.networkHistory to Color(0xFF8E24AA)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "Моніторинг ресурсів пристрою",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Ресурси пристрою у реальному часі",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Панель налаштування теми (зберігається між запусками)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.isDarkTheme) "Темна тема (збережено)" else "Світла тема (збережено)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(
                        checked = state.isDarkTheme,
                        onCheckedChange = { viewModel.setDarkTheme(it) }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Інтервал оновлення даних
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Інтервал:", style = MaterialTheme.typography.bodySmall)
                    listOf(1000L to "1 с", 2000L to "2 с", 3000L to "3 с").forEach { (ms, label) ->
                        FilterChip(
                            selected = state.pollingIntervalMs == ms,
                            onClick = { viewModel.setPollingInterval(ms) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Анімовані індикатори 5 ресурсів пристрою
        AnimatedResourceBar(
            title = "Завантаження CPU застосунком",
            percent = snap.cpuPercent,
            subtitle = if (state.isStressTesting) {
                "Виконується тест навантаження..."
            } else {
                "Навантаження цього застосунку • Ядер: ${Runtime.getRuntime().availableProcessors()}"
            }
        )
        AnimatedResourceBar(
            title = "Оперативна пам'ять (RAM)",
            percent = snap.memoryPercent,
            subtitle = "Використано ${snap.usedRamMb} МБ з ${snap.totalRamMb} МБ"
        )

        AnimatedResourceBar(
            title = "Батарея пристрою",
            percent = snap.batteryPercent,
            subtitle = String.format(
                Locale.US,
                "Температура: %.1f °C • %s",
                snap.batteryTempC,
                if (snap.isCharging) "Заряджається" else "Автономно"
            ),
            invertThresholds = true
        )

        AnimatedResourceBar(
            title = "Мережева активність (умовна шкала)",
            percent = snap.networkPercent,
            subtitle = String.format(
                Locale.US,
                "Швидкість: %.1f КБ/с (100%% = 512 КБ/с)",
                snap.networkSpeedKbS
            )
        )

        AnimatedResourceBar(
            title = "Внутрішнє сховище",
            percent = snap.storagePercent,
            subtitle = String.format(
                Locale.US,
                "Вільно %.2f ГБ із %.2f ГБ",
                snap.freeStorageGb,
                snap.totalStorageGb
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Вибір метрики для графіка реального часу
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChartMetric.entries.forEach { metric ->
                FilterChip(
                    selected = state.selectedMetric == metric,
                    onClick = { viewModel.selectMetric(metric) },
                    label = { Text(metric.label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        ResourceHistoryChart(
            title = state.selectedMetric.label,
            values = chartData,
            lineColor = chartColor
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Елементи керування моніторингом
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { viewModel.runCpuStressBurst() },
                enabled = !state.isStressTesting,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (state.isStressTesting) "Тест CPU..." else "Тест CPU")
            }
            OutlinedButton(
                onClick = { viewModel.toggleMonitoring() },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (state.isMonitoringActive) "Пауза" else "Продовжити")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        OutlinedButton(
            onClick = { viewModel.clearHistory() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Очистити історію графіків")
        }
    }
}