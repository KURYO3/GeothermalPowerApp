package ua.kpi.practical_example_1

import android.content.pm.ActivityInfo
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import ua.kpi.practical_example_1.pw5.lab20.composables.AdvancedApp
import ua.kpi.practical_example_1.pw5.lab20.viewmodel.GeothermalGaugeViewModel
import ua.kpi.practical_example_1.ui.theme.GeothermalPowerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        val sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        val viewModel = ViewModelProvider(this)[GeothermalGaugeViewModel::class.java]

        setContent {
            GeothermalPowerTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        AdvancedApp(
                            sensorManager = sensorManager,
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }
}