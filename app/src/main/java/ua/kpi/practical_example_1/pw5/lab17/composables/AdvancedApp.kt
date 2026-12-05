package ua.kpi.practical_example_1.pw5.lab17.composables

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.practical_example_1.pw5.lab17.viewmodel.AlertFilterMode
import ua.kpi.practical_example_1.pw5.lab17.viewmodel.GeothermalSensorItem
import ua.kpi.practical_example_1.pw5.lab17.viewmodel.GeothermalSensorViewModel
import ua.kpi.practical_example_1.pw5.lab17.viewmodel.SensorSortMode
import kotlin.math.sqrt

// Панель сенсорів пристрою з вибором показників, фільтрацією та сортуванням
@Composable
fun AdvancedApp(
    sensorManager: SensorManager,
    viewModel: GeothermalSensorViewModel
) {
    // Compose оновлює екран за потоками StateFlow
    val allSensors by viewModel.sensors.collectAsState()
    val threshold by viewModel.threshold.collectAsState()
    val filterMode by viewModel.filterMode.collectAsState()
    val sortMode by viewModel.sortMode.collectAsState()
    val invalidCount by viewModel.invalidReadingsCount.collectAsState()

    // SensorManager реєструє спільний SensorEventListener для доступних сенсорів
    DisposableEffect(sensorManager) {
        val targetTypes = listOf(
            Sensor.TYPE_AMBIENT_TEMPERATURE,
            Sensor.TYPE_ACCELEROMETER,
            Sensor.TYPE_PRESSURE,
            Sensor.TYPE_LIGHT
        )

        val availableSensors = targetTypes.mapNotNull { type ->
            sensorManager.getDefaultSensor(type)
        }
        viewModel.registerAvailableSensors(availableSensors.map { it.type }.toSet())

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val ev = event ?: return
                // Для акселерометра беремо модуль вектора, для решти сенсорів — перший показник
                val value = when (ev.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> {
                        val x = ev.values.getOrElse(0) { 0f }
                        val y = ev.values.getOrElse(1) { 0f }
                        val z = ev.values.getOrElse(2) { 0f }
                        sqrt(x * x + y * y + z * z)
                    }
                    else -> ev.values.getOrElse(0) { 0f }
                }
                viewModel.onSensorReading(ev.sensor.type, value)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        availableSensors.forEach { sensor ->
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            // Слухач звільняється, коли екран виходить із композиції
            sensorManager.unregisterListener(listener)
        }
    }

    // Список враховує вибрані сенсори, спільний поріг і напрям сортування
    val displayedSensors by remember(allSensors, threshold, filterMode, sortMode) {
        derivedStateOf {
            allSensors
                .filter { it.isSelected }
                .filter { item ->
                    when (filterMode) {
                        AlertFilterMode.ALL -> true
                        AlertFilterMode.EXCEEDED -> item.isAvailable && item.lastUpdatedMs > 0L && item.filteredValue > threshold
                        AlertFilterMode.NORMAL -> item.isAvailable && item.lastUpdatedMs > 0L && item.filteredValue <= threshold
                    }
                }
                .let { list ->
                    when (sortMode) {
                        SensorSortMode.BY_NAME -> list.sortedBy { it.title }
                        SensorSortMode.VALUE_DESC -> list.sortedByDescending { it.filteredValue }
                        SensorSortMode.VALUE_ASC -> list.sortedBy { it.filteredValue }
                    }
                }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Моніторинг сенсорів",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Показники сенсорів пристрою",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Вибір сенсорів",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            items(allSensors, key = { it.sensorType }) { sensor ->
                FilterChip(
                    selected = sensor.isSelected,
                    onClick = { viewModel.toggleSensorSelection(sensor.sensorType) },
                    label = { Text(sensor.title) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Поріг попередження",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "%.1f".format(threshold),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = threshold,
                    onValueChange = { viewModel.updateThreshold(it) },
                    valueRange = 0f..150f,
                    steps = 29
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AlertFilterMode.entries.forEach { mode ->
                FilterChip(
                    selected = filterMode == mode,
                    onClick = { viewModel.updateFilterMode(mode) },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SensorSortMode.entries.forEach { mode ->
                AssistChip(
                    onClick = { viewModel.updateSortMode(mode) },
                    label = {
                        Text(
                            text = if (sortMode == mode) "✓ ${mode.label}" else mode.label,
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (displayedSensors.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "За вибраними фільтрами сенсорів немає",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(displayedSensors, key = { it.sensorType }) { item ->
                    SensorTelemetryCard(item = item, threshold = threshold)
                }
            }
        }

        if (invalidCount > 0) {
            Text(
                text = "Відхилено некоректних показників: $invalidCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun SensorTelemetryCard(
    item: GeothermalSensorItem,
    threshold: Float
) {
    val hasValidData = item.isAvailable && item.lastUpdatedMs > 0L
    val isExceeded = hasValidData && item.filteredValue > threshold
    val cardColor = when {
        !item.isAvailable -> MaterialTheme.colorScheme.surfaceVariant
        !hasValidData -> MaterialTheme.colorScheme.surfaceVariant
        isExceeded -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                when {
                    !item.isAvailable -> Unit
                    !hasValidData -> Text(
                        text = "Очікування",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    isExceeded -> Text(
                        text = "Поріг перевищено",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    else -> Text(
                        text = "У межах порога",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            when {
                !item.isAvailable -> {
                    Text(
                        text = "Сенсор недоступний на цьому пристрої",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                !hasValidData -> {
                    Text(
                        text = "Очікування коректних показників",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Згладжене: ${"%.2f".format(item.filteredValue)} ${item.unit}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Початкове значення: ${"%.2f".format(item.rawValue)} ${item.unit}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val progress = if (threshold > 0f) {
                        (item.filteredValue / threshold).coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = if (isExceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}