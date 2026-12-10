package ua.kpi.practical_example_1.pw6.lab25.data

import kotlinx.coroutines.delay
import kotlin.math.roundToInt

data class GeothermalForecastResult(
    val temperatureC: Double,
    val flowRateKgS: Double,
    val efficiencyPercent: Double,
    val powerKw: Double,
    val thermalDeltaC: Double,
    val status: String,
    val isSafe: Boolean
)

interface GeothermalTelemetrySource {
    suspend fun fetchCalibrationFactor(): Double
    fun getDefaultTemperatureC(): Double
    fun getDefaultFlowRateKgS(): Double
    fun getDefaultEfficiencyPercent(): Double
}

class DefaultGeothermalTelemetrySource(
    private val simulatedDelayMs: Long = 500L
) : GeothermalTelemetrySource {

    override suspend fun fetchCalibrationFactor(): Double {
        if (simulatedDelayMs > 0L) delay(simulatedDelayMs)
        return 1.0
    }

    override fun getDefaultTemperatureC(): Double = 195.0
    override fun getDefaultFlowRateKgS(): Double = 28.0
    override fun getDefaultEfficiencyPercent(): Double = 16.0
}

class GeothermalForecastCalculator(
    private val telemetrySource: GeothermalTelemetrySource = DefaultGeothermalTelemetrySource()
) {

    companion object {
        const val REINJECTION_TEMP_C = 70.0
        const val SPECIFIC_HEAT_WATER = 4.186
    }

    fun calculatePowerKw(
        temperatureC: Double,
        flowRateKgS: Double,
        efficiencyPercent: Double,
        calibrationFactor: Double = 1.0
    ): Double {
        if (!temperatureC.isFinite() || !flowRateKgS.isFinite() ||
            !efficiencyPercent.isFinite() || !calibrationFactor.isFinite()
        ) {
            return 0.0
        }
        if (flowRateKgS <= 0.0 || efficiencyPercent <= 0.0 || calibrationFactor <= 0.0) {
            return 0.0
        }
        val deltaT = (temperatureC - REINJECTION_TEMP_C).coerceAtLeast(0.0)
        if (deltaT <= 0.0) return 0.0

        val clampedEff = efficiencyPercent.coerceIn(0.0, 100.0) / 100.0
        val rawPower = flowRateKgS * SPECIFIC_HEAT_WATER * deltaT * clampedEff * calibrationFactor
        if (!rawPower.isFinite()) return 0.0
        return (rawPower * 100.0).roundToInt() / 100.0
    }

    fun evaluateWellStatus(temperatureC: Double, powerKw: Double): Pair<String, Boolean> {
        if (!temperatureC.isFinite() || !powerKw.isFinite()) {
            return "Некоректні дані" to false
        }
        return when {
            temperatureC >= 240.0 -> "Критичний перегрів" to false
            temperatureC >= 215.0 -> "Підвищена температура" to true
            powerKw <= 0.0 -> "Генерація відсутня" to false
            powerKw < 500.0 -> "Знижений режим" to true
            else -> "Штатний режим" to true
        }
    }

    fun validateInput(rawText: String, fieldName: String): String? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null
        val number = trimmed.replace(",", ".").toDoubleOrNull()
            ?: return "Поле «$fieldName» має містити число"
        if (!number.isFinite()) {
            return "Поле «$fieldName» має містити скінченне число"
        }
        if (number < 0.0) {
            return "Поле «$fieldName» не може бути від'ємним"
        }
        return null
    }

    suspend fun calculateForecastAsync(
        tempInput: String,
        flowInput: String,
        efficiencyInput: String
    ): Result<GeothermalForecastResult> {
        validateInput(tempInput, "Температура")?.let { return Result.failure(IllegalArgumentException(it)) }
        validateInput(flowInput, "Витрата флюїду")?.let { return Result.failure(IllegalArgumentException(it)) }
        validateInput(efficiencyInput, "ККД турбіни")?.let { return Result.failure(IllegalArgumentException(it)) }

        val temp = tempInput.trim().replace(",", ".").toDoubleOrNull()
            ?: telemetrySource.getDefaultTemperatureC()
        val flow = flowInput.trim().replace(",", ".").toDoubleOrNull()
            ?: telemetrySource.getDefaultFlowRateKgS()
        val eff = efficiencyInput.trim().replace(",", ".").toDoubleOrNull()
            ?: telemetrySource.getDefaultEfficiencyPercent()

        if (!temp.isFinite() || !flow.isFinite() || !eff.isFinite()) {
            return Result.failure(IllegalArgumentException("Параметри розрахунку повинні бути скінченними числами"))
        }

        val calibration = try {
            telemetrySource.fetchCalibrationFactor()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        if (!calibration.isFinite() || calibration <= 0.0) {
            return Result.failure(IllegalArgumentException("Некоректний калібрувальний коефіцієнт"))
        }

        val power = calculatePowerKw(temp, flow, eff, calibration)
        val deltaT = (temp - REINJECTION_TEMP_C).coerceAtLeast(0.0)
        val (status, isSafe) = evaluateWellStatus(temp, power)

        return Result.success(
            GeothermalForecastResult(
                temperatureC = temp,
                flowRateKgS = flow,
                efficiencyPercent = eff.coerceIn(0.0, 100.0),
                powerKw = power,
                thermalDeltaC = (deltaT * 10.0).roundToInt() / 10.0,
                status = status,
                isSafe = isSafe
            )
        )
    }
}