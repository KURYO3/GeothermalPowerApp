package ua.kpi.practical_example_1.pw6.lab25.composables

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ua.kpi.practical_example_1.pw6.lab25.data.GeothermalForecastCalculator
import ua.kpi.practical_example_1.pw6.lab25.data.GeothermalForecastResult
import java.util.Locale

private enum class Lab25Screen { CALCULATOR, HISTORY }

// Калькулятор та історія розрахунків. Compose UI-тести знаходять елементи за testTag.
@Composable
fun AdvancedApp(
    calculator: GeothermalForecastCalculator = remember { GeothermalForecastCalculator() }
) {
    var currentScreen by remember { mutableStateOf(Lab25Screen.CALCULATOR) }
    var tempText by remember { mutableStateOf("") }
    var flowText by remember { mutableStateOf("") }
    var efficiencyText by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var latestResult by remember { mutableStateOf<GeothermalForecastResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf<List<GeothermalForecastResult>>(emptyList()) }

    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Калькулятор свердловини",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))

        // Панель навігації між двома екранами (перевіряється у UI-тестах)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { currentScreen = Lab25Screen.CALCULATOR },
                enabled = currentScreen != Lab25Screen.CALCULATOR,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_calc_button")
            ) {
                Text("Калькулятор")
            }
            Button(
                onClick = { currentScreen = Lab25Screen.HISTORY },
                enabled = currentScreen != Lab25Screen.HISTORY,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_history_button")
            ) {
                Text("Журнал (${history.size})")
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (currentScreen) {
            Lab25Screen.CALCULATOR -> {
                OutlinedTextField(
                    value = tempText,
                    onValueChange = { tempText = it },
                    label = { Text("Температура теплоносія (°C)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("temp_input")
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = flowText,
                    onValueChange = { flowText = it },
                    label = { Text("Витрата флюїду (кг/с)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("flow_input")
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = efficiencyText,
                    onValueChange = { efficiencyText = it },
                    label = { Text("ККД турбіни (%)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("efficiency_input")
                )
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        scope.launch {
                            isLoading = true
                            errorMessage = null
                            val outcome = calculator.calculateForecastAsync(
                                tempInput = tempText,
                                flowInput = flowText,
                                efficiencyInput = efficiencyText
                            )
                            isLoading = false
                            outcome.onSuccess { res ->
                                latestResult = res
                                history = listOf(res) + history
                            }.onFailure { err ->
                                latestResult = null
                                errorMessage = err.message ?: "Помилка розрахунку"
                            }
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calculate_button")
                ) {
                    Text("Отримати прогноз")
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.testTag("loading_indicator"))
                }

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("error_text")
                    )
                }

                latestResult?.let { res ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("result_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Прогнозована потужність: %.2f кВт",
                                    res.powerKw
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("result_text")
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Стан: ${res.status} (ΔT = ${res.thermalDeltaC} °C)",
                                color = if (res.isSafe) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                modifier = Modifier.testTag("status_text")
                            )
                        }
                    }
                }
            }

            Lab25Screen.HISTORY -> {
                Text(
                    text = "Історія розрахунків",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("history_header")
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (history.isEmpty()) {
                    Text(
                        text = "Журнал порожній. Виконайте розрахунок на вкладці «Калькулятор».",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("history_empty_text")
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("history_list")
                    ) {
                        itemsIndexed(history) { index, item ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "#%d • %.2f кВт (%s)",
                                            history.size - index,
                                            item.powerKw,
                                            item.status
                                        ),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "T=${item.temperatureC}°C, m=${item.flowRateKgS} кг/с, ККД=${item.efficiencyPercent}%",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}