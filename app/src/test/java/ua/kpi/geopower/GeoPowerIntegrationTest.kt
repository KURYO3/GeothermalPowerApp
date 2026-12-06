package ua.kpi.geopower

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ua.kpi.geopower.data.local.SensorSettings
import ua.kpi.geopower.data.local.UserSession
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.IncidentLogEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity
import ua.kpi.geopower.data.remote.ForecastDto
import ua.kpi.geopower.data.repository.GeothermalRepository
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.viewmodel.AnalyticsInterval
import ua.kpi.geopower.viewmodel.AnalyticsMode
import ua.kpi.geopower.viewmodel.AnalyticsViewModel
import ua.kpi.geopower.viewmodel.AuthViewModel
import ua.kpi.geopower.viewmodel.WellSortField
import ua.kpi.geopower.viewmodel.WellsViewModel

@OptIn(ExperimentalCoroutinesApi::class)
class GeoPowerIntegrationTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `authViewModel rejects invalid credentials before calling repository`() = runTest(testDispatcher) {
        val repo = FakeGeothermalRepository()
        val vm = AuthViewModel(repo)

        vm.authenticate(username = "ab", password = "Password123", shift = "Зміна №1", isRegistration = false)
        assertNotNull(vm.uiState.value.errorMessage)
        assertEquals(0, repo.loginCalls)

