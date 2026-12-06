package ua.kpi.geopower.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity
import ua.kpi.geopower.data.repository.GeothermalRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

enum class AnalyticsMode(val title: String) {
    ROOM_HISTORY("Історія замірів"),
    DEMO_FORECAST("Демо та прогноз")
}

enum class HistoryTimeRange(val title: String, val durationMs: Long?) {
    LAST_24H("24 год", 24L * 3_600_000L),
    LAST_7D("7 днів", 7L * 24L * 3_600_000L),
    LAST_30D("30 днів", 30L * 24L * 3_600_000L),
    ALL("Увесь час", null)
}

enum class AnalyticsInterval(val title: String) {
    HOURS("Години"),
    DAYS("Дні"),
    WEEKS("Тижні"),
    ZONES("Зони станції")
}

data class AnalyticsChartPoint(
    val label: String,
    val actualPowerKw: Float,
    val forecastPowerKw: Float,
    val temperatureC: Float? = null,
    val pressureBar: Float? = null
)

data class AnalyticsUiState(
    val mode: AnalyticsMode = AnalyticsMode.ROOM_HISTORY,
    val wells: List<GeothermalWellEntity> = emptyList(),
    val selectedWellId: Int? = null, // null = усі свердловини
    val historyRange: HistoryTimeRange = HistoryTimeRange.LAST_7D,
    val interval: AnalyticsInterval = AnalyticsInterval.HOURS,
    val points: List<AnalyticsChartPoint> = emptyList(),
    val averageKw: Float = 0f,
    val peakKw: Float = 0f,
    val minKw: Float = 0f,
    val recordCount: Int = 0,
    val dataVersion: Int = 1
) {
    val hasData: Boolean get() = points.isNotEmpty()
}

private data class AnalyticsControls(
    val mode: AnalyticsMode,
    val selectedWellId: Int?,
    val historyRange: HistoryTimeRange,
    val demoInterval: AnalyticsInterval,
    val demoSeed: Int
)

