package ua.kpi.practical_example_1.pw5.lab19.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

// Часові інтервали й окремий режим порівняння зон станції
enum class ChartInterval(val title: String) {
    HOURS("Години"),
    DAYS("Дні"),
    WEEKS("Тижні"),
    ZONES("Зони")
}

// Модельована потужність і прогноз для однієї точки графіка
data class GeothermalChartPoint(
    val label: String,
    val actualPowerKw: Float,
    val forecastPowerKw: Float
)

// Дані графіка та підсумки стовпчикового ряду
data class GeothermalChartUiState(
    val interval: ChartInterval = ChartInterval.HOURS,
    val points: List<GeothermalChartPoint> = emptyList(),
    val averageKw: Float = 0f,
    val peakKw: Float = 0f,
    val minKw: Float = 0f,
    val version: Int = 0 // За версією екран визначає, коли замінити набір даних
)

// Генерує окремий демонстраційний набір для кожного режиму й публікує його через StateFlow
class GeothermalChartViewModel : ViewModel() {

    private var seedCounter = 321

    private val _uiState = MutableStateFlow(buildState(ChartInterval.HOURS, seedCounter, 1))
    val uiState: StateFlow<GeothermalChartUiState> = _uiState.asStateFlow()

    fun selectInterval(interval: ChartInterval) {
        val nextVersion = _uiState.value.version + 1
        _uiState.value = buildState(interval, seedCounter, nextVersion)
    }

    fun refreshData() {
        seedCounter += 17
        val nextVersion = _uiState.value.version + 1
        _uiState.value = buildState(_uiState.value.interval, seedCounter, nextVersion)
    }

    private fun buildState(
        interval: ChartInterval,
        seed: Int,
        version: Int
    ): GeothermalChartUiState {
        val random = Random(seed + interval.ordinal * 31)

        val labels = when (interval) {
            ChartInterval.HOURS -> (0..23).map { "%02d:00".format(it) }
            ChartInterval.DAYS -> (1..7).map { "День $it" }
            ChartInterval.WEEKS -> (1..4).map { "Тиждень $it" }
            ChartInterval.ZONES -> listOf("Свердловина 1", "Свердловина 2", "Турбіна", "Бінарний блок", "Теплообмінник")
        }

        val points = labels.map { label ->
            val actual = when (interval) {
                ChartInterval.HOURS -> 65f + random.nextFloat() * 55f
                ChartInterval.DAYS -> 220f + random.nextFloat() * 110f
                ChartInterval.WEEKS -> 850f + random.nextFloat() * 260f
                ChartInterval.ZONES -> 45f + random.nextFloat() * 75f
            }
            // Прогноз відхиляється від модельованого значення приблизно на ±8 % до обмеження знизу
            val forecast = (actual * (0.92f + random.nextFloat() * 0.16f)).coerceAtLeast(10f)
            GeothermalChartPoint(
                label = label,
                actualPowerKw = actual,
                forecastPowerKw = forecast
            )
        }

        val values = points.map { it.actualPowerKw }
        val avg = if (values.isNotEmpty()) values.average().toFloat() else 0f
        val peak = values.maxOrNull() ?: 0f
        val min = values.minOrNull() ?: 0f

        return GeothermalChartUiState(
            interval = interval,
            points = points,
            averageKw = avg,
            peakKw = peak,
            minKw = min,
            version = version
        )
    }
}