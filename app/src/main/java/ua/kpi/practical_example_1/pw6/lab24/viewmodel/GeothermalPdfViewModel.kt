package ua.kpi.practical_example_1.pw6.lab24.viewmodel

import android.app.Application
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.kpi.practical_example_1.pw6.lab24.model.GeneratedReportInfo
import ua.kpi.practical_example_1.pw6.lab24.model.ReportRequestConfig
import ua.kpi.practical_example_1.pw6.lab24.pdf.GeothermalPdfGenerator
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PdfUiState(
    val reports: List<GeneratedReportInfo> = emptyList(),
    val isGenerating: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

// Перевіряє параметри, створює PDF у фоновому потоці та зберігає його у внутрішньому сховищі.
class GeothermalPdfViewModel(application: Application) : AndroidViewModel(application) {

    private val reportsDir = File(application.filesDir, "geothermal_reports").apply { mkdirs() }
    private val generator = GeothermalPdfGenerator()

    private val _uiState = MutableStateFlow(PdfUiState())
    val uiState: StateFlow<PdfUiState> = _uiState.asStateFlow()

    init {
        refreshReportsList()
    }

    // Усі поля обов'язкові для формування звіту.
    fun generatePdfFromInputs(
        stationName: String,
        operatorName: String,
        pointsInput: String,
        maxPowerInput: String,
        minTempInput: String,
        exportToDownloads: Boolean
    ) {
        val cleanStation = stationName.trim()
        val cleanOperator = operatorName.trim()
        val points = pointsInput.trim().toIntOrNull()
        val maxPower = maxPowerInput.trim().toIntOrNull()
        val minTemp = minTempInput.trim().toIntOrNull()

        when {
            cleanStation.isBlank() -> {
                _uiState.update { it.copy(errorMessage = "Вкажіть назву об'єкта", statusMessage = null) }
                return
            }
            cleanOperator.isBlank() -> {
                _uiState.update { it.copy(errorMessage = "Вкажіть відповідального оператора", statusMessage = null) }
                return
            }
            points == null || points !in 4..18 -> {
                _uiState.update { it.copy(errorMessage = "Кількість точок має бути цілим числом від 4 до 18", statusMessage = null) }
                return
            }
            maxPower == null || maxPower !in 100..50000 -> {
                _uiState.update { it.copy(errorMessage = "Максимальна потужність має бути цілим числом від 100 до 50000 кВт", statusMessage = null) }
                return
            }
            minTemp == null || minTemp !in 80..220 -> {
                _uiState.update { it.copy(errorMessage = "Мінімальна температура має бути цілим числом від 80 до 220 °C", statusMessage = null) }
                return
            }
        }

        val config = ReportRequestConfig(
            stationName = cleanStation,
            operatorName = cleanOperator,
            pointsCount = points,
            maxPowerKw = maxPower,
            minTempC = minTemp,
            exportToDownloads = exportToDownloads
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, errorMessage = null, statusMessage = null) }
            try {
                val created = withContext(Dispatchers.IO) {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val fileName = "Geothermal_Report_$stamp.pdf"
                    val internalFile = File(reportsDir, fileName)

                    generator.generateReport(config, internalFile)

                    val exported = if (config.exportToDownloads) {
                        copyToPublicDownloads(internalFile, fileName)
                    } else false

                    GeneratedReportInfo(
                        fileName = fileName,
                        filePath = internalFile.absolutePath,
                        sizeKb = (internalFile.length() / 1024L).coerceAtLeast(1L),
                        createdAtMs = internalFile.lastModified(),
                        exportedToDownloads = exported
                    )
                }

                refreshReportsList()

                val exportWarning = if (config.exportToDownloads && !created.exportedToDownloads) {
                    "PDF збережено у внутрішньому сховищі, але експорт у Downloads не вдався (потрібен Android 10+ або доступ до MediaStore)."
                } else null

                val successText = if (created.exportedToDownloads) {
                    "PDF-звіт «${created.fileName}» (${created.sizeKb} КБ) збережено у сховищі та скопійовано у Downloads"
                } else {
                    "PDF-звіт «${created.fileName}» (${created.sizeKb} КБ) збережено у внутрішньому сховищі"
                }

                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        statusMessage = successText,
                        errorMessage = exportWarning
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isGenerating = false, errorMessage = "Помилка генерації PDF: ${e.localizedMessage}")
                }
            }
        }
    }

    fun deleteReport(report: GeneratedReportInfo) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                File(report.filePath).delete()
            }
            refreshReportsList()
            if (deleted) {
                _uiState.update { it.copy(statusMessage = "Звіт «${report.fileName}» видалено", errorMessage = null) }
            } else {
                _uiState.update { it.copy(errorMessage = "Не вдалося видалити звіт «${report.fileName}»") }
            }
        }
    }

    private fun refreshReportsList() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                reportsDir.listFiles { f -> f.isFile && f.name.endsWith(".pdf", true) }
                    ?.sortedByDescending { it.lastModified() }
                    ?.map { file ->
                        GeneratedReportInfo(
                            fileName = file.name,
                            filePath = file.absolutePath,
                            sizeKb = (file.length() / 1024L).coerceAtLeast(1L),
                            createdAtMs = file.lastModified(),
                            exportedToDownloads = false
                        )
                    } ?: emptyList()
            }
            _uiState.update { it.copy(reports = list) }
        }
    }

    private fun copyToPublicDownloads(sourceFile: File, fileName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val resolver = getApplication<Application>().contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            } ?: return false
            true
        }.getOrDefault(false)
    }
}