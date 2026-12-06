package ua.kpi.geopower

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import ua.kpi.geopower.data.local.SensorSettings
import ua.kpi.geopower.data.local.SessionPreferences
import ua.kpi.geopower.data.local.UserSession
import ua.kpi.geopower.data.local.dao.GeothermalDao
import ua.kpi.geopower.data.local.entity.DeletedWellEntity
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.IncidentLogEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity
import ua.kpi.geopower.data.remote.AuthRequestDto
import ua.kpi.geopower.data.remote.AuthResponseDto
import ua.kpi.geopower.data.remote.ErrorHandler
import ua.kpi.geopower.data.remote.ErrorLogger
import ua.kpi.geopower.data.remote.ForecastDto
import ua.kpi.geopower.data.remote.GeothermalApiService
import ua.kpi.geopower.data.remote.RetrofitClient
import ua.kpi.geopower.data.remote.RoleSwitchRequestDto
import ua.kpi.geopower.data.remote.WellDto
import ua.kpi.geopower.data.repository.GeothermalRepositoryImpl

class GeothermalRepositoryImplTest {

    @After
    fun tearDown() {
        RetrofitClient.simulateNetworkFailure = false
        RetrofitClient.simulateServer503 = false
    }

    private fun createEnv(): TestRepoEnv {
        val dao = InMemoryGeothermalDao()
        val prefs = InMemorySessionPreferences()
        val logger = InMemoryErrorLogger()
        val api = RetrofitClient.createApiService(prefs)
        val repo = GeothermalRepositoryImpl(dao, api, prefs, logger)
        return TestRepoEnv(dao, prefs, logger, api, repo)
    }

    @Test
    fun `login rejects invalid password with HTTP 401 and accepts valid credentials`() = runTest {
        val env = createEnv()

        val badResult = env.repo.login("admin_geotes", "WrongPass999", "Зміна №1")
        assertTrue(badResult.isFailure)
        assertTrue(badResult.exceptionOrNull()?.message.orEmpty().contains("401"))
        assertFalse(env.prefs.sessionFlow.first().isAuthenticated)

        val goodResult = env.repo.login("admin_geotes", "GeoPower2026", "Зміна №1")
        assertTrue(goodResult.isSuccess)
        assertTrue(env.prefs.sessionFlow.first().isAuthenticated)
        assertEquals("ADMIN", goodResult.getOrNull()?.role)
    }

    @Test
    fun `syncWells rejects missing or forged Bearer token with HTTP 401`() = runTest {
        val env = createEnv()

        // Без токена
        val noTokenRes = env.repo.syncWells()
        assertTrue(noTokenRes.isFailure)
        assertTrue(noTokenRes.exceptionOrNull()?.message.orEmpty().contains("401"))

        // Підроблений токен
        env.prefs.saveSession("gp_jwt.ADMIN.hacker.deadbeef00000000", "hacker", "ADMIN", "Зміна №1")
        val forgedRes = env.repo.syncWells()
        assertTrue(forgedRes.isFailure)
        assertTrue(forgedRes.exceptionOrNull()?.message.orEmpty().contains("401"))
    }

    @Test
    fun `operator role is denied write operations with HTTP 403 at both repo and API layers`() = runTest {
        val env = createEnv()
        val loginRes = env.repo.login("operator_1", "Operator2026", "Зміна №1")
        assertTrue(loginRes.isSuccess)
        assertTrue(env.repo.syncWells().isSuccess)

        val existing = env.dao.getAllWellsOnce().first()
        val saveRes = env.repo.saveWell(existing.copy(name = "Спроба зміни"))
        assertTrue(saveRes.isFailure)
        assertTrue(saveRes.exceptionOrNull()?.message.orEmpty().contains("403"))

        val delRes = env.repo.deleteWell(existing)
        assertTrue(delRes.isFailure)
        assertTrue(delRes.exceptionOrNull()?.message.orEmpty().contains("403"))

        // Окремо перевіряємо відмову HTTP 403 у демонстраційному API.
        var httpCode = 0
        try {
            env.api.deleteWell(existing.id)
        } catch (e: HttpException) {
            httpCode = e.code()
        }
        assertEquals(403, httpCode)
    }

