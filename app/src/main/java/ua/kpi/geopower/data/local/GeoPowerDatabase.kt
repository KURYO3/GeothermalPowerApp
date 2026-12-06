package ua.kpi.geopower.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import ua.kpi.geopower.data.local.dao.GeothermalDao
import ua.kpi.geopower.data.local.entity.DeletedWellEntity
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.IncidentLogEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity

@Database(
    entities = [
        GeothermalWellEntity::class,
        DeletedWellEntity::class,
        WellTelemetryEntity::class,
        IncidentLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class GeoPowerDatabase : RoomDatabase() {
    abstract fun geothermalDao(): GeothermalDao

    companion object {
        @Volatile
        private var INSTANCE: GeoPowerDatabase? = null

        fun getInstance(context: Context): GeoPowerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GeoPowerDatabase::class.java,
                    "geopower_monitor.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}