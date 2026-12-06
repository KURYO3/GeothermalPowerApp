package ua.kpi.geopower.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import retrofit2.HttpException
import ua.kpi.geopower.data.local.SensorSettings
import ua.kpi.geopower.data.local.SessionPreferences
import ua.kpi.geopower.data.local.UserSession
import ua.kpi.geopower.data.local.dao.GeothermalDao
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.data.local.entity.IncidentLogEntity
import ua.kpi.geopower.data.local.entity.WellTelemetryEntity
import ua.kpi.geopower.data.remote.AuthRequestDto
import ua.kpi.geopower.data.remote.ErrorLogger
import ua.kpi.geopower.data.remote.ForecastDto
import ua.kpi.geopower.data.remote.GeothermalApiService
import ua.kpi.geopower.data.remote.MockTokenManager
import ua.kpi.geopower.data.remote.RoleSwitchRequestDto
import ua.kpi.geopower.data.remote.WellDto

interface GeothermalRepository {
    val sessionFlow: Flow<UserSession>
    val sensorSettingsFlow: Flow<SensorSettings>

    fun observeWells(): Flow<List<GeothermalWellEntity>>
    fun observeWell(wellId: Int): Flow<GeothermalWellEntity?>
    fun observeAllTelemetry(): Flow<List<WellTelemetryEntity>>
    fun observeTelemetry(wellId: Int): Flow<List<WellTelemetryEntity>>
    fun observeIncidents(): Flow<List<IncidentLogEntity>>

    suspend fun login(username: String, password: String, shift: String): Result<UserSession>
    suspend fun register(username: String, password: String, shift: String): Result<UserSession>
    suspend fun switchRole(newRole: String): Result<String>
    suspend fun logout()

    suspend fun syncWells(): Result<Int>
    suspend fun saveWell(well: GeothermalWellEntity): Result<Unit>
    suspend fun deleteWell(well: GeothermalWellEntity): Result<Unit>
    suspend fun addTelemetry(record: WellTelemetryEntity): Result<Unit>
    suspend fun deleteTelemetry(record: WellTelemetryEntity)
    suspend fun getWellAverages(wellId: Int): Pair<Double?, Double?>
    suspend fun getForecasts(wellId: Int): Result<List<ForecastDto>>

    suspend fun upsertIncident(incident: IncidentLogEntity)
    suspend fun updateIncidentStatus(notificationId: Int, status: String)
    suspend fun clearIncidents()

    suspend fun updateSensorSettings(
        accelEnabled: Boolean? = null,
        gyroEnabled: Boolean? = null,
        vibrationThreshold: Float? = null,
        tempAlertsEnabled: Boolean? = null
    )

    fun readErrorLogs(): List<String>
    fun clearErrorLogs()
    fun logDiagnosticError(message: String)
}

