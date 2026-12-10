package ua.kpi.practical_example_1.pw6.lab22.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.GsonBuilder
import com.google.gson.JsonSyntaxException
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.kpi.practical_example_1.pw6.lab22.model.GeothermalRecord
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DataFormat { CSV, JSON }
enum class SortOption(val label: String) {
    DATE("За датою"),
    POWER("За потужністю"),
    TEMP("За температурою")
}

data class FilterEvaluation(
    val records: List<GeothermalRecord>,
    val errorMessage: String? = null
)

data class FilesUiState(
    val activeFormat: DataFormat = DataFormat.CSV,
    val records: List<GeothermalRecord> = emptyList(),
    val startDate: String = "",
    val endDate: String = "",
    val statusFilter: String = "Всі",
    val sortOption: SortOption = SortOption.DATE,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

// Читає й записує CSV та JSON у внутрішньому сховищі у фоновому потоці.
// Перемикання формату скасовує попереднє завантаження.
class GeothermalFilesViewModel(application: Application) : AndroidViewModel(application) {

    private val csvFile = File(application.filesDir, "geothermal_data.csv")
    private val jsonFile = File(application.filesDir, "geothermal_data.json")
    private val gson = GsonBuilder().setPrettyPrinting().create()

    private val _uiState = MutableStateFlow(FilesUiState())
    val uiState: StateFlow<FilesUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadRecords(DataFormat.CSV)
    }

    fun setFormat(format: DataFormat) {
        if (_uiState.value.activeFormat == format) return
        loadJob?.cancel()
        _uiState.update {
            it.copy(
                activeFormat = format,
                records = emptyList(),
                statusMessage = null,
                errorMessage = null
            )
        }
        loadRecords(format)
    }

    fun setStartDate(date: String) = _uiState.update { it.copy(startDate = date) }
    fun setEndDate(date: String) = _uiState.update { it.copy(endDate = date) }
    fun setStatusFilter(status: String) = _uiState.update { it.copy(statusFilter = status) }
    fun setSortOption(option: SortOption) = _uiState.update { it.copy(sortOption = option) }

    // Перевіряє написання yyyy-MM-dd і календарну коректність дати.
    private fun parseStrictDate(raw: String): Date? {
        val text = raw.trim()
        if (!DATE_REGEX.matches(text)) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val parsed = sdf.parse(text) ?: return null
            if (sdf.format(parsed) == text) parsed else null
        } catch (_: Exception) {
            null
        }
    }

    fun saveRecord(
        date: String,
        wellName: String,
        powerText: String,
        tempText: String,
        status: String
    ) {
        val cleanDate = date.trim()
        val cleanWell = wellName.trim().replace(",", " ")
        val power = powerText.trim().replace(",", ".").toDoubleOrNull()
        val temp = tempText.trim().replace(",", ".").toDoubleOrNull()
        val cleanStatus = status.trim().ifBlank { "Активна" }

        if (parseStrictDate(cleanDate) == null) {
            _uiState.update {
                it.copy(errorMessage = "Некоректна дата. Введіть реальну дату у строгому форматі yyyy-MM-dd")
            }
            return
        }
        if (cleanWell.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Вкажіть назву геотермальної свердловини") }
            return
        }
        if (power == null || !power.isFinite() || power < 0.0) {
            _uiState.update {
                it.copy(errorMessage = "Потужність має бути скінченним невід'ємним числом (без NaN/Infinity)")
            }
            return
        }
        if (temp == null || !temp.isFinite() || temp < 0.0) {
            _uiState.update {
                it.copy(errorMessage = "Температура має бути скінченним невід'ємним числом (без NaN/Infinity)")
            }
            return
        }

        val newRecord = GeothermalRecord(cleanDate, cleanWell, power, temp, cleanStatus)
        val targetFormat = _uiState.value.activeFormat

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    when (targetFormat) {
                        DataFormat.CSV -> appendToCsv(newRecord)
                        DataFormat.JSON -> appendToJson(newRecord)
                    }
                }
                if (_uiState.value.activeFormat == targetFormat) {
                    _uiState.update {
                        it.copy(
                            statusMessage = "Запис збережено у ${if (targetFormat == DataFormat.CSV) csvFile.name else jsonFile.name}",
                            errorMessage = null
                        )
                    }
                    loadRecords(targetFormat)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Помилка запису файла: ${e.localizedMessage}") }
            }
        }
    }

    fun loadRecords(format: DataFormat = _uiState.value.activeFormat) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    when (format) {
                        DataFormat.CSV -> readCsv()
                        DataFormat.JSON -> readJson()
                    }
                }
                // Захист від перезапису стану, якщо користувач уже перемкнув формат
                if (_uiState.value.activeFormat != format) return@launch
                _uiState.update {
                    it.copy(
                        records = loaded,
                        statusMessage = "Завантажено ${loaded.size} запис(ів) із ${format.name}",
                        errorMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: JsonSyntaxException) {
                if (_uiState.value.activeFormat == format) {
                    _uiState.update { it.copy(errorMessage = "Пошкоджена структура JSON-файла") }
                }
            } catch (e: Exception) {
                if (_uiState.value.activeFormat == format) {
                    _uiState.update { it.copy(errorMessage = "Помилка читання ${format.name}: ${e.localizedMessage}") }
                }
            }
        }
    }

    fun seedSampleData() {
        val samples = listOf(
            GeothermalRecord("2026-11-01", "Берегівська Св-1", 1840.0, 178.5, "Активна"),
            GeothermalRecord("2026-11-03", "Берегівська Св-1", 2150.0, 192.0, "Активна"),
            GeothermalRecord("2026-11-05", "Мукачівська Св-2", 1420.0, 165.0, "Обслуговування"),
            GeothermalRecord("2026-11-07", "Берегівська Св-1", 2480.0, 208.4, "Активна"),
            GeothermalRecord("2026-11-09", "Ужгородська Св-3", 980.0, 148.0, "Помилка"),
            GeothermalRecord("2026-11-11", "Берегівська Св-1", 2310.0, 199.2, "Активна")
        )

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val csvContent = buildString {
                        appendLine("date,wellName,powerKw,temperatureC,status")
                        samples.forEach { r ->
                            appendLine(
                                String.format(
                                    Locale.US,
                                    "%s,%s,%.1f,%.1f,%s",
                                    r.date, r.wellName, r.powerKw, r.temperatureC, r.status
                                )
                            )
                        }
                    }
                    csvFile.writeText(csvContent)
                    jsonFile.writeText(gson.toJson(samples))
                }
                _uiState.update {
                    it.copy(
                        statusMessage = "Згенеровано 6 тестових записів у CSV та JSON",
                        errorMessage = null
                    )
                }
                loadRecords(_uiState.value.activeFormat)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "Помилка створення демо-даних: ${e.localizedMessage}") }
            }
        }
    }

    fun deleteActiveFile() {
        val targetFormat = _uiState.value.activeFormat
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val target = if (targetFormat == DataFormat.CSV) csvFile else jsonFile
                when {
                    !target.exists() -> "NOT_FOUND"
                    target.delete() -> "DELETED"
                    else -> "FAILED"
                }
            }
            if (_uiState.value.activeFormat != targetFormat) return@launch
            when (result) {
                "DELETED" -> _uiState.update {
                    it.copy(
                        records = emptyList(),
                        statusMessage = "Файл ${targetFormat.name} успішно видалено",
                        errorMessage = null
                    )
                }
                "NOT_FOUND" -> _uiState.update {
                    it.copy(
                        records = emptyList(),
                        statusMessage = null,
                        errorMessage = "Файл ${targetFormat.name} ще не створено"
                    )
                }
                else -> _uiState.update {
                    it.copy(
                        statusMessage = null,
                        errorMessage = "Не вдалося видалити файл ${targetFormat.name}"
                    )
                }
            }
        }
    }

    // Перевіряє дати та їх порядок перед фільтрацією й сортуванням записів.
    fun evaluateFilters(state: FilesUiState): FilterEvaluation {
        val startRaw = state.startDate.trim()
        val endRaw = state.endDate.trim()

        val startDateObj = if (startRaw.isNotEmpty()) {
            parseStrictDate(startRaw) ?: return FilterEvaluation(
                records = emptyList(),
                errorMessage = "Некоректна дата «Від». Очікується формат yyyy-MM-dd"
            )
        } else null

        val endDateObj = if (endRaw.isNotEmpty()) {
            parseStrictDate(endRaw) ?: return FilterEvaluation(
                records = emptyList(),
                errorMessage = "Некоректна дата «До». Очікується формат yyyy-MM-dd"
            )
        } else null

        if (startDateObj != null && endDateObj != null && startDateObj.after(endDateObj)) {
            return FilterEvaluation(
                records = emptyList(),
                errorMessage = "Початкова дата не може бути пізнішою за кінцеву"
            )
        }

        val filtered = state.records.filter { rec ->
            val recDate = parseStrictDate(rec.date) ?: return@filter false
            val afterStart = startDateObj?.let { !recDate.before(it) } ?: true
            val beforeEnd = endDateObj?.let { !recDate.after(it) } ?: true
            val statusMatches = state.statusFilter == "Всі" ||
                    rec.status.equals(state.statusFilter, ignoreCase = true)
            afterStart && beforeEnd && statusMatches
        }

        val sorted = when (state.sortOption) {
            SortOption.DATE -> filtered.sortedBy { it.date }
            SortOption.POWER -> filtered.sortedByDescending { it.powerKw }
            SortOption.TEMP -> filtered.sortedByDescending { it.temperatureC }
        }
        return FilterEvaluation(records = sorted, errorMessage = null)
    }

    private fun appendToCsv(record: GeothermalRecord) {
        if (!csvFile.exists()) {
            csvFile.writeText("date,wellName,powerKw,temperatureC,status\n")
        }
        val line = String.format(
            Locale.US,
            "%s,%s,%.1f,%.1f,%s\n",
            record.date, record.wellName, record.powerKw, record.temperatureC, record.status
        )
        csvFile.appendText(line)
    }

    private fun readCsv(): List<GeothermalRecord> {
        if (!csvFile.exists()) return emptyList()
        val result = mutableListOf<GeothermalRecord>()
        csvFile.bufferedReader().useLines { lines ->
            lines.forEach { rawLine ->
                val line = rawLine.trim()
                if (line.isBlank() || line.startsWith("date,")) return@forEach
                val parts = line.split(",")
                if (parts.size >= 5) {
                    val date = parts[0].trim()
                    val power = parts[2].trim().toDoubleOrNull()
                    val temp = parts[3].trim().toDoubleOrNull()
                    if (parseStrictDate(date) != null &&
                        power != null && power.isFinite() &&
                        temp != null && temp.isFinite()
                    ) {
                        result.add(
                            GeothermalRecord(
                                date = date,
                                wellName = parts[1].trim(),
                                powerKw = power,
                                temperatureC = temp,
                                status = parts[4].trim()
                            )
                        )
                    }
                }
            }
        }
        return result
    }

    private fun appendToJson(record: GeothermalRecord) {
        val current = readJson().toMutableList()
        current.add(record)
        jsonFile.writeText(gson.toJson(current))
    }

    private fun readJson(): List<GeothermalRecord> {
        if (!jsonFile.exists()) return emptyList()
        val text = jsonFile.readText()
        if (text.isBlank()) return emptyList()
        val type = object : TypeToken<List<GeothermalRecord>>() {}.type
        val parsed = gson.fromJson<List<GeothermalRecord>>(text, type) ?: emptyList()
        return parsed.filter {
            parseStrictDate(it.date) != null && it.powerKw.isFinite() && it.temperatureC.isFinite()
        }
    }

    companion object {
        private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    }
}