package ua.kpi.geopower.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.domain.WellMetricsSnapshot

// Паспортні й поточні параметри свердловини.
@Entity(tableName = "geothermal_wells")
data class GeothermalWellEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val stationType: String,         // Тип геотермальної установки
    val location: String,            // Адреса або пара координат
    val temperatureC: Double,        // Температура теплоносія, °C
    val pressureBar: Double,         // Тиск пари у гирлі, бар
    val flowRateKgS: Double,         // Масова витрата флюїду, кг/с
    val currentPowerKw: Double,      // Поточна електрична потужність, кВт
    val maxPowerKw: Double,          // Паспортна максимальна потужність, кВт
    val serviceStatus: String,       // "Активна" або "На ремонті"
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isLocallyModified: Boolean = false
) {
    val utilizationPercent: Double
        get() = GeothermalCalculator.calculateUtilizationPercent(currentPowerKw, maxPowerKw)

    val operationalStatus: OperationalStatus
        get() = GeothermalCalculator.classifyStatus(
            temperatureC = temperatureC,
            pressureBar = pressureBar,
            currentPowerKw = currentPowerKw,
            maxPowerKw = maxPowerKw
        )

    fun toMetricsSnapshot(): WellMetricsSnapshot = WellMetricsSnapshot(
        temperatureC = temperatureC,
        pressureBar = pressureBar,
        currentPowerKw = currentPowerKw,
        maxPowerKw = maxPowerKw,
        isActive = serviceStatus == "Активна"
    )
}

// Позначки видалення запобігають відновленню записів під час синхронізації.
@Entity(tableName = "deleted_wells")
data class DeletedWellEntity(
    @PrimaryKey
    val wellId: Int,
    val deletedAtMs: Long = System.currentTimeMillis()
)

// При видаленні свердловини Room каскадно видаляє її заміри.
@Entity(
    tableName = "well_telemetry",
    foreignKeys = [
        ForeignKey(
            entity = GeothermalWellEntity::class,
            parentColumns = ["id"],
            childColumns = ["wellId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("wellId")]
)
data class WellTelemetryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val wellId: Int,
    val temperatureC: Double,
    val pressureBar: Double,
    val flowRateKgS: Double,
    val powerKw: Double,
    val timestampMs: Long = System.currentTimeMillis()
)

// Запис журналу сповіщень і дій оператора.
@Entity(tableName = "incident_logs")
data class IncidentLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val notificationId: Int,
    val category: String,
    val title: String,
    val message: String,
    val status: String,              // Стан сповіщення в журналі
    val timestampMs: Long = System.currentTimeMillis()
)