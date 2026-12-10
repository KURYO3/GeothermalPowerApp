package ua.kpi.practical_example_1.pw6.lab25

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.practical_example_1.pw6.lab25.data.GeothermalForecastCalculator
import ua.kpi.practical_example_1.pw6.lab25.data.GeothermalTelemetrySource

private class MockTelemetrySource(
    private val factor: Double = 1.0,
    private val shouldFail: Boolean = false
) : GeothermalTelemetrySource {
    override suspend fun fetchCalibrationFactor(): Double {
        if (shouldFail) throw IllegalStateException("Датчик калібрування недоступний")
        return factor
    }

    override fun getDefaultTemperatureC(): Double = 200.0
    override fun getDefaultFlowRateKgS(): Double = 25.0
    override fun getDefaultEfficiencyPercent(): Double = 20.0
}

class GeothermalCalculatorUnitTest {

    private val calculator = GeothermalForecastCalculator(MockTelemetrySource())

    @Test
    fun calculatePowerKw_nominalValues_returnsExpectedResult() {
        val result = calculator.calculatePowerKw(200.0, 25.0, 20.0)
        assertEquals(2720.90, result, 0.01)
    }

    @Test
    fun calculatePowerKw_temperatureAtAndBelowReinjection_returnsZero() {
        assertEquals(0.0, calculator.calculatePowerKw(70.0, 30.0, 18.0), 0.001)
        assertEquals(0.0, calculator.calculatePowerKw(65.0, 30.0, 18.0), 0.001)
        assertTrue(calculator.calculatePowerKw(70.1, 30.0, 18.0) > 0.0)
    }

    @Test
    fun calculatePowerKw_negativeOrNonFiniteInputs_returnsZero() {
        assertEquals(0.0, calculator.calculatePowerKw(190.0, -5.0, 15.0), 0.001)
        assertEquals(0.0, calculator.calculatePowerKw(Double.NaN, 20.0, 15.0), 0.001)
        assertEquals(0.0, calculator.calculatePowerKw(190.0, Double.POSITIVE_INFINITY, 15.0), 0.001)
        assertEquals(0.0, calculator.calculatePowerKw(190.0, 20.0, Double.NEGATIVE_INFINITY), 0.001)
        assertEquals(0.0, calculator.calculatePowerKw(190.0, 20.0, 15.0, Double.NaN), 0.001)
    }

    @Test
    fun calculatePowerKw_efficiencyBoundaries_handledCorrectly() {
        assertEquals(0.0, calculator.calculatePowerKw(170.0, 10.0, 0.0), 0.001)
        val exact100 = calculator.calculatePowerKw(170.0, 10.0, 100.0)
        val over100 = calculator.calculatePowerKw(170.0, 10.0, 150.0)
        assertEquals(exact100, over100, 0.001)
    }

    @Test
    fun evaluateWellStatus_coversAllStatesAndBoundaries() {
        // Критичний перегрів (T >= 240)
        val (critAtBound, critSafe) = calculator.evaluateWellStatus(240.0, 3100.0)
        assertEquals("Критичний перегрів", critAtBound)
        assertFalse(critSafe)

        // Підвищена температура (215 <= T < 240)
        val (elevatedAtMin, elevatedSafe1) = calculator.evaluateWellStatus(215.0, 2200.0)
        assertEquals("Підвищена температура", elevatedAtMin)
        assertTrue(elevatedSafe1)
        val (elevatedAtMax, elevatedSafe2) = calculator.evaluateWellStatus(239.9, 2500.0)
        assertEquals("Підвищена температура", elevatedAtMax)
        assertTrue(elevatedSafe2)

        // Генерація відсутня (P <= 0)
        val (zeroStatus, zeroSafe) = calculator.evaluateWellStatus(150.0, 0.0)
        assertEquals("Генерація відсутня", zeroStatus)
        assertFalse(zeroSafe)

        // Знижений режим (0 < P < 500)
        val (lowStatus, lowSafe) = calculator.evaluateWellStatus(160.0, 499.99)
        assertEquals("Знижений режим", lowStatus)
        assertTrue(lowSafe)

        // Штатний режим (P >= 500, T < 215)
        val (normalAtBound, normalSafe) = calculator.evaluateWellStatus(190.0, 500.0)
        assertEquals("Штатний режим", normalAtBound)
        assertTrue(normalSafe)

        // Нескінченність і NaN у вхідних даних
        val (nanStatus, nanSafe) = calculator.evaluateWellStatus(Double.NaN, 1200.0)
        assertEquals("Некоректні дані", nanStatus)
        assertFalse(nanSafe)
    }

    @Test
    fun validateInput_rejectsNegativeNonNumericNaNAndInfinity() {
        assertNull(calculator.validateInput("", "Температура"))
        assertNull(calculator.validateInput("185.5", "Температура"))
        assertNotNull(calculator.validateInput("-10", "Температура"))
        assertNotNull(calculator.validateInput("abc", "Витрата"))
        assertNotNull(calculator.validateInput("NaN", "Температура"))
        assertNotNull(calculator.validateInput("Infinity", "Витрата"))
        assertNotNull(calculator.validateInput("-Infinity", "ККД"))
    }

    @Test
    fun calculateForecastAsync_emptyFields_usesMockDefaultValuesAndCalibration() = runBlocking {
        val customCalc = GeothermalForecastCalculator(MockTelemetrySource(factor = 1.1))
        val outcome = customCalc.calculateForecastAsync("", "", "")

        assertTrue(outcome.isSuccess)
        val data = outcome.getOrThrow()
        assertEquals(2992.99, data.powerKw, 0.01)
        assertEquals("Штатний режим", data.status)
    }

    @Test
    fun calculateForecastAsync_nonFiniteInputOrCalibration_returnsFailureWithoutCrash() = runBlocking {
        assertTrue(calculator.calculateForecastAsync("NaN", "20", "15").isFailure)
        assertTrue(calculator.calculateForecastAsync("180", "Infinity", "15").isFailure)
        assertTrue(calculator.calculateForecastAsync("180", "20", "-Infinity").isFailure)

        val badCalibCalc = GeothermalForecastCalculator(MockTelemetrySource(factor = Double.POSITIVE_INFINITY))
        assertTrue(badCalibCalc.calculateForecastAsync("180", "20", "15").isFailure)
    }

    @Test
    fun calculateForecastAsync_whenTelemetrySourceFails_returnsFailure() = runBlocking {
        val failingCalc = GeothermalForecastCalculator(MockTelemetrySource(shouldFail = true))
        val outcome = failingCalc.calculateForecastAsync("190", "25", "18")

        assertTrue(outcome.isFailure)
        assertEquals("Датчик калібрування недоступний", outcome.exceptionOrNull()?.message)
    }
}