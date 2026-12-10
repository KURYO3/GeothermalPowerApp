package ua.kpi.practical_example_1.pw6.lab27.viewmodel

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.kpi.practical_example_1.pw6.lab27.model.GeothermalForecast
import ua.kpi.practical_example_1.pw6.lab27.model.HistoricalForecastEntry
import java.io.File
import java.util.Locale
import kotlin.random.Random

data class ReleaseBuildInfo(
    val applicationId: String,
    val versionName: String,
    val versionCode: Long,
    val isDemoFlavor: Boolean
)

data class ReleaseUiState(
    val buildInfo: ReleaseBuildInfo,
    val todayForecast: List<GeothermalForecast> = emptyList(),
    val history: List<HistoricalForecastEntry> = emptyList(),
    val exportMessage: String? = null
)

// Зберігає прогноз та історію в StateFlow і враховує варіант збірки під час експорту.
class GeothermalReleaseViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        ReleaseUiState(
            buildInfo = resolveBuildInfo(application),
            todayForecast = generateTodayForecast(),
            history = generateHistory()
        )
    )
    val uiState: StateFlow<ReleaseUiState> = _uiState.asStateFlow()

    fun refreshForecast() {
        _uiState.update {
            it.copy(
                todayForecast = generateTodayForecast(),
                exportMessage = "Прогноз потужності оновлено"
            )
        }
    }

    // Зберігає CSV у внутрішньому сховищі. Demo експортує прогноз на сьогодні, Full додає історію.
    fun exportForecastToCsv() {
        val state = _uiState.value
        val filesDir = getApplication<Application>().filesDir

        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = if (state.buildInfo.isDemoFlavor) {
                        "geopower_demo_export.csv"
                    } else {
                        "geopower_full_export.csv"
                    }
                    val file = File(filesDir, fileName)
                    val csv = buildString {
                        appendLine("slot,power_kw,temp_c,pressure_bar")
                        state.todayForecast.forEach { f ->
                            appendLine(
                                String.format(
                                    Locale.US,
                                    "%s,%d,%.1f,%.1f",
                                    f.timeSlot, f.powerKw, f.temperatureC, f.pressureBar
                                )
                            )
                        }
                        if (!state.buildInfo.isDemoFlavor) {
                            appendLine()
                            appendLine("date_time,well_name,power_kw,temp_c")
                            state.history.forEach { h ->
                                appendLine(
                                    String.format(
                                        Locale.US,
                                        "%s,%s,%d,%.1f",
                                        h.dateTime, h.wellName, h.powerKw, h.temperatureC
                                    )
                                )
                            }
                        }
                    }
                    file.writeText(csv)
                    "CSV збережено: ${file.name} (${(file.length() / 1024L).coerceAtLeast(1L)} КБ)"
                }.getOrElse { e ->
                    "Помилка експорту: ${e.localizedMessage}"
                }
            }
            _uiState.update { it.copy(exportMessage = message) }
        }
    }

    private fun resolveBuildInfo(app: Application): ReleaseBuildInfo {
        val pkgName = app.packageName
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.packageManager.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                app.packageManager.getPackageInfo(pkgName, 0)
            }
        }.getOrNull()

        val verCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode ?: 1L
        } else {
            @Suppress("DEPRECATION")
            pkgInfo?.versionCode?.toLong() ?: 1L
        }

        return ReleaseBuildInfo(
            applicationId = pkgName,
            versionName = pkgInfo?.versionName ?: "1.0",
            versionCode = verCode,
            isDemoFlavor = pkgName.endsWith(".demo")
        )
    }

    private fun generateTodayForecast(): List<GeothermalForecast> {
        val slots = listOf("06:00", "08:00", "10:00", "12:00", "14:00", "16:00", "18:00")
        return slots.map { slot ->
            val power = Random.nextInt(1650, 2650)
            val temp = 180.0 + Random.nextInt(0, 38) + Random.nextInt(0, 10) / 10.0
            val pressure = 16.0 + Random.nextInt(0, 90) / 10.0
            GeothermalForecast(slot, power, temp, pressure)
        }
    }

    private fun generateHistory(): List<HistoricalForecastEntry> = listOf(
        HistoricalForecastEntry("09.12 18:00", "Берегівська Св-1", 2340, 202.4),
        HistoricalForecastEntry("09.12 12:00", "Берегівська Св-1", 2180, 196.8),
        HistoricalForecastEntry("08.12 18:00", "Мукачівська Св-2", 1890, 184.5),
        HistoricalForecastEntry("08.12 12:00", "Берегівська Св-1", 2420, 207.1),
        HistoricalForecastEntry("07.12 18:00", "Ужгородська Св-3", 1740, 179.0),
        HistoricalForecastEntry("07.12 12:00", "Мукачівська Св-2", 2050, 191.3),
        HistoricalForecastEntry("06.12 18:00", "Берегівська Св-1", 2510, 211.6),
        HistoricalForecastEntry("06.12 12:00", "Ужгородська Св-3", 1960, 188.2)
    )
}