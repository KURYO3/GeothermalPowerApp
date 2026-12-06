package ua.kpi.geopower

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ua.kpi.geopower.data.local.AppThemeMode
import ua.kpi.geopower.ui.navigation.GeoPowerNavHost
import ua.kpi.geopower.ui.theme.GeoPowerTheme
import ua.kpi.geopower.viewmodel.GeoPowerViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as GeoPowerApplication
        val factory = GeoPowerViewModelFactory(app)
        val prefs = app.container.preferencesDataStore

        setContent {
            val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(
                initialValue = AppThemeMode.SYSTEM
            )
            val scope = rememberCoroutineScope()

            GeoPowerTheme(themeMode = themeMode) {
                GeoPowerNavHost(
                    factory = factory,
                    themeMode = themeMode,
                    onThemeModeChange = { newMode ->
                        scope.launch { prefs.setThemeMode(newMode) }
                    }
                )
            }
        }
    }
}