    @Test
    fun `repeated syncWells calls never duplicate geothermal wells`() = runTest {
        val env = createEnv()
        assertTrue(env.repo.login("admin_geotes", "GeoPower2026", "Зміна №1").isSuccess)

        val firstCount = env.repo.syncWells().getOrThrow()
        val secondCount = env.repo.syncWells().getOrThrow()
        val thirdCount = env.repo.syncWells().getOrThrow()

        assertEquals(5, firstCount)
        assertEquals(5, secondCount)
        assertEquals(5, thirdCount)
        assertEquals(5, env.dao.getAllWellsOnce().map { it.id }.toSet().size)
    }

    @Test
    fun `deleted well does not reappear after syncWells even when API restarts`() = runTest {
        val env = createEnv()
        assertTrue(env.repo.login("admin_geotes", "GeoPower2026", "Зміна №1").isSuccess)
        env.repo.syncWells()

        val target = env.dao.getAllWellsOnce().first { it.id == 1 }
        assertTrue(env.repo.deleteWell(target).isSuccess)
        assertEquals(4, env.dao.countWells())
        assertTrue(1 in env.dao.getDeletedWellIds())

        // Новий демонстраційний API відновлює стартові записи, а локальні дані й сесія зберігаються.
        val freshApiAfterRestart = RetrofitClient.createApiService(env.prefs)
        val repoAfterRestart = GeothermalRepositoryImpl(env.dao, freshApiAfterRestart, env.prefs, env.logger)

        val syncedCount = repoAfterRestart.syncWells().getOrThrow()
        assertEquals(4, syncedCount)
        assertTrue(env.dao.getAllWellsOnce().none { it.id == 1 })
    }

    @Test
    fun `local user edits survive syncWells and are pushed to remote API`() = runTest {
        val env = createEnv()
        assertTrue(env.repo.login("admin_geotes", "GeoPower2026", "Зміна №1").isSuccess)
        env.repo.syncWells()

        // Правка без зв'язку лишається в Room із позначкою isLocallyModified.
        RetrofitClient.simulateNetworkFailure = true
        val well2 = env.dao.getAllWellsOnce().first { it.id == 2 }
        val edited = well2.copy(name = "Мукачівська Оновлена-2М", temperatureC = 224.0)
        assertTrue(env.repo.saveWell(edited).isSuccess)
        assertTrue(env.dao.getWellById(2)!!.isLocallyModified)

        // Після відновлення зв'язку API містить початкові значення.
        RetrofitClient.simulateNetworkFailure = false
        val freshApi = RetrofitClient.createApiService(env.prefs)
        val repoAfterReconnect = GeothermalRepositoryImpl(env.dao, freshApi, env.prefs, env.logger)

        assertTrue(repoAfterReconnect.syncWells().isSuccess)

        val persistedLocal = env.dao.getWellById(2)!!
        assertEquals("Мукачівська Оновлена-2М", persistedLocal.name)
        assertEquals(224.0, persistedLocal.temperatureC, 0.01)
        assertFalse(persistedLocal.isLocallyModified)

        // Перевіряємо, що демонстраційний API отримав локальну правку.
        val remoteUpdated = freshApi.getWells().first { it.id == 2 }
        assertEquals("Мукачівська Оновлена-2М", remoteUpdated.name)
    }

