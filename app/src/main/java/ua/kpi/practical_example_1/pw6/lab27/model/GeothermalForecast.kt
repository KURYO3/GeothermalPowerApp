package ua.kpi.practical_example_1.pw6.lab27.model

import androidx.annotation.Keep

// Прогноз потужності станції. @Keep зберігає модель, якщо оптимізацію ввімкнено.
@Keep
data class GeothermalForecast(
    val timeSlot: String,
    val powerKw: Int,
    val temperatureC: Double,
    val pressureBar: Double
)

// Запис прогнозу в історії.
@Keep
data class HistoricalForecastEntry(
    val dateTime: String,
    val wellName: String,
    val powerKw: Int,
    val temperatureC: Double
)