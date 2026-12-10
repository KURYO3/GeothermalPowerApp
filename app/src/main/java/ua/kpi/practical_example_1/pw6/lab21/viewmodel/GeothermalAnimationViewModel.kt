package ua.kpi.practical_example_1.pw6.lab21.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

// Напрям зміни показника для індикатора тенденції.
enum class TrendDirection { UP, DOWN, STABLE }

// Стан панелі моніторингу модельованої станції.
data class GeothermalDashboardState(
    val temperatureC: Float,
    val pressureBar: Float,
    val flowRateKgS: Float,
    val powerKw: Float,
    val efficiencyPercent: Float,
    val powerTrend: TrendDirection = TrendDirection.STABLE,
    val isLiveMode: Boolean = false,
    val powerHistory: List<Float> = emptyList()
)

// StateFlow передає стан екрана. Початкові й поточні значення обчислюються за тими самими формулами.
class GeothermalAnimationViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<GeothermalDashboardState> = _uiState.asStateFlow()

    private var liveJob: Job? = null

    // Температура, тиск і масова витрата визначають ефективність і потужність станції.
    private fun computeMetrics(
        tempC: Float,
        pressureBar: Float,
        flowKgS: Float
    ): Pair<Float, Float> {
        val clampedTemp = tempC.coerceIn(80f, 260f)
        val clampedPressure = pressureBar.coerceIn(5f, 35f)
        val clampedFlow = flowKgS.coerceIn(5f, 60f)

        val thermalFactor = when {
            clampedTemp < 120f -> 0.55f
            clampedTemp <= 225f -> 0.65f + ((clampedTemp - 120f) / 105f) * 0.27f
            else -> (0.92f - ((clampedTemp - 225f) / 35f) * 0.18f).coerceAtLeast(0.60f)
        }
        val pressureFactor = (0.75f + (clampedPressure / 35f) * 0.25f).coerceIn(0.75f, 1.0f)
        val efficiency = (thermalFactor * pressureFactor * 100f).coerceIn(15f, 98f)

        val deltaT = (clampedTemp - 70f).coerceAtLeast(0f)
        val power = (clampedFlow * 4.186f * deltaT * (efficiency / 100f) * 0.19f)
            .coerceIn(0f, 5000f)

        return power to efficiency
    }

    // Остання точка початкової історії дорівнює поточній потужності.
    private fun createInitialState(): GeothermalDashboardState {
        val baselineSamples = listOf(
            Triple(170f, 16f, 28f),
            Triple(174f, 16.5f, 29f),
            Triple(178f, 17f, 30f),
            Triple(180f, 17.2f, 30.5f),
            Triple(182f, 17.5f, 31f),
            Triple(185f, 18f, 32f)
        )
        val history = baselineSamples.map { (t, p, f) -> computeMetrics(t, p, f).first }
        val (initTemp, initPressure, initFlow) = baselineSamples.last()
        val (initPower, initEfficiency) = computeMetrics(initTemp, initPressure, initFlow)

        return GeothermalDashboardState(
            temperatureC = initTemp,
            pressureBar = initPressure,
            flowRateKgS = initFlow,
            powerKw = initPower,
            efficiencyPercent = initEfficiency,
            powerTrend = TrendDirection.STABLE,
            isLiveMode = false,
            powerHistory = history
        )
    }

    private fun recalculate(
        tempC: Float,
        pressureBar: Float,
        flowKgS: Float,
        previousState: GeothermalDashboardState
    ): GeothermalDashboardState {
        val clampedTemp = tempC.coerceIn(80f, 260f)
        val clampedPressure = pressureBar.coerceIn(5f, 35f)
        val clampedFlow = flowKgS.coerceIn(5f, 60f)

        val (power, efficiency) = computeMetrics(clampedTemp, clampedPressure, clampedFlow)

        val trend = when {
            power > previousState.powerKw + 25f -> TrendDirection.UP
            power < previousState.powerKw - 25f -> TrendDirection.DOWN
            else -> TrendDirection.STABLE
        }

        val updatedHistory = (previousState.powerHistory + power).takeLast(12)

        return previousState.copy(
            temperatureC = clampedTemp,
            pressureBar = clampedPressure,
            flowRateKgS = clampedFlow,
            powerKw = power,
            efficiencyPercent = efficiency,
            powerTrend = trend,
            powerHistory = updatedHistory
        )
    }

    fun updateTemperature(newTemp: Float) {
        _uiState.update { state ->
            recalculate(newTemp, state.pressureBar, state.flowRateKgS, state)
        }
    }

    fun updatePressure(newPressure: Float) {
        _uiState.update { state ->
            recalculate(state.temperatureC, newPressure, state.flowRateKgS, state)
        }
    }

    fun updateFlowRate(newFlow: Float) {
        _uiState.update { state ->
            recalculate(state.temperatureC, state.pressureBar, newFlow, state)
        }
    }

    fun simulateTelemetryStep() {
        _uiState.update { state ->
            val nextTemp = (state.temperatureC + Random.nextInt(-22, 25)).coerceIn(95f, 255f)
            val nextPressure = (state.pressureBar + Random.nextFloat() * 6f - 3f).coerceIn(7f, 34f)
            val nextFlow = (state.flowRateKgS + Random.nextFloat() * 12f - 6f).coerceIn(10f, 58f)
            recalculate(nextTemp, nextPressure, nextFlow, state)
        }
    }

    fun toggleLiveMode(enabled: Boolean) {
        liveJob?.cancel()
        _uiState.update { it.copy(isLiveMode = enabled) }
        if (enabled) {
            liveJob = viewModelScope.launch {
                while (true) {
                    delay(1500L)
                    simulateTelemetryStep()
                }
            }
        }
    }

    fun resetDefaults() {
        toggleLiveMode(false)
        _uiState.value = createInitialState()
    }
}