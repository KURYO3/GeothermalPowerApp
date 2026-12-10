package ua.kpi.practical_example_1

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import ua.kpi.practical_example_1.pw6.lab26.composables.AdvancedApp
import ua.kpi.practical_example_1.pw6.lab26.viewmodel.ResourceMonitorViewModel
import ua.kpi.practical_example_1.ui.theme.GeothermalPowerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ResourceMonitorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsState()
            GeothermalPowerTheme(darkTheme = state.isDarkTheme) {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        AdvancedApp(viewModel = viewModel)
                    }
                }
            }
        }
    }
}