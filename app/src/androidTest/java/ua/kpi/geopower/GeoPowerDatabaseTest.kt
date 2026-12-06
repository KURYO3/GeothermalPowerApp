package ua.kpi.geopower

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import ua.kpi.geopower.data.local.GeoPowerDatabase
import ua.kpi.geopower.data.local.dao.GeothermalDao
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity

@RunWith(AndroidJUnit4::class)
class GeoPowerDatabaseTest {

    private lateinit var database: GeoPowerDatabase
    private lateinit var dao: GeothermalDao

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, GeoPowerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.geothermalDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndReadWell_persistsAllGeothermalFields() = runBlocking {
        val well = GeothermalWellEntity(
            name = "Берегівська Тестова-1",
            stationType = "Геотермальна",
            location = "48.206000, 22.644000",
            temperatureC = 198.5,
            pressureBar = 19.2,
            flowRateKgS = 25.0,
            currentPowerKw = 2017.0,
            maxPowerKw = 2600.0,
            serviceStatus = "Активна",
            isLocallyModified = true
        )

        val generatedId = dao.insertWell(well).toInt()
        val loaded = dao.getWellById(generatedId)

        assertNotNull(loaded)
        assertEquals("Берегівська Тестова-1", loaded!!.name)
        assertEquals(198.5, loaded.temperatureC, 0.01)
        assertTrue(loaded.isLocallyModified)
    }

    @Test
    fun updateWell_modifiesStoredRecordInRoom() = runBlocking {
        val id = dao.insertWell(sampleWell("Свердловина А")).toInt()
        val inserted = dao.getWellById(id)!!

        dao.updateWell(inserted.copy(name = "Свердловина А-Модерн", temperatureC = 229.0))
        val updated = dao.getWellById(id)!!

        assertEquals("Свердловина А-Модерн", updated.name)
        assertEquals(229.0, updated.temperatureC, 0.01)
    }

    @Test
    fun deleteWellAndTrack_removesWellAndPersistsTombstone() = runBlocking {
        val id = dao.insertWell(sampleWell("Свердловина Б")).toInt()
        val inserted = dao.getWellById(id)!!

        dao.deleteWellAndTrack(inserted)

        assertNull(dao.getWellById(id))
        assertEquals(0, dao.countWells())
        assertTrue(id in dao.getDeletedWellIds())
    }

    @Test
    fun deleteWell_cascadesDeletionToRelatedTelemetryReadings() = runBlocking {
        val wellId = dao.insertWell(sampleWell("Свердловина Каскад")).toInt()
        val inserted = dao.getWellById(wellId)!!

        dao.insertTelemetry(
            WellTelemetryEntity(wellId = wellId, temperatureC = 190.0, pressureBar = 18.0, flowRateKgS = 24.0, powerKw = 1850.0)
        )
        dao.insertTelemetry(
            WellTelemetryEntity(wellId = wellId, temperatureC = 205.0, pressureBar = 20.0, flowRateKgS = 26.0, powerKw = 2150.0)
        )
        assertEquals(2, dao.getTelemetryForWellOnce(wellId).size)

        // Каскадне видалення прибирає заміри разом зі свердловиною.
        dao.deleteWell(inserted)

        assertTrue(dao.getTelemetryForWellOnce(wellId).isEmpty())
        assertTrue(dao.observeAllTelemetry().first().isEmpty())
    }

    @Test
    fun insertTelemetry_retrievesHistoryAndComputesSqlAverages() = runBlocking {
        val wellId = dao.insertWell(sampleWell("Свердловина Історія")).toInt()
        val baseTime = 1_700_000_000_000L

        dao.insertTelemetry(
            WellTelemetryEntity(wellId = wellId, temperatureC = 180.0, pressureBar = 16.0, flowRateKgS = 20.0, powerKw = 1500.0, timestampMs = baseTime)
        )
        dao.insertTelemetry(
            WellTelemetryEntity(wellId = wellId, temperatureC = 220.0, pressureBar = 22.0, flowRateKgS = 28.0, powerKw = 2500.0, timestampMs = baseTime + 60_000L)
        )

        val historyAsc = dao.getTelemetryForWellOnce(wellId)
        assertEquals(2, historyAsc.size)
        assertEquals(1500.0, historyAsc.first().powerKw, 0.01)
        assertEquals(2500.0, historyAsc.last().powerKw, 0.01)

        val avgTemp = dao.getAverageTemperature(wellId)
        val avgPower = dao.getAveragePower(wellId)
        assertEquals(200.0, avgTemp!!, 0.01)
        assertEquals(2000.0, avgPower!!, 0.01)
    }

    private fun sampleWell(name: String) = GeothermalWellEntity(
        name = name,
        stationType = "Бінарна ГЕОТЕС",
        location = "48.441000, 22.718000",
        temperatureC = 205.0,
        pressureBar = 20.0,
        flowRateKgS = 25.0,
        currentPowerKw = 2119.0,
        maxPowerKw = 2800.0,
        serviceStatus = "Активна"
    )
}