    @Test
    fun `syncWells reports remote failure gracefully while preserving Room cache`() = runTest {
        val env = createEnv()
        assertTrue(env.repo.login("admin_geotes", "GeoPower2026", "Зміна №1").isSuccess)
        assertEquals(5, env.repo.syncWells().getOrThrow())

        RetrofitClient.simulateServer503 = true
        val res = env.repo.syncWells()

        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message.orEmpty().contains("503"))
        assertTrue(res.exceptionOrNull()?.message.orEmpty().contains("локальний кеш"))
        assertEquals(5, env.dao.countWells())
        assertTrue(env.logger.readLogs().isNotEmpty())
    }

    @Test
    fun `syncWells rethrows CancellationException without logging it as network error`() = runTest {
        val dao = InMemoryGeothermalDao()
        val prefs = InMemorySessionPreferences()
        val logger = InMemoryErrorLogger()
        val cancellingApi = object : GeothermalApiService {
            override suspend fun login(request: AuthRequestDto): AuthResponseDto = throw CancellationException("cancelled")
            override suspend fun register(request: AuthRequestDto): AuthResponseDto = throw CancellationException("cancelled")
            override suspend fun switchDemoRole(request: RoleSwitchRequestDto): AuthResponseDto = throw CancellationException("cancelled")
            override suspend fun logout() = Unit
            override suspend fun getWells(): List<WellDto> = throw CancellationException("coroutine cancelled")
            override suspend fun createWell(well: WellDto): WellDto = well
            override suspend fun updateWell(wellId: Int, well: WellDto): WellDto = well
            override suspend fun deleteWell(wellId: Int) = Unit
            override suspend fun getForecasts(wellId: Int): List<ForecastDto> = emptyList()
        }
        val repo = GeothermalRepositoryImpl(dao, cancellingApi, prefs, logger)

        var cancellationCaught = false
        try {
            repo.syncWells()
        } catch (_: CancellationException) {
            cancellationCaught = true
        }

        assertTrue(cancellationCaught)
        assertTrue(logger.readLogs().isEmpty())
    }
}

private data class TestRepoEnv(
    val dao: InMemoryGeothermalDao,
    val prefs: InMemorySessionPreferences,
    val logger: InMemoryErrorLogger,
    val api: GeothermalApiService,
    val repo: GeothermalRepositoryImpl
)

private class InMemorySessionPreferences : SessionPreferences {
    private val _session = MutableStateFlow(UserSession())
    private val _settings = MutableStateFlow(SensorSettings())

    override val sessionFlow: Flow<UserSession> = _session
    override val sensorSettingsFlow: Flow<SensorSettings> = _settings

    override suspend fun saveSession(token: String, username: String, role: String, shift: String) {
        _session.value = UserSession(token, username, role, shift)
    }

    override suspend fun switchRole(newRole: String, newToken: String?) {
        _session.value = _session.value.copy(
            role = newRole,
            token = newToken ?: _session.value.token
        )
    }

    override suspend fun clearSession() {
        _session.value = UserSession()
    }

    override suspend fun updateSensorSettings(
        accelEnabled: Boolean?,
        gyroEnabled: Boolean?,
        vibrationThreshold: Float?,
        tempAlertsEnabled: Boolean?
    ) {
        _settings.value = _settings.value.copy(
            accelerometerEnabled = accelEnabled ?: _settings.value.accelerometerEnabled,
            gyroscopeEnabled = gyroEnabled ?: _settings.value.gyroscopeEnabled,
            vibrationThreshold = vibrationThreshold ?: _settings.value.vibrationThreshold,
            tempAlertsEnabled = tempAlertsEnabled ?: _settings.value.tempAlertsEnabled
        )
    }
}

private class InMemoryErrorLogger : ErrorLogger {
    private val logs = mutableListOf<String>()

    override fun handleException(throwable: Throwable): String {
        val msg = ErrorHandler.formatThrowable(throwable)
        logs.add(msg)
        return msg
    }

    override fun logError(message: String) {
        logs.add(message)
    }

    override fun readLogs(): List<String> = logs.toList()
    override fun clearLogs() = logs.clear()
}

private class InMemoryGeothermalDao : GeothermalDao {
    private val wellsFlow = MutableStateFlow<List<GeothermalWellEntity>>(emptyList())
    private val deletedIds = mutableSetOf<Int>()
    private val telemetryFlow = MutableStateFlow<List<WellTelemetryEntity>>(emptyList())
    private val incidentsFlow = MutableStateFlow<List<IncidentLogEntity>>(emptyList())
    private var wellSeq = 100
    private var telemetrySeq = 1
    private var incidentSeq = 1

    override fun observeAllWells(): Flow<List<GeothermalWellEntity>> = wellsFlow
    override suspend fun getAllWellsOnce(): List<GeothermalWellEntity> = wellsFlow.value
    override fun observeWellById(wellId: Int): Flow<GeothermalWellEntity?> =
        wellsFlow.map { list -> list.find { it.id == wellId } }
    override suspend fun getWellById(wellId: Int): GeothermalWellEntity? =
        wellsFlow.value.find { it.id == wellId }

