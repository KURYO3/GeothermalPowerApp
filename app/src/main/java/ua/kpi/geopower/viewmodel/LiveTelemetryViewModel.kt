package ua.kpi.geopower.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.repository.GeothermalRepository
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.domain.OperationalStatus
import java.io.IOException
import kotlin.random.Random

sealed class StreamHealth {
    data object Active : StreamHealth()
    data class Retrying(val attempt: Int, val reason: String) : StreamHealth()
    data class NoiseFiltered(val filteredCount: Int, val lastValueKw: Double) : StreamHealth()
}

data class RawWellTelemetry(
    val wellId: Int,
    val wellName: String,
    val temperatureC: Double,
    val pressureBar: Double,
    val flowRateKgS: Double,
    val rawPowerKw: Double,
    val maxPowerKw: Double,
    val timestampMs: Long
)

data class ProcessedWellTelemetry(
    val wellId: Int,
    val wellName: String,
    val temperatureC: Double,
    val pressureBar: Double,
    val flowRateKgS: Double,
    val calibratedPowerKw: Double,
    val maxPowerKw: Double,
    val utilizationPercent: Double,
    val thermalReserveC: Double,
    val status: OperationalStatus,
    val timestampMs: Long
)

data class ForecastStreamPacket(
    val wellId: Int,
    val binaryCycleBonusKw: Double,
    val expectedTempC: Double,
    val modelConfidencePercent: Int,
    val timestampMs: Long
)

data class CombinedTelemetryUi(
    val sensor: ProcessedWellTelemetry,
    val forecast: ForecastStreamPacket,
    val combinedPowerKw: Double,
    val deviationFromBaseKw: Double
)

