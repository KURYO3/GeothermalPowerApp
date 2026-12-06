package ua.kpi.geopower

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ua.kpi.geopower.data.local.AppThemeMode
import ua.kpi.geopower.data.local.SensorSettings
import ua.kpi.geopower.data.local.UserSession
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.IncidentLogEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity
import ua.kpi.geopower.data.remote.ForecastDto
import ua.kpi.geopower.data.repository.GeothermalRepository
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.ui.components.GeothermalCalculatorDialog
import ua.kpi.geopower.ui.components.StatusBadge
import ua.kpi.geopower.ui.screens.AuthScreen
import ua.kpi.geopower.ui.screens.WellsScreen
import ua.kpi.geopower.ui.theme.GeoPowerTheme
import ua.kpi.geopower.viewmodel.AuthViewModel
import ua.kpi.geopower.viewmodel.WellsViewModel

@RunWith(AndroidJUnit4::class)
class GeoPowerUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun authScreen_switchesToRegistrationAndValidatesShortLogin() {
        val authVm = AuthViewModel(UiFakeGeothermalRepository())

        composeTestRule.setContent {
            GeoPowerTheme(themeMode = AppThemeMode.LIGHT) {
                AuthScreen(authViewModel = authVm)
            }
        }

        // Перевіряємо перехід від входу до реєстрації.
        composeTestRule.onNodeWithText("Вхід на зміну").assertIsDisplayed()
        composeTestRule.onNodeWithText("Немає облікового запису? Зареєструватися").performClick()
        composeTestRule.onNodeWithText("Реєстрація").assertIsDisplayed()

        // Короткий логін має показати повідомлення про помилку.
        composeTestRule.onNodeWithText("admin_geotes").performTextClearance()
        composeTestRule.onNodeWithText("Логін").performTextInput("ab")
        composeTestRule.onNodeWithText("Зареєструватися").performClick()

        composeTestRule
            .onNodeWithText("Логін має містити щонайменше 3 символи")
            .assertIsDisplayed()
    }

    @Test
    fun wellsScreen_filtersVisibleCardsBySearchQuery() {
        val wellsVm = WellsViewModel(UiFakeGeothermalRepository())

        composeTestRule.setContent {
            GeoPowerTheme(themeMode = AppThemeMode.LIGHT) {
                WellsScreen(
                    wellsViewModel = wellsVm,
                    isAdmin = true,
                    onAddWellClick = {},
                    onOpenDetails = {},
                    onShowOnMap = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Берегівська ГЕОТЕС-1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ужгородська Св-3").assertIsDisplayed()

        composeTestRule.onNode(hasSetTextAction()).performTextInput("Ужгород")

        composeTestRule.onNodeWithText("Ужгородська Св-3").assertIsDisplayed()
        composeTestRule.onNodeWithText("Берегівська ГЕОТЕС-1").assertDoesNotExist()
    }

    @Test
    fun calculatorDialog_displaysCalculatedPowerAndThermalReserve() {
        val expectedKw = GeothermalCalculator.calculateElectricalPowerKw(25.0, 205.0, 70.0, 0.15)
        val expectedText = "Потужність: ${"%.1f".format(expectedKw)} кВт (${"%.2f".format(expectedKw / 1000.0)} МВт)"

        composeTestRule.setContent {
            GeoPowerTheme(themeMode = AppThemeMode.LIGHT) {
                GeothermalCalculatorDialog(onDismiss = {})
            }
        }

        composeTestRule.onNodeWithText("Калькулятор свердловини").assertIsDisplayed()
        composeTestRule.onNodeWithText(expectedText).assertIsDisplayed()
    }

    @Test
    fun statusBadge_rendersCriticalLabel() {
        composeTestRule.setContent {
            GeoPowerTheme(themeMode = AppThemeMode.DARK) {
                StatusBadge(status = OperationalStatus.CRITICAL)
            }
        }

        composeTestRule.onNodeWithText("Критичний").assertIsDisplayed()
    }
}

private class UiFakeGeothermalRepository : GeothermalRepository {
    private val _session = MutableStateFlow(UserSession())
    private val _settings = MutableStateFlow(SensorSettings())
    private val _wells = MutableStateFlow(
        listOf(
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
    )

    override val sessionFlow: Flow<UserSession> = _session
    override val sensorSettingsFlow: Flow<SensorSettings> = _settings
    override fun observeWells(): Flow<List<GeothermalWellEntity>> = _wells
    override fun observeWell(wellId: Int): Flow<GeothermalWellEntity?> =
        _wells.map { list -> list.find { it.id == wellId } }
    override fun observeAllTelemetry(): Flow<List<WellTelemetryEntity>> = MutableStateFlow(emptyList())
    override fun observeTelemetry(wellId: Int): Flow<List<WellTelemetryEntity>> = MutableStateFlow(emptyList())
    override fun observeIncidents(): Flow<List<IncidentLogEntity>> = MutableStateFlow(emptyList())

    override suspend fun login(username: String, password: String, shift: String) =
        Result.success(UserSession("tok", username, "ADMIN", shift))
    override suspend fun register(username: String, password: String, shift: String) =
        login(username, password, shift)
    override suspend fun switchRole(newRole: String): Result<String> = Result.success(newRole)
    override suspend fun logout() = Unit
    override suspend fun syncWells() = Result.success(_wells.value.size)
    override suspend fun saveWell(well: GeothermalWellEntity) = Result.success(Unit)
    override suspend fun deleteWell(well: GeothermalWellEntity) = Result.success(Unit)
    override suspend fun addTelemetry(record: WellTelemetryEntity) = Result.success(Unit)
    override suspend fun deleteTelemetry(record: WellTelemetryEntity) = Unit
    override suspend fun getWellAverages(wellId: Int) = null to null
    override suspend fun getForecasts(wellId: Int) = Result.success(emptyList<ForecastDto>())
    override suspend fun upsertIncident(incident: IncidentLogEntity) = Unit
    override suspend fun updateIncidentStatus(notificationId: Int, status: String) = Unit
    override suspend fun clearIncidents() = Unit
    override suspend fun updateSensorSettings(
        accelEnabled: Boolean?,
        gyroEnabled: Boolean?,
        vibrationThreshold: Float?,
        tempAlertsEnabled: Boolean?
    ) = Unit
    override fun readErrorLogs(): List<String> = emptyList()
    override fun clearErrorLogs() = Unit
    override fun logDiagnosticError(message: String) = Unit
}
