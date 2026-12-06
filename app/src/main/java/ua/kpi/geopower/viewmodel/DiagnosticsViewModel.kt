package ua.kpi.geopower.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.geopower.data.local.SensorSettings
import ua.kpi.geopower.data.local.entity.IncidentLogEntity
import ua.kpi.geopower.data.repository.GeothermalRepository
import ua.kpi.geopower.notifications.AlertNotificationHelper
import ua.kpi.geopower.sensor.TurbineSensorSource
import kotlin.math.sqrt

data class DiagnosticsUiState(
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 9.81f,
    val gyroZ: Float = 0f,
    val tiltMagnitude: Float = 0f,
    val vibrationMs2: Float = 0f,
    val hasAccelerometer: Boolean = false,
    val hasGyroscope: Boolean = false,
    val isVibrationAlert: Boolean = false,
    val isTestImpulseRunning: Boolean = false,
    val lastActionHint: String = "Очікування подій моніторингу..."
)

class DiagnosticsViewModel(
    private val appContext: Context,
    private val repository: GeothermalRepository,
    private val sensorSource: TurbineSensorSource
) : ViewModel() {

    private val smoothAlpha = 0.25f
    private var lastAlertTimeMs = 0L
    private var accelJob: Job? = null
    private var gyroJob: Job? = null
    private var impulseJob: Job? = null

    val settings: StateFlow<SensorSettings> = repository.sensorSettingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SensorSettings()
    )

    val incidents: StateFlow<List<IncidentLogEntity>> = repository.observeIncidents().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = emptyList()
    )

    private val _uiState = MutableStateFlow(
        DiagnosticsUiState(
            hasAccelerometer = sensorSource.hasAccelerometer,
            hasGyroscope = sensorSource.hasGyroscope
        )
    )
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.collect { current ->
                restartSensorStreams(current)
            }
        }
    }

    private fun restartSensorStreams(current: SensorSettings) {
        accelJob?.cancel()
        if (current.accelerometerEnabled && sensorSource.hasAccelerometer) {
            accelJob = viewModelScope.launch {
                sensorSource.observeAccelerometer().collect { sample ->
                    // Під час демонстраційного імпульсу дані акселерометра не оновлюють індикатор.
                    if (_uiState.value.isTestImpulseRunning) return@collect

                    val threshold = settings.value.vibrationThreshold
                    var triggered = false
                    _uiState.update { st ->
                        val sx = st.accelX + smoothAlpha * (sample.x - st.accelX)
                        val sy = st.accelY + smoothAlpha * (sample.y - st.accelY)
                        val sz = st.accelZ + smoothAlpha * (sample.z - st.accelZ)
                        val tilt = sqrt(sx * sx + sy * sy)
                        val isOver = sample.vibrationMs2 > threshold
                        triggered = isOver
                        st.copy(
                            accelX = sx,
                            accelY = sy,
                            accelZ = sz,
                            tiltMagnitude = tilt,
                            vibrationMs2 = sample.vibrationMs2,
                            isVibrationAlert = isOver
                        )
                    }
                    if (triggered) {
                        maybeTriggerVibrationAlert(sample.vibrationMs2, threshold)
                    }
                }
            }
        } else {
            _uiState.update { it.copy(vibrationMs2 = 0f, isVibrationAlert = false) }
        }

        gyroJob?.cancel()
        if (current.gyroscopeEnabled && sensorSource.hasGyroscope) {
            gyroJob = viewModelScope.launch {
                sensorSource.observeGyroscope().collect { sample ->
                    if (_uiState.value.isTestImpulseRunning) return@collect
                    _uiState.update { st ->
                        st.copy(gyroZ = st.gyroZ + 0.4f * (sample.z - st.gyroZ))
                    }
                }
            }
        } else {
            _uiState.update { it.copy(gyroZ = 0f) }
        }
    }

    private suspend fun maybeTriggerVibrationAlert(value: Float, threshold: Float) {
        val now = System.currentTimeMillis()
        if (now - lastAlertTimeMs < 15_000L) return
        lastAlertTimeMs = now

        val title = "Перевищено поріг прискорення"
        val msg = "Відхилення від g: ${"%.2f".format(value)} м/с². Поріг: ${"%.1f".format(threshold)} м/с²."
        val displayResult = AlertNotificationHelper.showInteractiveAlert(
            context = appContext,
            category = "Модель вібрації",
            title = title,
            message = msg,
            isCritical = true
        )
        val statusText = if (displayResult.shown) "Сповіщення надіслано" else "Сповіщення не показано: немає дозволу"
        repository.upsertIncident(
            IncidentLogEntity(
                notificationId = displayResult.notificationId,
                category = "Модель вібрації",
                title = title,
                message = msg,
                status = statusText
            )
        )
        _uiState.update {
            it.copy(
                lastActionHint = if (displayResult.shown) {
                    "Сповіщення #${displayResult.notificationId} надіслано: $msg"
                } else {
                    "Інцидент #${displayResult.notificationId} записано в журнал, але сповіщення не показано (немає дозволу)"
                }
            )
        }
    }

    fun setAccelerometerEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSensorSettings(accelEnabled = enabled) }
    }

    fun setGyroscopeEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSensorSettings(gyroEnabled = enabled) }
    }

    fun setVibrationThreshold(value: Float) {
        viewModelScope.launch { repository.updateSensorSettings(vibrationThreshold = value) }
    }

    // Імпульс тимчасово підставляє демонстраційні показники акселерометра й гіроскопа.
    fun triggerTestImpulse() {
        if (impulseJob?.isActive == true) return
        impulseJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestImpulseRunning = true,
                    lastActionHint = "Триває демонстраційний імпульс…"
                )
            }
            try {
                val steps = listOf(1.4f, 3.1f, 4.2f, 2.9f, 1.2f, 0f)
                for (g in steps) {
                    val vib = g * 2.1f
                    val ax = g * 1.1f
                    val ay = -g * 0.6f
                    _uiState.update {
                        it.copy(
                            gyroZ = g,
                            accelX = ax,
                            accelY = ay,
                            tiltMagnitude = sqrt(ax * ax + ay * ay),
                            vibrationMs2 = vib,
                            isVibrationAlert = vib > settings.value.vibrationThreshold
                        )
                    }
                    delay(320L)
                }
            } finally {
                _uiState.update {
                    it.copy(
                        isTestImpulseRunning = false,
                        isVibrationAlert = false,
                        lastActionHint = "Демонстраційний імпульс завершено."
                    )
                }
            }
        }
    }

    fun sendInstantCriticalAlert(wellName: String = "Ужгородська Св-3") {
        viewModelScope.launch {
            val title = "Тестова тривога: перегрів контуру"
            val msg = "$wellName: температура 242 °C, тиск 31,8 бар. Потрібне підтвердження оператора."
            val displayResult = AlertNotificationHelper.showInteractiveAlert(
                context = appContext,
                category = "Термоконтроль",
                title = title,
                message = msg,
                isCritical = true
            )
            val statusText = if (displayResult.shown) "Сповіщення надіслано" else "Сповіщення не показано: немає дозволу"
            repository.upsertIncident(
                IncidentLogEntity(
                    notificationId = displayResult.notificationId,
                    category = "Термоконтроль",
                    title = title,
                    message = msg,
                    status = statusText
                )
            )
            _uiState.update {
                it.copy(
                    lastActionHint = if (displayResult.shown) {
                        "Тестову тривогу #${displayResult.notificationId} надіслано"
                    } else {
                        "Сповіщення #${displayResult.notificationId} не показано. Дозвольте показ сповіщень."
                    }
                )
            }
        }
    }

    fun scheduleMaintenanceReminder(delaySeconds: Long = 5L) {
        viewModelScope.launch {
            val title = "Регламентний огляд свердловини"
            val msg = "Заплановано перевірку клапанів зворотного закачування."
            val id = AlertNotificationHelper.scheduleAlert(
                context = appContext,
                category = "Регламент",
                title = title,
                message = msg,
                delaySeconds = delaySeconds,
                isCritical = false
            )
            val permWarning = if (AlertNotificationHelper.hasNotificationPermission(appContext)) {
                "Заплановано (+${delaySeconds}с)"
            } else {
                "Заплановано (немає дозволу)"
            }
            repository.upsertIncident(
                IncidentLogEntity(
                    notificationId = id,
                    category = "Регламент",
                    title = title,
                    message = msg,
                    status = permWarning
                )
            )
            _uiState.update {
                it.copy(
                    lastActionHint = "Нагадування #$id заплановано через $delaySeconds с"
                )
            }
        }
    }

    fun clearIncidents() {
        viewModelScope.launch {
            repository.clearIncidents()
            _uiState.update { it.copy(lastActionHint = "Журнал інцидентів очищено") }
        }
    }
}