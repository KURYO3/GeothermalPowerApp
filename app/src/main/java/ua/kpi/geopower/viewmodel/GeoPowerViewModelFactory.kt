package ua.kpi.geopower.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import ua.kpi.geopower.GeoPowerApplication
import ua.kpi.geopower.sensor.TurbineSensorManager

class GeoPowerViewModelFactory(
    private val app: GeoPowerApplication
) : ViewModelProvider.Factory {

    private val repository by lazy { app.container.repository }
    private val sensorManager by lazy { TurbineSensorManager(app.applicationContext) }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(AuthViewModel::class.java) ->
                AuthViewModel(repository) as T

            modelClass.isAssignableFrom(WellsViewModel::class.java) ->
                WellsViewModel(repository) as T

            modelClass.isAssignableFrom(LiveTelemetryViewModel::class.java) ->
                LiveTelemetryViewModel(repository) as T

            modelClass.isAssignableFrom(AnalyticsViewModel::class.java) ->
                AnalyticsViewModel(repository) as T

            modelClass.isAssignableFrom(DiagnosticsViewModel::class.java) ->
                DiagnosticsViewModel(app.applicationContext, repository, sensorManager) as T

            else -> throw IllegalArgumentException("Невідомий клас ViewModel: ${modelClass.name}")
        }
    }
}