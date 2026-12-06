package ua.kpi.geopower

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.domain.WellMetricsSnapshot

class GeothermalCalculatorTest {

    @Test
    fun `calculateElectricalPowerKw computes nominal geothermal output correctly`() {
        // P = 25.0 * 4.186 * (205.0 - 70.0) * 0.15 = 2119.1625 кВт
        val power = GeothermalCalculator.calculateElectricalPowerKw(
            flowRateKgS = 25.0,
            wellTempC = 205.0,
            reinjectionTempC = 70.0,
            efficiency = 0.15
        )
        assertEquals(2119.16, power, 0.05)
    }

    @Test
    fun `calculateElectricalPowerKw returns zero for non-positive flow or temperature drop`() {
        val zeroFlow = GeothermalCalculator.calculateElectricalPowerKw(0.0, 200.0)
        val negativeFlow = GeothermalCalculator.calculateElectricalPowerKw(-5.0, 200.0)
        val coldWell = GeothermalCalculator.calculateElectricalPowerKw(20.0, 65.0, reinjectionTempC = 70.0)

        assertEquals(0.0, zeroFlow, 0.001)
        assertEquals(0.0, negativeFlow, 0.001)
        assertEquals(0.0, coldWell, 0.001)
    }

    @Test
    fun `calculateUtilizationPercent handles zero maxPower safely`() {
        assertEquals(80.0, GeothermalCalculator.calculateUtilizationPercent(2000.0, 2500.0), 0.01)
        assertEquals(0.0, GeothermalCalculator.calculateUtilizationPercent(1500.0, 0.0), 0.001)
        assertEquals(0.0, GeothermalCalculator.calculateUtilizationPercent(-100.0, 2000.0), 0.001)
    }

    @Test
    fun `calculateThermalReserveC detects positive reserve and overheating`() {
        assertEquals(35.0, GeothermalCalculator.calculateThermalReserveC(200.0), 0.01)
        assertEquals(-6.0, GeothermalCalculator.calculateThermalReserveC(241.0), 0.01)
    }

    @Test
    fun `classifyStatus separates NORMAL, WARNING and CRITICAL thresholds`() {
        val normal = GeothermalCalculator.classifyStatus(
            temperatureC = 190.0,
            pressureBar = 18.0,
            currentPowerKw = 1800.0,
            maxPowerKw = 2500.0
        )
        val warningByTemp = GeothermalCalculator.classifyStatus(
            temperatureC = 218.0,
            pressureBar = 20.0,
            currentPowerKw = 1800.0,
            maxPowerKw = 2500.0
        )
        val criticalByTemp = GeothermalCalculator.classifyStatus(
            temperatureC = 240.0,
            pressureBar = 22.0,
            currentPowerKw = 1900.0,
            maxPowerKw = 2500.0
        )
        val criticalByPressure = GeothermalCalculator.classifyStatus(
            temperatureC = 195.0,
            pressureBar = 31.5,
            currentPowerKw = 1700.0,
            maxPowerKw = 2500.0
        )

        assertEquals(OperationalStatus.NORMAL, normal)
        assertEquals(OperationalStatus.WARNING, warningByTemp)
        assertEquals(OperationalStatus.CRITICAL, criticalByTemp)
        assertEquals(OperationalStatus.CRITICAL, criticalByPressure)
    }

    @Test
    fun `calculateSummaryStats aggregates station metrics and handles empty list`() {
        val emptyStats = GeothermalCalculator.calculateSummaryStats(emptyList())
        assertEquals(0, emptyStats.totalWells)
        assertEquals(0.0, emptyStats.totalPowerKw, 0.001)

        val snapshots = listOf(
            WellMetricsSnapshot(190.0, 18.0, 2000.0, 2500.0, isActive = true),
            WellMetricsSnapshot(240.0, 31.0, 3200.0, 3400.0, isActive = true),
            WellMetricsSnapshot(170.0, 14.0, 1000.0, 2000.0, isActive = false)
        )
        val stats = GeothermalCalculator.calculateSummaryStats(snapshots)

        assertEquals(3, stats.totalWells)
        assertEquals(2, stats.activeWells)
        assertEquals(6200.0, stats.totalPowerKw, 0.01)
        assertEquals(200.0, stats.averageTemperatureC, 0.01)
        assertEquals(21.0, stats.averagePressureBar, 0.01)
        assertEquals(1, stats.criticalCount)
    }

    @Test
    fun `parseCoordinates validates GPS formats and geographic bounds`() {
        val valid = GeothermalCalculator.parseCoordinates("48.206000, 22.644000")
        assertNotNull(valid)
        assertEquals(48.206, valid!!.latitude, 0.0001)
        assertEquals(22.644, valid.longitude, 0.0001)

        val validParentheses = GeothermalCalculator.parseCoordinates("(50.4498; 30.4596)")
        assertNotNull(validParentheses)

        assertNull(GeothermalCalculator.parseCoordinates("Закарпатська обл., м. Берегово"))
        assertNull(GeothermalCalculator.parseCoordinates("95.0, 200.0"))
    }
}