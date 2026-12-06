package ua.kpi.geopower.domain

import java.util.Locale

enum class OperationalStatus(val label: String) {
    NORMAL("Норма"),
    WARNING("Підвищене"),
    CRITICAL("Критичний")
}

data class GeoCoordinates(
    val latitude: Double,
    val longitude: Double
)

data class StationSummaryStats(
    val totalWells: Int,
    val activeWells: Int,
    val totalPowerKw: Double,
    val averageTemperatureC: Double,
    val averagePressureBar: Double,
    val criticalCount: Int
)

// Навчальні розрахунки параметрів свердловин і перевірка координат.
object GeothermalCalculator {

    const val WATER_SPECIFIC_HEAT_KJ = 4.186   // Питома теплоємність води, кДж/(кг·К)
    const val DEFAULT_REINJECTION_TEMP_C = 70.0 // Температура зворотного закачування, °C
    const val WARNING_TEMP_C = 210.0
    const val CRITICAL_TEMP_C = 235.0
    const val CRITICAL_PRESSURE_BAR = 30.0

    private val COORDS_REGEX = Regex(
        """^\s*\(?\s*(-?\d{1,2}(?:\.\d+)?)\s*[,;\s]\s*(-?\d{1,3}(?:\.\d+)?)\s*\)?\s*$"""
    )

    /**
     * Оцінює електричну потужність у кВт як добуток масової витрати,
     * питомої теплоємності води, невід'ємного перепаду температур і ККД.
     */
    fun calculateElectricalPowerKw(
        flowRateKgS: Double,
        wellTempC: Double,
        reinjectionTempC: Double = DEFAULT_REINJECTION_TEMP_C,
        efficiency: Double = 0.15
    ): Double {
        if (flowRateKgS <= 0.0 || efficiency <= 0.0) return 0.0
        val deltaT = (wellTempC - reinjectionTempC).coerceAtLeast(0.0)
        return (flowRateKgS * WATER_SPECIFIC_HEAT_KJ * deltaT * efficiency)
    }

    // Відношення поточної потужності до максимальної у відсотках.
    fun calculateUtilizationPercent(currentPowerKw: Double, maxPowerKw: Double): Double {
        if (maxPowerKw <= 0.0) return 0.0
        return ((currentPowerKw / maxPowerKw) * 100.0).coerceAtLeast(0.0)
    }

    // Від'ємний запас означає перевищення межі 235 °C.
    fun calculateThermalReserveC(wellTempC: Double): Double = CRITICAL_TEMP_C - wellTempC

    fun classifyStatus(
        temperatureC: Double,
        pressureBar: Double,
        currentPowerKw: Double,
        maxPowerKw: Double
    ): OperationalStatus {
        val utilization = calculateUtilizationPercent(currentPowerKw, maxPowerKw)
        return when {
            temperatureC > CRITICAL_TEMP_C || pressureBar > CRITICAL_PRESSURE_BAR || utilization > 92.0 ->
                OperationalStatus.CRITICAL
            temperatureC > WARNING_TEMP_C || pressureBar > 25.0 || utilization > 80.0 ->
                OperationalStatus.WARNING
            else -> OperationalStatus.NORMAL
        }
    }

    // Підсумок включає всі свердловини, а активні записи рахуємо окремо.
    fun calculateSummaryStats(
        wells: List<WellMetricsSnapshot>
    ): StationSummaryStats {
        if (wells.isEmpty()) {
            return StationSummaryStats(0, 0, 0.0, 0.0, 0.0, 0)
        }
        val activeCount = wells.count { it.isActive }
        val totalPower = wells.sumOf { it.currentPowerKw }
        val avgTemp = wells.map { it.temperatureC }.average()
        val avgPressure = wells.map { it.pressureBar }.average()
        val criticalCount = wells.count {
            classifyStatus(it.temperatureC, it.pressureBar, it.currentPowerKw, it.maxPowerKw) ==
                    OperationalStatus.CRITICAL
        }
        return StationSummaryStats(
            totalWells = wells.size,
            activeWells = activeCount,
            totalPowerKw = totalPower,
            averageTemperatureC = avgTemp,
            averagePressureBar = avgPressure,
            criticalCount = criticalCount
        )
    }

    // Розпізнає пару десяткових координат і перевіряє межі широти та довготи.
    fun parseCoordinates(raw: String): GeoCoordinates? {
        val match = COORDS_REGEX.matchEntire(raw) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lng = match.groupValues[2].toDoubleOrNull() ?: return null
        return if (lat in -90.0..90.0 && lng in -180.0..180.0) {
            GeoCoordinates(lat, lng)
        } else {
            null
        }
    }

    fun formatCoordinates(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.6f, %.6f", lat, lng)
}

data class WellMetricsSnapshot(
    val temperatureC: Double,
    val pressureBar: Double,
    val currentPowerKw: Double,
    val maxPowerKw: Double,
    val isActive: Boolean
)