    override suspend fun insertWell(well: GeothermalWellEntity): Long {
        val assignedId = if (well.id == 0) ++wellSeq else well.id
        val entity = well.copy(id = assignedId)
        wellsFlow.value = wellsFlow.value.filterNot { it.id == assignedId } + entity
        return assignedId.toLong()
    }

    override suspend fun insertWells(wells: List<GeothermalWellEntity>) {
        wells.forEach { insertWell(it) }
    }

    override suspend fun updateWell(well: GeothermalWellEntity) {
        wellsFlow.value = wellsFlow.value.map { if (it.id == well.id) well else it }
    }

    override suspend fun deleteWell(well: GeothermalWellEntity) {
        wellsFlow.value = wellsFlow.value.filterNot { it.id == well.id }
        telemetryFlow.value = telemetryFlow.value.filterNot { it.wellId == well.id }
    }

    override suspend fun countWells(): Int = wellsFlow.value.size

    override suspend fun getDeletedWellIds(): List<Int> = deletedIds.toList()
    override suspend fun markWellDeleted(deleted: DeletedWellEntity) { deletedIds.add(deleted.wellId) }
    override suspend fun unmarkWellDeleted(wellId: Int) { deletedIds.remove(wellId) }
    override suspend fun deleteWellAndTrack(well: GeothermalWellEntity) {
        markWellDeleted(DeletedWellEntity(well.id))
        deleteWell(well)
    }

    override fun observeAllTelemetry(): Flow<List<WellTelemetryEntity>> = telemetryFlow
    override fun observeTelemetryForWell(wellId: Int): Flow<List<WellTelemetryEntity>> =
        telemetryFlow.map { list -> list.filter { it.wellId == wellId }.sortedByDescending { it.timestampMs } }
    override suspend fun getTelemetryForWellOnce(wellId: Int): List<WellTelemetryEntity> =
        telemetryFlow.value.filter { it.wellId == wellId }.sortedBy { it.timestampMs }

    override suspend fun insertTelemetry(record: WellTelemetryEntity): Long {
        val assigned = if (record.id == 0) telemetrySeq++ else record.id
        telemetryFlow.value = telemetryFlow.value + record.copy(id = assigned)
        return assigned.toLong()
    }

    override suspend fun deleteTelemetry(record: WellTelemetryEntity) {
        telemetryFlow.value = telemetryFlow.value.filterNot { it.id == record.id }
    }

    override suspend fun getAverageTemperature(wellId: Int): Double? {
        val items = telemetryFlow.value.filter { it.wellId == wellId }
        return if (items.isEmpty()) null else items.map { it.temperatureC }.average()
    }

    override suspend fun getAveragePower(wellId: Int): Double? {
        val items = telemetryFlow.value.filter { it.wellId == wellId }
        return if (items.isEmpty()) null else items.map { it.powerKw }.average()
    }

    override fun observeIncidents(): Flow<List<IncidentLogEntity>> = incidentsFlow
    override suspend fun findIncidentByNotificationId(notificationId: Int): IncidentLogEntity? =
        incidentsFlow.value.find { it.notificationId == notificationId }

    override suspend fun insertIncident(incident: IncidentLogEntity): Long {
        val assigned = if (incident.id == 0) incidentSeq++ else incident.id
        incidentsFlow.value = listOf(incident.copy(id = assigned)) + incidentsFlow.value
        return assigned.toLong()
    }

    override suspend fun updateIncidentStatus(notificationId: Int, status: String, timestampMs: Long) {
        incidentsFlow.value = incidentsFlow.value.map {
            if (it.notificationId == notificationId) it.copy(status = status, timestampMs = timestampMs) else it
        }
    }

    override suspend fun clearAllIncidents() {
        incidentsFlow.value = emptyList()
    }

    override suspend fun upsertIncidentByNotificationId(incident: IncidentLogEntity) {
        val existing = findIncidentByNotificationId(incident.notificationId)
        if (existing != null) {
            updateIncidentStatus(incident.notificationId, incident.status, incident.timestampMs)
        } else {
            insertIncident(incident)
        }
    }
}