@OptIn(ExperimentalCoroutinesApi::class)
class LiveTelemetryViewModel(
    private val repository: GeothermalRepository
) : ViewModel() {

    val availableWells: StateFlow<List<GeothermalWellEntity>> = repository.observeWells()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _selectedWellId = MutableStateFlow<Int?>(null)
    val selectedWellId: StateFlow<Int?> = _selectedWellId.asStateFlow()

    private val _streamHealth = MutableStateFlow<StreamHealth>(StreamHealth.Active)
    val streamHealth: StateFlow<StreamHealth> = _streamHealth.asStateFlow()

    private val _retryCount = MutableStateFlow(0)
    val retryCount: StateFlow<Int> = _retryCount.asStateFlow()

    private val _filteredNoiseCount = MutableStateFlow(0)
    val filteredNoiseCount: StateFlow<Int> = _filteredNoiseCount.asStateFlow()

    @Volatile
    private var simulateFaultFlag = false

    fun selectWell(wellId: Int) {
        if (_selectedWellId.value != wellId) {
            simulateFaultFlag = false
            _selectedWellId.value = wellId
        }
    }

    fun triggerSimulatedSensorFault() {
        simulateFaultFlag = true
    }

    private val activeWellIdFlow: Flow<Int?> = combine(
        availableWells,
        _selectedWellId
    ) { wells, selectedId ->
        wells.find { it.id == selectedId }?.id ?: wells.firstOrNull()?.id
    }.distinctUntilChanged()

    private fun buildSensorHotFlow(wellId: Int): SharedFlow<ProcessedWellTelemetry> {
        return flow {
            while (true) {
                delay(1_000L)
                val well = availableWells.value.find { it.id == wellId } ?: continue
                if (simulateFaultFlag) {
                    simulateFaultFlag = false
                    throw IOException("Імітація втрати зв'язку зі свердловиною «${well.name}»")
                }

                val isNoiseSpike = Random.nextInt(100) < 15
                val temp = (well.temperatureC + Random.nextDouble(-6.0, 8.0)).coerceIn(85.0, 255.0)
                val pressure = (well.pressureBar + Random.nextDouble(-1.8, 2.2)).coerceIn(5.0, 36.0)
                val flowRate = (well.flowRateKgS + Random.nextDouble(-2.0, 2.5)).coerceAtLeast(1.0)

                val rawPower = if (isNoiseSpike) {
                    Random.nextDouble(5.0, 18.0)
                } else {
                    GeothermalCalculator.calculateElectricalPowerKw(
                        flowRateKgS = flowRate,
                        wellTempC = temp
                    )
                }

                emit(
                    RawWellTelemetry(
                        wellId = well.id,
                        wellName = well.name,
                        temperatureC = temp,
                        pressureBar = pressure,
                        flowRateKgS = flowRate,
                        rawPowerKw = rawPower,
                        maxPowerKw = well.maxPowerKw,
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }
        }
            .filter { packet ->
                val isValid = packet.rawPowerKw >= 25.0 && packet.temperatureC in 70.0..260.0
                if (!isValid) {
                    val count = _filteredNoiseCount.value + 1
                    _filteredNoiseCount.value = count
                    _streamHealth.value = StreamHealth.NoiseFiltered(count, packet.rawPowerKw)
                }
                isValid
            }
            .map { packet ->
                val calibratedPower = packet.rawPowerKw * 1.02
                val utilization = GeothermalCalculator.calculateUtilizationPercent(
                    currentPowerKw = calibratedPower,
                    maxPowerKw = packet.maxPowerKw
                )
                val reserve = GeothermalCalculator.calculateThermalReserveC(packet.temperatureC)
                val status = GeothermalCalculator.classifyStatus(
                    temperatureC = packet.temperatureC,
                    pressureBar = packet.pressureBar,
                    currentPowerKw = calibratedPower,
                    maxPowerKw = packet.maxPowerKw
                )
                _streamHealth.value = StreamHealth.Active
                ProcessedWellTelemetry(
                    wellId = packet.wellId,
                    wellName = packet.wellName,
                    temperatureC = packet.temperatureC,
                    pressureBar = packet.pressureBar,
                    flowRateKgS = packet.flowRateKgS,
                    calibratedPowerKw = calibratedPower,
                    maxPowerKw = packet.maxPowerKw,
                    utilizationPercent = utilization,
                    thermalReserveC = reserve,
                    status = status,
                    timestampMs = packet.timestampMs
                )
            }
            .retryWhen { cause, attempt ->
                if (cause is CancellationException) return@retryWhen false
                val nextRetry = _retryCount.value + 1
                _retryCount.value = nextRetry
                val reason = cause.message ?: "Збій потоку телеметрії"
                _streamHealth.value = StreamHealth.Retrying(nextRetry, reason)
                repository.logDiagnosticError("Повторний запуск телеметрії № $nextRetry: $reason")
                delay(1_200L)
                attempt < 20
            }
            .shareIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L, replayExpirationMillis = 0L),
                replay = 1
            )
    }

    private fun buildForecastHotFlow(wellId: Int): SharedFlow<ForecastStreamPacket> {
        return flow {
            while (true) {
                delay(1_500L)
                val well = availableWells.value.find { it.id == wellId } ?: continue
                emit(
                    ForecastStreamPacket(
                        wellId = well.id,
                        binaryCycleBonusKw = 120.0 + Random.nextDouble(0.0, 260.0),
                        expectedTempC = well.temperatureC + Random.nextDouble(-3.0, 5.0),
                        modelConfidencePercent = Random.nextInt(88, 98),
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }
        }.shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 0L, replayExpirationMillis = 0L),
            replay = 1
        )
    }

    // flatMapLatest відписується від попередньої свердловини й запускає потоки для вибраної.
    // До першої пари значень combine інтерфейс очікує дані.
    val combinedTelemetry: StateFlow<CombinedTelemetryUi?> = activeWellIdFlow
        .flatMapLatest { wellId ->
            if (wellId == null) {
                flowOf(null)
            } else {
                val sensorHot = buildSensorHotFlow(wellId)
                val forecastHot = buildForecastHotFlow(wellId)

                combine(sensorHot, forecastHot) { sensor, forecast ->
                    val baseWell = availableWells.value.find { it.id == wellId }
                    val basePower = baseWell?.currentPowerKw ?: sensor.calibratedPowerKw
                    CombinedTelemetryUi(
                        sensor = sensor,
                        forecast = forecast,
                        combinedPowerKw = sensor.calibratedPowerKw + forecast.binaryCycleBonusKw,
                        deviationFromBaseKw = sensor.calibratedPowerKw - basePower
                    )
                }.onStart<CombinedTelemetryUi?> {
                    _streamHealth.value = StreamHealth.Active
                    emit(null)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = null
        )
}
