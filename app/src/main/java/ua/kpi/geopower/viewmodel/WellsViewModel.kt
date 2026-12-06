package ua.kpi.geopower.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity
import ua.kpi.geopower.data.remote.ForecastDto
import ua.kpi.geopower.data.repository.GeothermalRepository
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.domain.StationSummaryStats

enum class WellSortField(val label: String) {
    NAME("Назва"),
    POWER("Потужність"),
    TEMPERATURE("Температура"),
    PRESSURE("Тиск"),
    UTILIZATION("КВП %")
}

data class WellFilterCriteria(
    val query: String = "",
    val statusFilter: OperationalStatus? = null,
    val typeFilter: String? = null,
    val sortField: WellSortField = WellSortField.NAME,
    val ascending: Boolean = true
)

data class WellsUiState(
    val wells: List<GeothermalWellEntity> = emptyList(),
    val totalCount: Int = 0,
    val summary: StationSummaryStats = StationSummaryStats(0, 0, 0.0, 0.0, 0.0, 0),
    val statusCounts: Map<OperationalStatus, Int> = emptyMap(),
    val criteria: WellFilterCriteria = WellFilterCriteria(),
    val selectedWellId: Int? = null,
    val isSyncing: Boolean = false,
    val bannerMessage: String? = null
)

data class WellDetailsExtraState(
    val avgTemperatureC: Double? = null,
    val avgPowerKw: Double? = null,
    val forecasts: List<ForecastDto> = emptyList(),
    val isForecastLoading: Boolean = false,
    val message: String? = null,
    val errorMessage: String? = null
)

