package ua.kpi.geopower.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.geoPowerPrefs by preferencesDataStore(name = "geopower_settings")

enum class AppThemeMode(val title: String) {
    SYSTEM("Авто"),
    LIGHT("Світла"),
    DARK("Темна")
}

data class UserSession(
    val token: String? = null,
    val username: String = "",
    val role: String = "OPERATOR",
    val shiftNumber: String = "Зміна №1"
) {
    val isAuthenticated: Boolean get() = !token.isNullOrBlank()
    val isAdmin: Boolean get() = role.equals("ADMIN", ignoreCase = true)
}

data class SensorSettings(
    val accelerometerEnabled: Boolean = true,
    val gyroscopeEnabled: Boolean = true,
    val vibrationThreshold: Float = 6.5f,
    val tempAlertsEnabled: Boolean = true
)

interface SessionPreferences {
    val sessionFlow: Flow<UserSession>
    val sensorSettingsFlow: Flow<SensorSettings>

    suspend fun saveSession(token: String, username: String, role: String, shift: String)
    suspend fun switchRole(newRole: String, newToken: String? = null)
    suspend fun clearSession()
    suspend fun updateSensorSettings(
        accelEnabled: Boolean? = null,
        gyroEnabled: Boolean? = null,
        vibrationThreshold: Float? = null,
        tempAlertsEnabled: Boolean? = null
    )
}

class UserPreferencesDataStore(private val context: Context) : SessionPreferences {

    private val dataStore = context.geoPowerPrefs

    private object Keys {
        val TOKEN = stringPreferencesKey("auth_token")
        val USERNAME = stringPreferencesKey("auth_username")
        val ROLE = stringPreferencesKey("auth_role")
        val SHIFT = stringPreferencesKey("auth_shift")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val ACCEL_ENABLED = booleanPreferencesKey("sensor_accel_enabled")
        val GYRO_ENABLED = booleanPreferencesKey("sensor_gyro_enabled")
        val VIBRATION_THRESHOLD = floatPreferencesKey("sensor_vibration_threshold")
        val TEMP_ALERTS_ENABLED = booleanPreferencesKey("temp_alerts_enabled")
    }

    val themeModeFlow: Flow<AppThemeMode> = dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.name
        AppThemeMode.entries.find { it.name == raw } ?: AppThemeMode.SYSTEM
    }

    override val sessionFlow: Flow<UserSession> = dataStore.data.map { prefs ->
        UserSession(
            token = prefs[Keys.TOKEN],
            username = prefs[Keys.USERNAME] ?: "",
            role = prefs[Keys.ROLE] ?: "OPERATOR",
            shiftNumber = prefs[Keys.SHIFT] ?: "Зміна №1"
        )
    }

    override val sensorSettingsFlow: Flow<SensorSettings> = dataStore.data.map { prefs ->
        SensorSettings(
            accelerometerEnabled = prefs[Keys.ACCEL_ENABLED] ?: true,
            gyroscopeEnabled = prefs[Keys.GYRO_ENABLED] ?: true,
            vibrationThreshold = prefs[Keys.VIBRATION_THRESHOLD] ?: 6.5f,
            tempAlertsEnabled = prefs[Keys.TEMP_ALERTS_ENABLED] ?: true
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun saveSession(token: String, username: String, role: String, shift: String) {
        dataStore.edit { prefs ->
            prefs[Keys.TOKEN] = token
            prefs[Keys.USERNAME] = username
            prefs[Keys.ROLE] = role
            prefs[Keys.SHIFT] = shift
        }
    }

    override suspend fun switchRole(newRole: String, newToken: String?) {
        dataStore.edit { prefs ->
            prefs[Keys.ROLE] = newRole
            if (!newToken.isNullOrBlank()) {
                prefs[Keys.TOKEN] = newToken
            }
        }
    }

    override suspend fun clearSession() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.TOKEN)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.ROLE)
        }
    }

    override suspend fun updateSensorSettings(
        accelEnabled: Boolean?,
        gyroEnabled: Boolean?,
        vibrationThreshold: Float?,
        tempAlertsEnabled: Boolean?
    ) {
        dataStore.edit { prefs ->
            accelEnabled?.let { prefs[Keys.ACCEL_ENABLED] = it }
            gyroEnabled?.let { prefs[Keys.GYRO_ENABLED] = it }
            vibrationThreshold?.let { prefs[Keys.VIBRATION_THRESHOLD] = it }
            tempAlertsEnabled?.let { prefs[Keys.TEMP_ALERTS_ENABLED] = it }
        }
    }
}