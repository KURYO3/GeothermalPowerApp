package ua.kpi.geopower

import android.content.Context
import ua.kpi.geopower.data.local.GeoPowerDatabase
import ua.kpi.geopower.data.local.UserPreferencesDataStore
import ua.kpi.geopower.data.remote.AndroidErrorLogger
import ua.kpi.geopower.data.remote.RetrofitClient
import ua.kpi.geopower.data.repository.GeothermalRepository
import ua.kpi.geopower.data.repository.GeothermalRepositoryImpl

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: GeoPowerDatabase by lazy { GeoPowerDatabase.getInstance(appContext) }
    val preferencesDataStore: UserPreferencesDataStore by lazy { UserPreferencesDataStore(appContext) }
    val errorLogger by lazy { AndroidErrorLogger(appContext) }
    val apiService by lazy { RetrofitClient.createApiService(preferencesDataStore) }

    // Репозиторій поєднує локальну базу, демонстраційний API та налаштування сесії.
    val repository: GeothermalRepository by lazy {
        GeothermalRepositoryImpl(
            dao = database.geothermalDao(),
            api = apiService,
            prefs = preferencesDataStore,
            errorLogger = errorLogger
        )
    }
}