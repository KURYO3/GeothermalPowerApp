package ua.kpi.geopower.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import ua.kpi.geopower.data.local.entity.DeletedWellEntity
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.IncidentLogEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity

@Dao
interface GeothermalDao {

    // Свердловини
    @Query("SELECT * FROM geothermal_wells ORDER BY name ASC")
    fun observeAllWells(): Flow<List<GeothermalWellEntity>>

    @Query("SELECT * FROM geothermal_wells ORDER BY name ASC")
    suspend fun getAllWellsOnce(): List<GeothermalWellEntity>

    @Query("SELECT * FROM geothermal_wells WHERE id = :wellId LIMIT 1")
    fun observeWellById(wellId: Int): Flow<GeothermalWellEntity?>

    @Query("SELECT * FROM geothermal_wells WHERE id = :wellId LIMIT 1")
    suspend fun getWellById(wellId: Int): GeothermalWellEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWell(well: GeothermalWellEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWells(wells: List<GeothermalWellEntity>)

    @Update
    suspend fun updateWell(well: GeothermalWellEntity)

    @Delete
    suspend fun deleteWell(well: GeothermalWellEntity)

    @Query("SELECT COUNT(*) FROM geothermal_wells")
    suspend fun countWells(): Int

    // Позначки видалення свердловин
    @Query("SELECT wellId FROM deleted_wells")
    suspend fun getDeletedWellIds(): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markWellDeleted(deleted: DeletedWellEntity)

    @Query("DELETE FROM deleted_wells WHERE wellId = :wellId")
    suspend fun unmarkWellDeleted(wellId: Int)

    @Transaction
    suspend fun deleteWellAndTrack(well: GeothermalWellEntity) {
        markWellDeleted(DeletedWellEntity(wellId = well.id))
        deleteWell(well)
    }

    // Заміри свердловин
    @Query("SELECT * FROM well_telemetry ORDER BY timestampMs ASC")
    fun observeAllTelemetry(): Flow<List<WellTelemetryEntity>>

    @Query("SELECT * FROM well_telemetry WHERE wellId = :wellId ORDER BY timestampMs DESC")
    fun observeTelemetryForWell(wellId: Int): Flow<List<WellTelemetryEntity>>

    @Query("SELECT * FROM well_telemetry WHERE wellId = :wellId ORDER BY timestampMs ASC")
    suspend fun getTelemetryForWellOnce(wellId: Int): List<WellTelemetryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTelemetry(record: WellTelemetryEntity): Long

    @Delete
    suspend fun deleteTelemetry(record: WellTelemetryEntity)

    @Query("SELECT AVG(temperatureC) FROM well_telemetry WHERE wellId = :wellId")
    suspend fun getAverageTemperature(wellId: Int): Double?

    @Query("SELECT AVG(powerKw) FROM well_telemetry WHERE wellId = :wellId")
    suspend fun getAveragePower(wellId: Int): Double?

    // Журнал інцидентів
    @Query("SELECT * FROM incident_logs ORDER BY timestampMs DESC LIMIT 50")
    fun observeIncidents(): Flow<List<IncidentLogEntity>>

    @Query("SELECT * FROM incident_logs WHERE notificationId = :notificationId LIMIT 1")
    suspend fun findIncidentByNotificationId(notificationId: Int): IncidentLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncident(incident: IncidentLogEntity): Long

    @Query("UPDATE incident_logs SET status = :status, timestampMs = :timestampMs WHERE notificationId = :notificationId")
    suspend fun updateIncidentStatus(notificationId: Int, status: String, timestampMs: Long)

    @Query("DELETE FROM incident_logs")
    suspend fun clearAllIncidents()

    @Transaction
    suspend fun upsertIncidentByNotificationId(incident: IncidentLogEntity) {
        val existing = findIncidentByNotificationId(incident.notificationId)
        if (existing != null) {
            updateIncidentStatus(incident.notificationId, incident.status, incident.timestampMs)
        } else {
            insertIncident(incident)
        }
    }
}