        vm.authenticate(username = "operator", password = "123", shift = "Зміна №1", isRegistration = false)
        assertNotNull(vm.uiState.value.errorMessage)
        assertEquals(0, repo.loginCalls)
    }

    @Test
    fun `authViewModel logs in, switches role and logs out cleanly`() = runTest(testDispatcher) {
        val repo = FakeGeothermalRepository()
        val vm = AuthViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.session.collect {}
        }

        vm.authenticate(username = "admin_geotes", password = "GeoPower2026", shift = "Зміна №2", isRegistration = false)
        advanceUntilIdle()

        assertTrue(vm.session.value.isAuthenticated)
        assertTrue(vm.session.value.isAdmin)
        assertEquals("Зміна №2", vm.session.value.shiftNumber)

        vm.toggleRole(vm.session.value.role)
        advanceUntilIdle()
        assertFalse(vm.session.value.isAdmin)

        vm.logout()
        advanceUntilIdle()
        assertFalse(vm.session.value.isAuthenticated)
    }

    @Test
    fun `wellsViewModel filters by query, status, type and sorts descending`() = runTest(testDispatcher) {
        val repo = FakeGeothermalRepository(initialWells = sampleWells())
        val vm = WellsViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        vm.onQueryChange("Берегів")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.wells.size)
        assertEquals("Берегівська ГЕОТЕС-1", vm.uiState.value.wells.first().name)

        vm.resetFilters()
        vm.onStatusFilterChange(OperationalStatus.CRITICAL)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.wells.size)
        assertEquals("Ужгородська Св-3", vm.uiState.value.wells.first().name)

        vm.resetFilters()
        vm.onSortFieldChange(WellSortField.TEMPERATURE)
        vm.toggleSortDirection()
        advanceUntilIdle()
        assertEquals("Ужгородська Св-3", vm.uiState.value.wells.first().name)
        assertEquals("Берегівська ГЕОТЕС-1", vm.uiState.value.wells.last().name)
    }

    @Test
    fun `wellsViewModel keeps cached Room data when SCADA sync fails`() = runTest(testDispatcher) {
        val repo = FakeGeothermalRepository(
            initialWells = sampleWells(),
            failNextSync = true
        )
        val vm = WellsViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        assertEquals(3, vm.uiState.value.wells.size)
        assertTrue(vm.uiState.value.bannerMessage.orEmpty().contains("локальний кеш"))
    }

    @Test
    fun `wellsViewModel saves and deletes geothermal well reactively`() = runTest(testDispatcher) {
        val repo = FakeGeothermalRepository(initialWells = sampleWells())
        val vm = WellsViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        val newWell = GeothermalWellEntity(
            id = 0,
            name = "Тернопільська Св-9",
            stationType = "Бінарна ГЕОТЕС",
            location = "49.553500, 25.594800",
            temperatureC = 188.0,
            pressureBar = 17.0,
            flowRateKgS = 21.0,
            currentPowerKw = 1556.0,
            maxPowerKw = 2200.0,
            serviceStatus = "Активна"
        )
        vm.saveWell(newWell)
        advanceUntilIdle()
        assertEquals(4, vm.uiState.value.totalCount)

        val saved = vm.uiState.value.wells.first { it.name == "Тернопільська Св-9" }
        vm.deleteWell(saved)
        advanceUntilIdle()
        assertEquals(3, vm.uiState.value.totalCount)
    }

    @Test
    fun `wellsViewModel validates telemetry inputs and handles db failure`() = runTest(testDispatcher) {
        val repo = FakeGeothermalRepository(initialWells = sampleWells())
        val vm = WellsViewModel(repo)

        // Перевіряємо порожні поля й температуру поза допустимим діапазоном.
        vm.addTelemetryReading(wellId = 1, temperatureC = null, pressureBar = 18.0, flowRateKgS = 20.0)
        assertNotNull(vm.detailsExtra.value.errorMessage)
        assertNull(vm.detailsExtra.value.message)

        vm.addTelemetryReading(wellId = 1, temperatureC = 55.0, pressureBar = 18.0, flowRateKgS = 20.0)
        assertTrue(vm.detailsExtra.value.errorMessage.orEmpty().contains("71..350"))

        // При збої запису ViewModel повертає помилку.
        repo.failNextTelemetryInsert = true
        var savedCallbackCalled = false
        vm.addTelemetryReading(wellId = 1, temperatureC = 200.0, pressureBar = 20.0, flowRateKgS = 25.0) {
            savedCallbackCalled = true
        }
        advanceUntilIdle()
        assertFalse(savedCallbackCalled)
        assertNull(vm.detailsExtra.value.message)
        assertTrue(vm.detailsExtra.value.errorMessage.orEmpty().contains("Помилка запису"))

        vm.addTelemetryReading(wellId = 1, temperatureC = 200.0, pressureBar = 20.0, flowRateKgS = 25.0) {
            savedCallbackCalled = true
        }
        advanceUntilIdle()
        assertTrue(savedCallbackCalled)
        assertNull(vm.detailsExtra.value.errorMessage)
        assertTrue(vm.detailsExtra.value.message.orEmpty().contains("успішно збережено"))
    }

    @Test
    fun `analyticsViewModel aggregates Room telemetry by well and handles empty state`() = runTest(testDispatcher) {
        val now = System.currentTimeMillis()
        val repo = FakeGeothermalRepository(
            initialWells = sampleWells(),
            initialTelemetry = listOf(
                WellTelemetryEntity(1, wellId = 1, temperatureC = 190.0, pressureBar = 18.0, flowRateKgS = 25.0, powerKw = 1800.0, timestampMs = now - 3_600_000L),
                WellTelemetryEntity(2, wellId = 1, temperatureC = 200.0, pressureBar = 19.0, flowRateKgS = 26.0, powerKw = 2200.0, timestampMs = now),
                WellTelemetryEntity(3, wellId = 2, temperatureC = 220.0, pressureBar = 26.0, flowRateKgS = 28.0, powerKw = 2800.0, timestampMs = now)
            )
        )
        val vm = AnalyticsViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        // Усі свердловини: 3 заміри (1800, 2200, 2800)
        assertEquals(AnalyticsMode.ROOM_HISTORY, vm.uiState.value.mode)
        assertEquals(3, vm.uiState.value.recordCount)
        assertEquals(1800f, vm.uiState.value.minKw, 0.1f)
        assertEquals(2800f, vm.uiState.value.peakKw, 0.1f)

        // Для свердловини № 1 середнє двох замірів становить 2000 кВт.
        vm.selectWell(1)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.recordCount)
        assertEquals(2000f, vm.uiState.value.averageKw, 0.1f)

        // Для свердловини № 3 замірів немає.
        vm.selectWell(3)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.hasData)
        assertEquals(0, vm.uiState.value.recordCount)
    }

    @Test
    fun `analyticsViewModel switches to demo mode and refreshes dataset version`() = runTest(testDispatcher) {
        val repo = FakeGeothermalRepository(initialWells = sampleWells())
        val vm = AnalyticsViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }

        vm.selectMode(AnalyticsMode.DEMO_FORECAST)
        advanceUntilIdle()
        assertEquals(24, vm.uiState.value.points.size)

        val v1 = vm.uiState.value.dataVersion
        vm.selectInterval(AnalyticsInterval.DAYS)
        advanceUntilIdle()
        assertEquals(7, vm.uiState.value.points.size)
        assertTrue(vm.uiState.value.dataVersion != v1)

        val vBeforeRefresh = vm.uiState.value.dataVersion
        vm.refreshDataset()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.dataVersion != vBeforeRefresh)
    }

    private fun sampleWells() = listOf(
        GeothermalWellEntity(
            id = 1,
            name = "Берегівська ГЕОТЕС-1",
            stationType = "Геотермальна",
            location = "48.206000, 22.644000",
            temperatureC = 192.0,
            pressureBar = 18.4,
            flowRateKgS = 26.0,
            currentPowerKw = 1990.0,
            maxPowerKw = 2500.0,
            serviceStatus = "Активна"
        ),
        GeothermalWellEntity(
            id = 2,
            name = "Мукачівська Бінарна-2",
            stationType = "Бінарна ГЕОТЕС",
            location = "48.441000, 22.718000",
            temperatureC = 218.5,
            pressureBar = 26.2,
            flowRateKgS = 28.5,
            currentPowerKw = 2658.0,
            maxPowerKw = 3100.0,
            serviceStatus = "Активна"
        ),
        GeothermalWellEntity(
            id = 3,
            name = "Ужгородська Св-3",
            stationType = "Парогідротермальна",
            location = "48.620800, 22.287900",
            temperatureC = 241.0,
            pressureBar = 31.4,
            flowRateKgS = 31.0,
            currentPowerKw = 3328.0,
            maxPowerKw = 3500.0,
            serviceStatus = "Активна"
        )
    )
}

