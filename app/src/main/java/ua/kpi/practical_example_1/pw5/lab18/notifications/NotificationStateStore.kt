package ua.kpi.practical_example_1.pw5.lab18.notifications

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AlertStatus(val label: String) {
    SCHEDULED("Заплановано"),
    ACTIVE("Активне"),
    CONFIRMED("Підтверджено"),
    SNOOZED("Відкладено на 10 с")
}

// Запис журналу локальних сповіщень
data class GeothermalAlertRecord(
    val id: Int,
    val category: String,
    val title: String,
    val message: String,
    val status: AlertStatus,
    val timestamp: String
)

// StateFlow синхронізує журнал у пам'яті між екраном, Worker і BroadcastReceiver
object NotificationStateStore {

    private val _alerts = MutableStateFlow<List<GeothermalAlertRecord>>(emptyList())
    val alerts: StateFlow<List<GeothermalAlertRecord>> = _alerts.asStateFlow()

    private fun nowTime(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    // Додає або замінює запис за ідентифікатором сповіщення
    fun upsertAlert(
        id: Int,
        category: String,
        title: String,
        message: String,
        status: AlertStatus
    ) {
        _alerts.update { current ->
            val exists = current.any { it.id == id }
            if (exists) {
                current.map { item ->
                    if (item.id == id) {
                        item.copy(
                            title = title,
                            message = message,
                            status = status,
                            timestamp = nowTime()
                        )
                    } else {
                        item
                    }
                }
            } else {
                listOf(
                    GeothermalAlertRecord(
                        id = id,
                        category = category,
                        title = title,
                        message = message,
                        status = status,
                        timestamp = nowTime()
                    )
                ) + current
            }
        }
    }

    fun updateStatus(id: Int, newStatus: AlertStatus) {
        _alerts.update { current ->
            current.map { item ->
                if (item.id == id) item.copy(status = newStatus, timestamp = nowTime())
                else item
            }
        }
    }

    fun clearAll() {
        _alerts.value = emptyList()
    }
}