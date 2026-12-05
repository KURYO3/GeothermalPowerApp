package ua.kpi.practical_example_1.pw5.lab18.composables

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.practical_example_1.pw5.lab18.notifications.AlertStatus
import ua.kpi.practical_example_1.pw5.lab18.notifications.GeothermalAlertRecord
import ua.kpi.practical_example_1.pw5.lab18.notifications.NotificationHelper
import ua.kpi.practical_example_1.pw5.lab18.notifications.NotificationStateStore
import kotlin.math.sqrt

// Екран локальних сповіщень і показників сенсорів пристрою
@Composable
fun AdvancedApp(sensorManager: SensorManager) {
    val context = LocalContext.current

    // Журнал у StateFlow приймає оновлення від екрана, приймача дій і Worker
    val alertHistory by NotificationStateStore.alerts.collectAsState()

    var tempNotificationsEnabled by remember { mutableStateOf(true) }
    var actionNotificationsEnabled by remember { mutableStateOf(true) }
    var autoSensorAlertEnabled by remember { mutableStateOf(false) }

    var currentTempC by remember { mutableStateOf<Float?>(null) }
    var currentVibration by remember { mutableStateOf(0f) }
    var lastAutoAlertTimeMs by remember { mutableStateOf(0L) }

    // Температура надходить із сенсора повітря, прискорення — з акселерометра
    DisposableEffect(sensorManager) {
        val tempSensor = sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val ev = event ?: return
                when (ev.sensor.type) {
                    Sensor.TYPE_AMBIENT_TEMPERATURE -> {
                        val temp = ev.values.getOrElse(0) { 0f }
                        currentTempC = temp

                        // За температури понад 60 °C сповіщення можливе раз на 15 с
                        val now = System.currentTimeMillis()
                        if (autoSensorAlertEnabled && tempNotificationsEnabled &&
                            temp > 60f && (now - lastAutoAlertTimeMs > 15_000L)
                        ) {
                            lastAutoAlertTimeMs = now
                            NotificationHelper.sendInteractiveNotification(
                                context = context,
                                category = "Автоматичне сповіщення",
                                title = "Перевищено поріг температури",
                                message = "Температура за показником сенсора пристрою: ${"%.1f".format(temp)} °C",
                                channelId = NotificationHelper.CHANNEL_TEMP
                            )
                        }
                    }

                    Sensor.TYPE_ACCELEROMETER -> {
                        val x = ev.values.getOrElse(0) { 0f }
                        val y = ev.values.getOrElse(1) { 0f }
                        val z = ev.values.getOrElse(2) { 0f }
                        currentVibration = sqrt(x * x + y * y + z * z)
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        tempSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        accelSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Центр сповіщень",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Локальні сповіщення та журнал подій",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Показники сенсорів пристрою",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                val tempText = currentTempC?.let { "${"%.1f".format(it)} °C" } ?: "очікування показників"
                Text("Температура повітря: $tempText")
                Text("Модуль прискорення: ${"%.2f".format(currentVibration)} м/с²")

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Сповіщати за температури понад 60 °C",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(
                        checked = autoSensorAlertEnabled,
                        onCheckedChange = { autoSensorAlertEnabled = it }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Сповіщення про температуру", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = tempNotificationsEnabled,
                onCheckedChange = { tempNotificationsEnabled = it }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Регламентні нагадування", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = actionNotificationsEnabled,
                onCheckedChange = { actionNotificationsEnabled = it }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val tempVal = currentTempC?.let { "${"%.1f".format(it)} °C" } ?: "185.0 °C (демонстраційне значення)"
                    NotificationHelper.sendInteractiveNotification(
                        context = context,
                        category = "Температура",
                        title = "Контроль температури",
                        message = "Температура: $tempVal. Модуль прискорення пристрою: ${"%.2f".format(currentVibration)} м/с²",
                        channelId = NotificationHelper.CHANNEL_TEMP
                    )
                },
                enabled = tempNotificationsEnabled,
                modifier = Modifier.weight(1f)
            ) {
                Text("Сповістити зараз", style = MaterialTheme.typography.labelMedium)
            }

            Button(
                onClick = {
                    NotificationHelper.scheduleNotification(
                        context = context,
                        category = "Регламентне нагадування",
                        title = "Перевірка клапанів",
                        message = "Демонстраційне нагадування про огляд паропроводу. Модуль прискорення пристрою: ${"%.2f".format(currentVibration)} м/с²",
                        channelId = NotificationHelper.CHANNEL_ACTION,
                        delaySeconds = 5L
                    )
                },
                enabled = actionNotificationsEnabled,
                modifier = Modifier.weight(1f)
            ) {
                Text("Сповістити через 5 с", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        OutlinedButton(
            onClick = {
                if (tempNotificationsEnabled) {
                    NotificationHelper.sendInteractiveNotification(
                        context = context,
                        category = "Свердловина №1",
                        title = "Свердловина №1",
                        message = "Демонстраційна подія. ${currentTempC?.let { "Температура повітря: ${"%.1f".format(it)} °C" } ?: "Температура: 192.4 °C (демонстраційне значення)"}",
                        channelId = NotificationHelper.CHANNEL_TEMP
                    )
                }
                if (actionNotificationsEnabled) {
                    NotificationHelper.sendInteractiveNotification(
                        context = context,
                        category = "Турбіна №2",
                        title = "Турбіна №2",
                        message = "Демонстраційна перевірка обладнання. Модуль прискорення пристрою: ${"%.2f".format(currentVibration)} м/с²",
                        channelId = NotificationHelper.CHANNEL_INTERACTIVE
                    )
                }
            },
            enabled = tempNotificationsEnabled || actionNotificationsEnabled,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Надіслати 2 сповіщення")
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Журнал сповіщень (${alertHistory.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (alertHistory.isNotEmpty()) {
                TextButton(onClick = { NotificationStateStore.clearAll() }) {
                    Text("Очистити")
                }
            }
        }

        if (alertHistory.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Надішліть сповіщення та натисніть «Підтвердити» або «Відкласти» у панелі сповіщень",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(alertHistory, key = { it.id }) { record ->
                    AlertSyncCard(record)
                }
            }
        }
    }
}

@Composable
private fun AlertSyncCard(record: GeothermalAlertRecord) {
    val containerColor = when (record.status) {
        AlertStatus.CONFIRMED -> MaterialTheme.colorScheme.primaryContainer
        AlertStatus.SNOOZED -> MaterialTheme.colorScheme.tertiaryContainer
        AlertStatus.ACTIVE -> MaterialTheme.colorScheme.errorContainer
        AlertStatus.SCHEDULED -> MaterialTheme.colorScheme.secondaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${record.title} (#${record.id})",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = record.timestamp,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = record.message, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Статус: ${record.status.label}",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}