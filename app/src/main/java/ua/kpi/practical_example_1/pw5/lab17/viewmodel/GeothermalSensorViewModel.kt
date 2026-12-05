package ua.kpi.practical_example_1.pw5.lab17.viewmodel

import android.hardware.Sensor
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// Показники, доступність і стан вибору сенсора пристрою
data class GeothermalSensorItem(
    val sensorType: Int,
    val title: String,
    val description: String,
    val unit: String,
    val rawValue: Float = 0f,
    val filteredValue: Float = 0f,
    val isAvailable: Boolean = false,
    val isSelected: Boolean = true,
    val lastUpdatedMs: Long = 0L
)

enum class AlertFilterMode(val label: String) {
    ALL("Усі"),
    EXCEEDED("Вище порога"),
    NORMAL("У межах порога")
}

enum class SensorSortMode(val label: String) {
    BY_NAME("Назва"),
    VALUE_DESC("Спадання"),
    VALUE_ASC("Зростання")
}

// Перевіряє та згладжує показники перед публікацією через StateFlow
class GeothermalSensorViewModel : ViewModel() {

    // Коефіцієнт експоненційного згладжування зменшує вплив окремих стрибків
    private val smoothingAlpha = 0.35f

    private val _sensors = MutableStateFlow(
        listOf(
            GeothermalSensorItem(
                sensorType = Sensor.TYPE_AMBIENT_TEMPERATURE,
                title = "Температура повітря",
                description = "Сенсор температури навколишнього середовища",
                unit = "°C"
            ),
            GeothermalSensorItem(
                sensorType = Sensor.TYPE_ACCELEROMETER,
                title = "Величина прискорення",
                description = "Модуль прискорення за трьома осями",
                unit = "м/с²"
            ),
            GeothermalSensorItem(
                sensorType = Sensor.TYPE_PRESSURE,
                title = "Тиск повітря",
                description = "Барометр пристрою",
                unit = "гПа"
            ),
            GeothermalSensorItem(
                sensorType = Sensor.TYPE_LIGHT,
                title = "Освітленість",
                description = "Сенсор освітленості пристрою",
                unit = "лк"
            )
        )
    )
    val sensors: StateFlow<List<GeothermalSensorItem>> = _sensors.asStateFlow()

    // Спільний числовий поріг для всіх сенсорів
    private val _threshold = MutableStateFlow(50f)
    val threshold: StateFlow<Float> = _threshold.asStateFlow()

    private val _filterMode = MutableStateFlow(AlertFilterMode.ALL)
    val filterMode: StateFlow<AlertFilterMode> = _filterMode.asStateFlow()

    private val _sortMode = MutableStateFlow(SensorSortMode.BY_NAME)
    val sortMode: StateFlow<SensorSortMode> = _sortMode.asStateFlow()

    private val _invalidReadingsCount = MutableStateFlow(0)
    val invalidReadingsCount: StateFlow<Int> = _invalidReadingsCount.asStateFlow()

    // Позначає доступні сенсори за типами, які повідомив SensorManager
    fun registerAvailableSensors(availableTypes: Set<Int>) {
        _sensors.update { list ->
            list.map { item ->
                item.copy(isAvailable = item.sensorType in availableTypes)
            }
        }
    }

    // Межі за типом сенсора відсікають, зокрема, службові значення емулятора
    private fun isValueInPhysicalRange(sensorType: Int, value: Float): Boolean {
        if (value.isNaN() || !value.isFinite()) return false
        return when (sensorType) {
            Sensor.TYPE_AMBIENT_TEMPERATURE -> value in -273.15f..500f
            Sensor.TYPE_ACCELEROMETER -> value in 0f..200f
            Sensor.TYPE_PRESSURE -> value in 0f..2000f
            Sensor.TYPE_LIGHT -> value in 0f..100_000f
            else -> value in -10_000f..10_000f
        }
    }

    // Перший коректний показник зберігається без згладжування
    fun onSensorReading(sensorType: Int, value: Float) {
        if (!isValueInPhysicalRange(sensorType, value)) {
            _invalidReadingsCount.update { it + 1 }
            return
        }

        _sensors.update { list ->
            list.map { item ->
                if (item.sensorType == sensorType) {
                    val smoothed = if (item.lastUpdatedMs == 0L) {
                        value
                    } else {
                        item.filteredValue + smoothingAlpha * (value - item.filteredValue)
                    }
                    item.copy(
                        rawValue = value,
                        filteredValue = smoothed,
                        isAvailable = true,
                        lastUpdatedMs = System.currentTimeMillis()
                    )
                } else {
                    item
                }
            }
        }
    }

    fun toggleSensorSelection(sensorType: Int) {
        _sensors.update { list ->
            list.map { item ->
                if (item.sensorType == sensorType) item.copy(isSelected = !item.isSelected)
                else item
            }
        }
    }

    fun updateThreshold(newThreshold: Float) {
        _threshold.value = newThreshold
    }

    fun updateFilterMode(mode: AlertFilterMode) {
        _filterMode.value = mode
    }

    fun updateSortMode(mode: SensorSortMode) {
        _sortMode.value = mode
    }
}