class GeothermalRepositoryImpl(
    private val dao: GeothermalDao,
    private val api: GeothermalApiService,
    private val prefs: SessionPreferences,
    private val errorLogger: ErrorLogger
) : GeothermalRepository {

    override val sessionFlow: Flow<UserSession> = prefs.sessionFlow
    override val sensorSettingsFlow: Flow<SensorSettings> = prefs.sensorSettingsFlow

    override fun observeWells(): Flow<List<GeothermalWellEntity>> = dao.observeAllWells()
    override fun observeWell(wellId: Int): Flow<GeothermalWellEntity?> = dao.observeWellById(wellId)
    override fun observeAllTelemetry(): Flow<List<WellTelemetryEntity>> = dao.observeAllTelemetry()
    override fun observeTelemetry(wellId: Int): Flow<List<WellTelemetryEntity>> =
        dao.observeTelemetryForWell(wellId)
    override fun observeIncidents(): Flow<List<IncidentLogEntity>> = dao.observeIncidents()

    private suspend fun <T> retryRequest(
        times: Int = 3,
        delayMs: Long = 300L,
        block: suspend () -> T
    ): T {
        var lastError: Exception? = null
        repeat(times) { attempt ->
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                // Запити з помилками HTTP 4xx не повторюємо.
                if (e.code() in 400..499) throw e
                lastError = e
                if (attempt < times - 1) delay(delayMs * (attempt + 1))
            } catch (e: Exception) {
                lastError = e
                if (attempt < times - 1) delay(delayMs * (attempt + 1))
            }
        }
        throw lastError ?: IllegalStateException("Помилка виконання мережевого запиту")
    }

    override suspend fun login(username: String, password: String, shift: String): Result<UserSession> {
        return try {
            val response = retryRequest(times = 2) {
                api.login(AuthRequestDto(username = username.trim(), password = password, shift = shift))
            }
            prefs.saveSession(
                token = response.token,
                username = response.username,
                role = response.role,
                shift = shift
            )
            Result.success(UserSession(response.token, response.username, response.role, shift))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(errorLogger.handleException(e)))
        }
    }

    override suspend fun register(username: String, password: String, shift: String): Result<UserSession> {
        return try {
            val response = retryRequest(times = 2) {
                api.register(AuthRequestDto(username = username.trim(), password = password, shift = shift))
            }
            prefs.saveSession(
                token = response.token,
                username = response.username,
                role = response.role,
                shift = shift
            )
            Result.success(UserSession(response.token, response.username, response.role, shift))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(errorLogger.handleException(e)))
        }
    }

    override suspend fun switchRole(newRole: String): Result<String> {
        val current = prefs.sessionFlow.first()
        val normalizedRole = if (newRole.equals("ADMIN", ignoreCase = true)) "ADMIN" else "OPERATOR"
        return try {
            val response = api.switchDemoRole(RoleSwitchRequestDto(role = normalizedRole))
            prefs.switchRole(response.role, response.token)
            Result.success(response.role)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(Exception(errorLogger.handleException(e)))
        } catch (e: Exception) {
            // Без відповіді API створюємо демонстраційний токен для вибраної ролі.
            val offlineToken = MockTokenManager.issueToken(
                current.username.ifBlank { "operator" },
                normalizedRole
            )
            prefs.switchRole(normalizedRole, offlineToken)
            Result.success(normalizedRole)
        }
    }

    override suspend fun logout() {
        try {
            api.logout()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Очищаємо локальну сесію навіть без відповіді API.
        } finally {
            prefs.clearSession()
        }
    }

    /**
     * Узгоджує записи Room і демонстраційного REST API за ідентифікатором.
     * Позначки видалення та локальні правки мають пріоритет над завантаженими даними.
     * Передавання локальних змін потребує ролі адміністратора.
     */
    override suspend fun syncWells(): Result<Int> {
        return try {
            val session = prefs.sessionFlow.first()
            val deletedIds = dao.getDeletedWellIds().toSet()

            // Адміністратор передає локальні видалення демонстраційному API.
            if (session.isAdmin && deletedIds.isNotEmpty()) {
                for (deletedId in deletedIds) {
                    try {
                        api.deleteWell(deletedId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Позначка лишається в Room, щоб повторити спробу при наступній синхронізації.
                    }
                }
            }

            val remoteWells = retryRequest(times = 3) { api.getWells() }
            val localList = dao.getAllWellsOnce()
            val localById = localList.associateBy { it.id }
            val remoteById = remoteWells.associateBy { it.id }
            val isFirstColdSeed = localList.isEmpty() && deletedIds.isEmpty()

            // Пропускаємо видалені записи та порівнюємо версії за ідентифікатором.
            val newlyInsertedForSeed = mutableListOf<GeothermalWellEntity>()
            for (remote in remoteWells) {
                if (remote.id in deletedIds) continue

                val local = localById[remote.id]
                when {
                    local == null -> {
                        val entity = remote.toEntity(isLocallyModified = false)
                        dao.insertWell(entity)
                        if (isFirstColdSeed) newlyInsertedForSeed.add(entity)
                    }

                    local.isLocallyModified || local.updatedAtMs > remote.updatedAtMs -> {
                        // Позначка локальної правки або новіший час оновлення дає перевагу версії Room.
                        if (session.isAdmin) {
                            try {
                                api.updateWell(local.id, local.toDto())
                                if (local.isLocallyModified) {
                                    dao.updateWell(local.copy(isLocallyModified = false))
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                // При збої локальна версія лишається в Room.
                            }
                        }
                    }

                    remote.updatedAtMs > local.updatedAtMs -> {
                        dao.updateWell(remote.toEntity(isLocallyModified = false))
                    }
                }
            }

            // Адміністратор додає до API локальні записи, яких там бракує.
            for (local in localList) {
                if (local.id in deletedIds) continue
                if (local.id !in remoteById && session.isAdmin) {
                    try {
                        api.createWell(local.toDto())
                        if (local.isLocallyModified) {
                            dao.updateWell(local.copy(isLocallyModified = false))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }

            if (isFirstColdSeed && newlyInsertedForSeed.isNotEmpty()) {
                seedInitialTelemetry(newlyInsertedForSeed)
            }

            Result.success(dao.countWells())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = errorLogger.handleException(e)
            val cachedCount = dao.countWells()
            if (cachedCount > 0) {
                Result.failure(Exception("$msg (показано локальний кеш. Свердловин: $cachedCount)"))
            } else {
                Result.failure(Exception(msg))
            }
        }
    }

    private suspend fun seedInitialTelemetry(wells: List<GeothermalWellEntity>) {
        val now = System.currentTimeMillis()
        val hourMs = 3_600_000L
        wells.take(3).forEach { well ->
            val offsets = listOf(
                Triple(24 * hourMs, -12.0, -210.0),
                Triple(12 * hourMs, -7.5, -140.0),
                Triple(6 * hourMs, -4.0, -85.0),
                Triple(2 * hourMs, -1.5, -30.0),
                Triple(0L, 0.0, 0.0)
            )
            offsets.forEach { (ageMs, tempDelta, powerDelta) ->
                dao.insertTelemetry(
                    WellTelemetryEntity(
                        wellId = well.id,
                        temperatureC = (well.temperatureC + tempDelta).coerceAtLeast(80.0),
                        pressureBar = (well.pressureBar + tempDelta * 0.12).coerceAtLeast(5.0),
                        flowRateKgS = well.flowRateKgS,
                        powerKw = (well.currentPowerKw + powerDelta).coerceAtLeast(150.0),
                        timestampMs = now - ageMs
                    )
                )
            }
        }
    }

    override suspend fun saveWell(well: GeothermalWellEntity): Result<Unit> {
        val session = prefs.sessionFlow.first()
        if (!session.isAuthenticated) {
            return Result.failure(Exception("HTTP 401: Увійдіть, щоб продовжити"))
        }
        if (!session.isAdmin) {
            val msg = "HTTP 403: Зберігати свердловини може лише адміністратор"
            errorLogger.logError(msg)
            return Result.failure(Exception(msg))
        }

        return try {
            val now = System.currentTimeMillis()
            val prepared = well.copy(updatedAtMs = now, isLocallyModified = true)
            val isNew = prepared.id == 0

            val localId = if (isNew) {
                dao.insertWell(prepared).toInt()
            } else {
                dao.unmarkWellDeleted(prepared.id)
                dao.updateWell(prepared)
                prepared.id
            }

            val savedLocal = prepared.copy(id = localId)
            try {
                if (isNew) {
                    api.createWell(savedLocal.toDto())
                } else {
                    api.updateWell(localId, savedLocal.toDto())
                }
                dao.updateWell(savedLocal.copy(isLocallyModified = false))
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                if (e.code() == 401 || e.code() == 403) {
                    if (isNew) dao.deleteWell(savedLocal)
                    return Result.failure(Exception(errorLogger.handleException(e)))
                }
                errorLogger.handleException(e)
            } catch (e: Exception) {
                // Позначка isLocallyModified зберігає пріоритет локальної правки при синхронізації.
                errorLogger.handleException(e)
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(errorLogger.handleException(e)))
        }
    }

    override suspend fun deleteWell(well: GeothermalWellEntity): Result<Unit> {
        val session = prefs.sessionFlow.first()
        if (!session.isAuthenticated) {
            return Result.failure(Exception("HTTP 401: Увійдіть, щоб продовжити"))
        }
        if (!session.isAdmin) {
            val msg = "HTTP 403: Видаляти свердловини може лише адміністратор"
            errorLogger.logError(msg)
            return Result.failure(Exception(msg))
        }

        return try {
            // У разі HTTP 401 або 403 запис у Room зберігається.
            try {
                api.deleteWell(well.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                if (e.code() == 401 || e.code() == 403) {
                    return Result.failure(Exception(errorLogger.handleException(e)))
                }
                errorLogger.handleException(e)
            } catch (e: Exception) {
                // Локальне видалення записуємо до deleted_wells для наступної синхронізації.
                errorLogger.handleException(e)
            }

            dao.deleteWellAndTrack(well)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(errorLogger.handleException(e)))
        }
    }

    override suspend fun addTelemetry(record: WellTelemetryEntity): Result<Unit> {
        return try {
            val parent = dao.getWellById(record.wellId)
                ?: return Result.failure(Exception("Свердловину #${record.wellId} не знайдено в локальній базі даних"))

            dao.insertTelemetry(record)
            dao.updateWell(
                parent.copy(
                    temperatureC = record.temperatureC,
                    pressureBar = record.pressureBar,
                    flowRateKgS = record.flowRateKgS,
                    currentPowerKw = record.powerKw,
                    updatedAtMs = record.timestampMs,
                    isLocallyModified = true
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(errorLogger.handleException(e)))
        }
    }

    override suspend fun deleteTelemetry(record: WellTelemetryEntity) {
        dao.deleteTelemetry(record)
    }

    override suspend fun getWellAverages(wellId: Int): Pair<Double?, Double?> {
        return dao.getAverageTemperature(wellId) to dao.getAveragePower(wellId)
    }

    override suspend fun getForecasts(wellId: Int): Result<List<ForecastDto>> {
        return try {
            val data = retryRequest(times = 2) { api.getForecasts(wellId) }
            Result.success(data)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(errorLogger.handleException(e)))
        }
    }

    override suspend fun upsertIncident(incident: IncidentLogEntity) {
        dao.upsertIncidentByNotificationId(incident)
    }

    override suspend fun updateIncidentStatus(notificationId: Int, status: String) {
        dao.updateIncidentStatus(notificationId, status, System.currentTimeMillis())
    }

    override suspend fun clearIncidents() {
        dao.clearAllIncidents()
    }

    override suspend fun updateSensorSettings(
        accelEnabled: Boolean?,
        gyroEnabled: Boolean?,
        vibrationThreshold: Float?,
        tempAlertsEnabled: Boolean?
    ) {
        prefs.updateSensorSettings(accelEnabled, gyroEnabled, vibrationThreshold, tempAlertsEnabled)
    }

    override fun readErrorLogs(): List<String> = errorLogger.readLogs()
    override fun clearErrorLogs() = errorLogger.clearLogs()
    override fun logDiagnosticError(message: String) = errorLogger.logError(message)

    private fun WellDto.toEntity(isLocallyModified: Boolean) = GeothermalWellEntity(
        id = id,
        name = name,
        stationType = stationType,
        location = location,
        temperatureC = temperatureC,
        pressureBar = pressureBar,
        flowRateKgS = flowRateKgS,
        currentPowerKw = currentPowerKw,
        maxPowerKw = maxPowerKw,
        serviceStatus = serviceStatus,
        updatedAtMs = updatedAtMs,
        isLocallyModified = isLocallyModified
    )

    private fun GeothermalWellEntity.toDto() = WellDto(
        id = id,
        name = name,
        stationType = stationType,
        location = location,
        temperatureC = temperatureC,
        pressureBar = pressureBar,
        flowRateKgS = flowRateKgS,
        currentPowerKw = currentPowerKw,
        maxPowerKw = maxPowerKw,
        serviceStatus = serviceStatus,
        updatedAtMs = updatedAtMs
    )
}