private class FakeGeothermalRepository(
    initialWells: List<GeothermalWellEntity> = emptyList(),
    initialTelemetry: List<WellTelemetryEntity> = emptyList(),
    private var failNextSync: Boolean = false
) : GeothermalRepository {

    private val _session = MutableStateFlow(UserSession())
    private val _sensorSettings = MutableStateFlow(SensorSettings())
    private val _wells = MutableStateFlow(initialWells)
    private val _telemetry = MutableStateFlow(initialTelemetry)
    private val _incidents = MutableStateFlow<List<IncidentLogEntity>>(emptyList())
    private val logs = mutableListOf<String>()

    var loginCalls: Int = 0
        private set
    var failNextTelemetryInsert: Boolean = false

    override val sessionFlow: Flow<UserSession> = _session
    override val sensorSettingsFlow: Flow<SensorSettings> = _sensorSettings

    override fun observeWells(): Flow<List<GeothermalWellEntity>> = _wells
    override fun observeWell(wellId: Int): Flow<GeothermalWellEntity?> =
        _wells.map { list -> list.find { it.id == wellId } }
    override fun observeAllTelemetry(): Flow<List<WellTelemetryEntity>> = _telemetry
    override fun observeTelemetry(wellId: Int): Flow<List<WellTelemetryEntity>> =
        _telemetry.map { list -> list.filter { it.wellId == wellId } }
    override fun observeIncidents(): Flow<List<IncidentLogEntity>> = _incidents

    override suspend fun login(username: String, password: String, shift: String): Result<UserSession> {
        loginCalls++
        val role = if (username.contains("admin", ignoreCase = true)) "ADMIN" else "OPERATOR"
        val s = UserSession(token = "test_jwt_$username", username = username, role = role, shiftNumber = shift)
        _session.value = s
        return Result.success(s)
    }

    override suspend fun register(username: String, password: String, shift: String): Result<UserSession> =
        login(username, password, shift)

    override suspend fun switchRole(newRole: String): Result<String> {
        _session.value = _session.value.copy(role = newRole)
        return Result.success(newRole)
    }

    override suspend fun logout() {
        _session.value = UserSession()
    }

    override suspend fun syncWells(): Result<Int> {
        if (failNextSync) {
            failNextSync = false
            return Result.failure(Exception("Мережевий збій (відображено локальний кеш Room)"))
        }
        return Result.success(_wells.value.size)
    }

    override suspend fun saveWell(well: GeothermalWellEntity): Result<Unit> {
        val current = _wells.value.toMutableList()
        if (well.id == 0) {
            val nextId = (current.maxOfOrNull { it.id } ?: 0) + 1
            current.add(well.copy(id = nextId))
        } else {
            val idx = current.indexOfFirst { it.id == well.id }
            if (idx >= 0) current[idx] = well else current.add(well)
        }
        _wells.value = current
        return Result.success(Unit)
    }

    override suspend fun deleteWell(well: GeothermalWellEntity): Result<Unit> {
        _wells.value = _wells.value.filterNot { it.id == well.id }
        return Result.success(Unit)
    }

    override suspend fun addTelemetry(record: WellTelemetryEntity): Result<Unit> {
        if (failNextTelemetryInsert) {
            failNextTelemetryInsert = false
            return Result.failure(Exception("Помилка запису в локальну БД"))
        }
        _telemetry.value = _telemetry.value + record
        return Result.success(Unit)
    }

    override suspend fun deleteTelemetry(record: WellTelemetryEntity) {
        _telemetry.value = _telemetry.value.filterNot { it.id == record.id }
    }

    override suspend fun getWellAverages(wellId: Int): Pair<Double?, Double?> {
        val list = _telemetry.value.filter { it.wellId == wellId }
        if (list.isEmpty()) return null to null
        return list.map { it.temperatureC }.average() to list.map { it.powerKw }.average()
    }

    override suspend fun getForecasts(wellId: Int): Result<List<ForecastDto>> = Result.success(emptyList())

    override suspend fun upsertIncident(incident: IncidentLogEntity) {
        _incidents.value = listOf(incident) + _incidents.value.filterNot { it.notificationId == incident.notificationId }
    }

    override suspend fun updateIncidentStatus(notificationId: Int, status: String) {
        _incidents.value = _incidents.value.map {
            if (it.notificationId == notificationId) it.copy(status = status) else it
        }
    }

    override suspend fun clearIncidents() {
        _incidents.value = emptyList()
    }

    override suspend fun updateSensorSettings(
        accelEnabled: Boolean?,
        gyroEnabled: Boolean?,
        vibrationThreshold: Float?,
        tempAlertsEnabled: Boolean?
    ) {
        _sensorSettings.value = _sensorSettings.value.copy(
            accelerometerEnabled = accelEnabled ?: _sensorSettings.value.accelerometerEnabled,
            gyroscopeEnabled = gyroEnabled ?: _sensorSettings.value.gyroscopeEnabled,
            vibrationThreshold = vibrationThreshold ?: _sensorSettings.value.vibrationThreshold,
            tempAlertsEnabled = tempAlertsEnabled ?: _sensorSettings.value.tempAlertsEnabled
        )
    }

    override fun readErrorLogs(): List<String> = logs.toList()
    override fun clearErrorLogs() = logs.clear()
    override fun logDiagnosticError(message: String) {
        logs.add(message)
    }
}