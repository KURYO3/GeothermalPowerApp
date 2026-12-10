package ua.kpi.practical_example_1.pw6.lab26.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.kpi.practical_example_1.pw6.lab26.util.DeviceResourceMonitor
import ua.kpi.practical_example_1.pw6.lab26.util.DeviceResourceSnapshot
import kotlin.math.sqrt

enum class ChartMetric(val label: String) {
    CPU("CPU"),
    MEMORY("RAM"),
    BATTERY("Батарея"),
    NETWORK("Мережа")
}

data class ResourceMonitorUiState(
    val snapshot: DeviceResourceSnapshot = DeviceResourceSnapshot(),
    val cpuHistory: List<Float> = emptyList(),
    val memoryHistory: List<Float> = emptyList(),
    val batteryHistory: List<Float> = emptyList(),
    val networkHistory: List<Float> = emptyList(),
    val selectedMetric: ChartMetric = ChartMetric.CPU,
    val isDarkTheme: Boolean = false,
    val isMonitoringActive: Boolean = true,
    val pollingIntervalMs: Long = 1000L,
    val isStressTesting: Boolean = false
)

// Опитує ресурси в Dispatchers.Default і зберігає тему в SharedPreferences.
class ResourceMonitorViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("geopower_lab26_prefs", Context.MODE_PRIVATE)
    private val monitor = DeviceResourceMonitor(application)

    private val _uiState = MutableStateFlow(
        ResourceMonitorUiState(
            isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, false)
        )
    )
    val uiState: StateFlow<ResourceMonitorUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null

    init {
        startPollingLoop()
    }

    fun setDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
        _uiState.update { it.copy(isDarkTheme = enabled) }
    }

    fun selectMetric(metric: ChartMetric) {
        _uiState.update { it.copy(selectedMetric = metric) }
    }

    fun setPollingInterval(intervalMs: Long) {
        _uiState.update { it.copy(pollingIntervalMs = intervalMs) }
    }

    fun toggleMonitoring() {
        _uiState.update { it.copy(isMonitoringActive = !it.isMonitoringActive) }
    }

    fun clearHistory() {
        _uiState.update {
            it.copy(
                cpuHistory = emptyList(),
                memoryHistory = emptyList(),
                batteryHistory = emptyList(),
                networkHistory = emptyList()
            )
        }
    }

    // Коротке паралельне навантаження показує реакцію індикатора й графіка CPU.
    fun runCpuStressBurst() {
        if (_uiState.value.isStressTesting) return
        _uiState.update { it.copy(isStressTesting = true) }

        viewModelScope.launch(Dispatchers.Default) {
            val workers = List(Runtime.getRuntime().availableProcessors().coerceAtMost(4)) {
                launch {
                    val endTime = System.currentTimeMillis() + 2500L
                    var acc = 1.0
                    while (System.currentTimeMillis() < endTime && isActive) {
                        acc += sqrt(acc + 12345.6789) % 17.0
                    }
                }
            }
            workers.forEach { it.join() }
            _uiState.update { it.copy(isStressTesting = false) }
        }
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                val current = _uiState.value
                if (current.isMonitoringActive) {
                    val sample = withContext(Dispatchers.Default) {
                        monitor.collectSnapshot()
                    }
                    _uiState.update { state ->
                        state.copy(
                            snapshot = sample,
                            cpuHistory = (state.cpuHistory + sample.cpuPercent).takeLast(MAX_POINTS),
                            memoryHistory = (state.memoryHistory + sample.memoryPercent).takeLast(MAX_POINTS),
                            batteryHistory = (state.batteryHistory + sample.batteryPercent).takeLast(MAX_POINTS),
                            networkHistory = (state.networkHistory + sample.networkPercent).takeLast(MAX_POINTS)
                        )
                    }
                }
                delay(_uiState.value.pollingIntervalMs)
            }
        }
    }

    companion object {
        private const val KEY_DARK_THEME = "dark_theme_enabled"
        private const val MAX_POINTS = 25
    }
}