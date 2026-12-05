package ua.kpi.practical_example_1.pw5.lab20.composables

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.practical_example_1.pw5.lab20.components.GeothermalVectorGauge
import ua.kpi.practical_example_1.pw5.lab20.viewmodel.GeothermalGaugeViewModel

private enum class GaugePalette(
    val title: String,
    val accelColor: Color,
    val gyroColor: Color,
    val arcColor: Color
) {
    CLASSIC("Класична", Color(0xFF1565C0), Color(0xFFD32F2F), Color(0xFF2E7D32)),
    GEOTHERMAL("Термальна", Color(0xFFE65100), Color(0xFF6A1B9A), Color(0xFFF9A825)),
    NEON("Контрастна", Color(0xFF00838F), Color(0xFFC2185B), Color(0xFF00C853))
}

// Показує дані сенсорів пристрою на користувацькому індикаторі Compose
@Composable
fun AdvancedApp(
    sensorManager: SensorManager,
    viewModel: GeothermalGaugeViewModel
) {
    val sensorState by viewModel.state.collectAsState()

    var selectedPalette by remember { mutableStateOf(GaugePalette.CLASSIC) }
    var vectorScale by remember { mutableStateOf(1.2f) }
    var strokeWidth by remember { mutableStateOf(8f) }
    var showGrid by remember { mutableStateOf(true) }

    // DisposableEffect реєструє доступні сенсори й звільняє слухач після виходу з композиції
    DisposableEffect(sensorManager) {
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        viewModel.setSensorAvailability(
            hasAccel = accelerometer != null,
            hasGyro = gyroscope != null
        )

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val ev = event ?: return
                when (ev.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> {
                        viewModel.onAccelerometerChanged(
                            ev.values.getOrElse(0) { 0f },
                            ev.values.getOrElse(1) { 0f },
                            ev.values.getOrElse(2) { 0f }
                        )
                    }
                    Sensor.TYPE_GYROSCOPE -> {
                        viewModel.onGyroscopeChanged(ev.values.getOrElse(2) { 0f })
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        accelerometer?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
        }
        gyroscope?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Векторний індикатор турбіни",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Демонстрація за даними сенсорів пристрою",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Акселерометр: X = ${"%.2f".format(sensorState.accelX)} | Y = ${"%.2f".format(sensorState.accelY)} м/с²",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Модуль прискорення в площині XY: ${"%.2f".format(sensorState.tiltMagnitude)} м/с²",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Кутова швидкість навколо осі Z: ${"%.2f".format(sensorState.gyroZ)} рад/с",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        GeothermalVectorGauge(
            accelX = sensorState.accelX,
            accelY = sensorState.accelY,
            gyroZ = sensorState.gyroZ,
            tiltMagnitude = sensorState.tiltMagnitude,
            accelVectorColor = selectedPalette.accelColor,
            gyroVectorColor = selectedPalette.gyroColor,
            arcColor = selectedPalette.arcColor,
            scale = vectorScale,
            strokeWidthPx = strokeWidth,
            showGrid = showGrid,
            modifier = Modifier.size(230.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Налаштування індикатора",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GaugePalette.entries.forEach { palette ->
                        FilterChip(
                            selected = selectedPalette == palette,
                            onClick = { selectedPalette = palette },
                            label = { Text(palette.title, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Масштаб векторів: ${"%.1f".format(vectorScale)}x",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = vectorScale,
                    onValueChange = { vectorScale = it },
                    valueRange = 0.5f..2.5f
                )

                Text(
                    text = "Товщина ліній: ${strokeWidth.toInt()} px",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = strokeWidth,
                    onValueChange = { strokeWidth = it },
                    valueRange = 4f..14f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Показувати координатну сітку",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(
                        checked = showGrid,
                        onCheckedChange = { showGrid = it }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = { viewModel.triggerTestImpulse() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Запустити тестовий імпульс")
        }
    }
}