class WellsViewModel(
    private val repository: GeothermalRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _statusFilter = MutableStateFlow<OperationalStatus?>(null)
    private val _typeFilter = MutableStateFlow<String?>(null)
    private val _sortField = MutableStateFlow(WellSortField.NAME)
    private val _ascending = MutableStateFlow(true)
    private val _selectedWellId = MutableStateFlow<Int?>(null)
    private val _isSyncing = MutableStateFlow(false)
    private val _bannerMessage = MutableStateFlow<String?>(null)

    private val _detailsExtra = MutableStateFlow(WellDetailsExtraState())
    val detailsExtra: StateFlow<WellDetailsExtraState> = _detailsExtra.asStateFlow()

    private val criteriaFlow: Flow<WellFilterCriteria> = combine(
        _query,
        _statusFilter,
        _typeFilter,
        _sortField,
        _ascending
    ) { query, status, type, sortField, asc ->
        WellFilterCriteria(query, status, type, sortField, asc)
    }

    val uiState: StateFlow<WellsUiState> = combine(
        repository.observeWells(),
        criteriaFlow,
        _selectedWellId,
        _isSyncing,
        _bannerMessage
    ) { allWells, criteria, selectedId, syncing, banner ->
        val normalizedQuery = criteria.query.trim().lowercase()

        val counts = mapOf(
            OperationalStatus.NORMAL to allWells.count { it.operationalStatus == OperationalStatus.NORMAL },
            OperationalStatus.WARNING to allWells.count { it.operationalStatus == OperationalStatus.WARNING },
            OperationalStatus.CRITICAL to allWells.count { it.operationalStatus == OperationalStatus.CRITICAL }
        )

        val filtered = allWells.filter { well ->
            val matchesQuery = normalizedQuery.isEmpty() ||
                    well.name.lowercase().contains(normalizedQuery) ||
                    well.location.lowercase().contains(normalizedQuery) ||
                    well.stationType.lowercase().contains(normalizedQuery) ||
                    "#${well.id}".contains(normalizedQuery)

            val matchesStatus = criteria.statusFilter == null ||
                    well.operationalStatus == criteria.statusFilter

            val matchesType = criteria.typeFilter == null ||
                    well.stationType.equals(criteria.typeFilter, ignoreCase = true)

            matchesQuery && matchesStatus && matchesType
        }

        val sorted = filtered.sortedWith(buildComparator(criteria.sortField, criteria.ascending))
        val validSelection = selectedId?.takeIf { id -> sorted.any { it.id == id } }

        WellsUiState(
            wells = sorted,
            totalCount = allWells.size,
            summary = GeothermalCalculator.calculateSummaryStats(allWells.map { it.toMetricsSnapshot() }),
            statusCounts = counts,
            criteria = criteria,
            selectedWellId = validSelection,
            isSyncing = syncing,
            bannerMessage = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WellsUiState(isSyncing = true)
    )

    init {
        syncFromApi()
    }

    fun syncFromApi() {
        viewModelScope.launch {
            _isSyncing.value = true
            val result = repository.syncWells()
            result.fold(
                onSuccess = { count ->
                    _bannerMessage.value = "Синхронізацію завершено. Свердловин: $count"
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message
                }
            )
            _isSyncing.value = false
        }
    }

    fun onQueryChange(value: String) { _query.value = value }
    fun onStatusFilterChange(status: OperationalStatus?) { _statusFilter.value = status }
    fun onTypeFilterChange(type: String?) { _typeFilter.value = type }
    fun onSortFieldChange(field: WellSortField) { _sortField.value = field }
    fun toggleSortDirection() { _ascending.value = !_ascending.value }
    fun selectWell(wellId: Int?) { _selectedWellId.value = wellId }
    fun clearBanner() { _bannerMessage.value = null }
    fun clearDetailsMessages() {
        _detailsExtra.update { it.copy(message = null, errorMessage = null) }
    }

    fun resetFilters() {
        _query.value = ""
        _statusFilter.value = null
        _typeFilter.value = null
    }

    fun observeWell(wellId: Int): Flow<GeothermalWellEntity?> = repository.observeWell(wellId)

    fun observeTelemetry(wellId: Int): Flow<List<WellTelemetryEntity>> =
        repository.observeTelemetry(wellId)

    fun loadWellAnalytics(wellId: Int) {
        viewModelScope.launch {
            _detailsExtra.update { it.copy(isForecastLoading = true, message = null, errorMessage = null) }
            val (avgTemp, avgPower) = repository.getWellAverages(wellId)
            val forecastResult = repository.getForecasts(wellId)
            forecastResult.fold(
                onSuccess = { list ->
                    _detailsExtra.update {
                        it.copy(
                            avgTemperatureC = avgTemp,
                            avgPowerKw = avgPower,
                            forecasts = list,
                            isForecastLoading = false
                        )
                    }
                },
                onFailure = { err ->
                    _detailsExtra.update {
                        it.copy(
                            avgTemperatureC = avgTemp,
                            avgPowerKw = avgPower,
                            isForecastLoading = false,
                            errorMessage = err.message
                        )
                    }
                }
            )
        }
    }

    fun saveWell(well: GeothermalWellEntity, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveWell(well).fold(
                onSuccess = {
                    _bannerMessage.value = "Свердловину «${well.name}» збережено"
                    onSuccess()
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message
                }
            )
        }
    }

    fun deleteWell(well: GeothermalWellEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteWell(well).fold(
                onSuccess = {
                    _bannerMessage.value = "Свердловину «${well.name}» видалено"
                    onDeleted()
                },
                onFailure = { err ->
                    _bannerMessage.value = err.message
                }
            )
        }
    }

    fun validateTelemetryParameters(
        temperatureC: Double?,
        pressureBar: Double?,
        flowRateKgS: Double?
    ): String? {
        if (temperatureC == null || pressureBar == null || flowRateKgS == null) {
            return "Заповніть усі числові поля заміру"
        }
        if (temperatureC !in 71.0..350.0) {
            return "Температура має бути в межах 71..350 °C. Температура зворотного закачування: 70 °C."
        }
        if (pressureBar !in 1.0..60.0) {
            return "Тиск пари має бути від 1 до 60 бар"
        }
        if (flowRateKgS !in 0.5..500.0) {
            return "Витрата флюїду має бути від 0,5 до 500 кг/с"
        }
        val powerKw = GeothermalCalculator.calculateElectricalPowerKw(flowRateKgS, temperatureC)
        if (powerKw <= 0.0 || powerKw > 50_000.0) {
            return "Розрахункова потужність (${"%.1f".format(powerKw)} кВт) поза допустимими межами"
        }
        return null
    }

    fun addTelemetryReading(
        wellId: Int,
        temperatureC: Double?,
        pressureBar: Double?,
        flowRateKgS: Double?,
        onSaved: () -> Unit = {}
    ) {
        val validationError = validateTelemetryParameters(temperatureC, pressureBar, flowRateKgS)
        if (validationError != null) {
            _detailsExtra.update { it.copy(errorMessage = validationError, message = null) }
            return
        }

        val temp = temperatureC!!
        val pressure = pressureBar!!
        val flow = flowRateKgS!!
        val powerKw = GeothermalCalculator.calculateElectricalPowerKw(
            flowRateKgS = flow,
            wellTempC = temp
        )

        viewModelScope.launch {
            val result = repository.addTelemetry(
                WellTelemetryEntity(
                    wellId = wellId,
                    temperatureC = temp,
                    pressureBar = pressure,
                    flowRateKgS = flow,
                    powerKw = powerKw
                )
            )
            result.fold(
                onSuccess = {
                    val (avgTemp, avgPower) = repository.getWellAverages(wellId)
                    _detailsExtra.update {
                        it.copy(
                            avgTemperatureC = avgTemp,
                            avgPowerKw = avgPower,
                            message = "Замір успішно збережено (${"%.1f".format(powerKw)} кВт)",
                            errorMessage = null
                        )
                    }
                    onSaved()
                },
                onFailure = { err ->
                    _detailsExtra.update {
                        it.copy(
                            message = null,
                            errorMessage = err.message ?: "Помилка запису заміру до бази даних"
                        )
                    }
                }
            )
        }
    }

    fun deleteTelemetryReading(record: WellTelemetryEntity) {
        viewModelScope.launch {
            repository.deleteTelemetry(record)
            val (avgTemp, avgPower) = repository.getWellAverages(record.wellId)
            _detailsExtra.update { it.copy(avgTemperatureC = avgTemp, avgPowerKw = avgPower) }
        }
    }

    private fun buildComparator(
        field: WellSortField,
        ascending: Boolean
    ): Comparator<GeothermalWellEntity> {
        val base = when (field) {
            WellSortField.NAME -> compareBy<GeothermalWellEntity> { it.name.lowercase() }
            WellSortField.POWER -> compareBy<GeothermalWellEntity> { it.currentPowerKw }
            WellSortField.TEMPERATURE -> compareBy<GeothermalWellEntity> { it.temperatureC }
            WellSortField.PRESSURE -> compareBy<GeothermalWellEntity> { it.pressureBar }
            WellSortField.UTILIZATION -> compareBy<GeothermalWellEntity> { it.utilizationPercent }
        }
        return if (ascending) base else base.reversed()
    }
}