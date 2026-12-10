package ua.kpi.practical_example_1.pw6.lab24.model

// Параметри багатосторінкового PDF-звіту.
data class ReportRequestConfig(
    val stationName: String,
    val operatorName: String,
    val pointsCount: Int,
    val maxPowerKw: Int,
    val minTempC: Int,
    val exportToDownloads: Boolean
)

// Точка модельованих даних для таблиці й графіків.
data class ReportMeasurementPoint(
    val timeLabel: String,
    val powerKw: Double,
    val temperatureC: Double,
    val pressureBar: Double,
    val status: String
)

// Відомості про PDF-звіт у внутрішньому сховищі.
data class GeneratedReportInfo(
    val fileName: String,
    val filePath: String,
    val sizeKb: Long,
    val createdAtMs: Long,
    val exportedToDownloads: Boolean
)