class AnalyticsViewModel(
    private val repository: GeothermalRepository
) : ViewModel() {

    private val _mode = MutableStateFlow(AnalyticsMode.ROOM_HISTORY)
    private val _selectedWellId = MutableStateFlow<Int?>(null)
    private val _historyRange = MutableStateFlow(HistoryTimeRange.LAST_7D)
    private val _demoInterval = MutableStateFlow(AnalyticsInterval.HOURS)
    private val _demoSeed = MutableStateFlow(707)

    private val controlsFlow = combine(
        _mode,
        _selectedWellId,
        _historyRange,
        _demoInterval,
        _demoSeed
    ) { mode, wellId, range, interval, seed ->
        AnalyticsControls(mode, wellId, range, interval, seed)
    }

    val uiState: StateFlow<AnalyticsUiState> = combine(
        repository.observeWells(),
        repository.observeAllTelemetry(),
        controlsFlow
    ) { wells, allTelemetry, controls ->
        val validWellId = controls.selectedWellId?.takeIf { id -> wells.any { it.id == id } }

        if (controls.mode == AnalyticsMode.ROOM_HISTORY) {
            buildRoomHistoryState(wells, allTelemetry, validWellId, controls.historyRange, controls.demoInterval)
        } else {
            buildDemoForecastState(wells, validWellId, controls.historyRange, controls.demoInterval, controls.demoSeed)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AnalyticsUiState()
    )

    fun selectMode(mode: AnalyticsMode) {
        _mode.value = mode
    }

    fun selectWell(wellId: Int?) {
        _selectedWellId.value = wellId
    }

    fun selectHistoryRange(range: HistoryTimeRange) {
        _historyRange.value = range
    }

    fun selectInterval(interval: AnalyticsInterval) {
        _demoInterval.value = interval
    }

    fun refreshDataset() {
        _demoSeed.value += 19
    }

    private fun buildRoomHistoryState(
        wells: List<GeothermalWellEntity>,
        allTelemetry: List<WellTelemetryEntity>,
        selectedWellId: Int?,
        range: HistoryTimeRange,
        demoInterval: AnalyticsInterval
    ): AnalyticsUiState {
        val now = System.currentTimeMillis()
        val minTimestamp = range.durationMs?.let { now - it } ?: Long.MIN_VALUE

        val filtered = allTelemetry
            .filter { rec ->
                val matchesWell = selectedWellId == null || rec.wellId == selectedWellId
                val matchesRange = rec.timestampMs >= minTimestamp
                matchesWell && matchesRange
            }
            .sortedBy { it.timestampMs }
            .takeLast(32)

        val pattern = if (range == HistoryTimeRange.LAST_24H) "HH:mm" else "dd.MM HH:mm"
        val fmt = SimpleDateFormat(pattern, Locale.getDefault())

        // Стовпчики показують збережену потужність, а лінія згладжує послідовність замірів.
        var smoothed = filtered.firstOrNull()?.powerKw?.toFloat() ?: 0f
        val points = filtered.map { rec ->
            val actual = rec.powerKw.toFloat()
            smoothed = smoothed * 0.6f + actual * 0.4f
            AnalyticsChartPoint(
                label = fmt.format(Date(rec.timestampMs)),
                actualPowerKw = actual,
                forecastPowerKw = smoothed,
                temperatureC = rec.temperatureC.toFloat(),
                pressureBar = rec.pressureBar.toFloat()
            )
        }

        val values = points.map { it.actualPowerKw }
        val signature = filtered.hashCode() * 31 + range.ordinal * 7 + (selectedWellId ?: -1)

        return AnalyticsUiState(
            mode = AnalyticsMode.ROOM_HISTORY,
            wells = wells,
            selectedWellId = selectedWellId,
            historyRange = range,
            interval = demoInterval,
            points = points,
            averageKw = if (values.isNotEmpty()) values.average().toFloat() else 0f,
            peakKw = values.maxOrNull() ?: 0f,
            minKw = values.minOrNull() ?: 0f,
            recordCount = filtered.size,
            dataVersion = signature
        )
    }

    private fun buildDemoForecastState(
        wells: List<GeothermalWellEntity>,
        selectedWellId: Int?,
        range: HistoryTimeRange,
        interval: AnalyticsInterval,
        seed: Int
    ): AnalyticsUiState {
        val rnd = Random(seed + interval.ordinal * 41)
        val labels = when (interval) {
            AnalyticsInterval.HOURS -> (0..23).map { "%02d:00".format(it) }
            AnalyticsInterval.DAYS -> listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд")
            AnalyticsInterval.WEEKS -> listOf("Тиж. 1", "Тиж. 2", "Тиж. 3", "Тиж. 4")
            AnalyticsInterval.ZONES -> wells.takeIf { it.isNotEmpty() }?.map { it.name.take(11) }
                ?: listOf("Берегово", "Мукачево", "Ужгород", "Косів", "КПІ-5")
        }

        val points = labels.map { label ->
            val actual = when (interval) {
                AnalyticsInterval.HOURS -> 1600f + rnd.nextFloat() * 1100f
                AnalyticsInterval.DAYS -> 2100f + rnd.nextFloat() * 900f
                AnalyticsInterval.WEEKS -> 2300f + rnd.nextFloat() * 750f
                AnalyticsInterval.ZONES -> 1150f + rnd.nextFloat() * 2150f
            }
            val forecast = (actual * (0.93f + rnd.nextFloat() * 0.14f)).coerceAtLeast(100f)
            AnalyticsChartPoint(label, actual, forecast)
        }

        val values = points.map { it.actualPowerKw }
        return AnalyticsUiState(
            mode = AnalyticsMode.DEMO_FORECAST,
            wells = wells,
            selectedWellId = selectedWellId,
            historyRange = range,
            interval = interval,
            points = points,
            averageKw = if (values.isNotEmpty()) values.average().toFloat() else 0f,
            peakKw = values.maxOrNull() ?: 0f,
            minKw = values.minOrNull() ?: 0f,
            recordCount = points.size,
            dataVersion = seed * 31 + interval.ordinal
        )
    }
}