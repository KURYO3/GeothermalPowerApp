package ua.kpi.practical_example_1.pw6.lab21.composables

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.practical_example_1.pw6.lab21.viewmodel.GeothermalAnimationViewModel
import ua.kpi.practical_example_1.pw6.lab21.viewmodel.TrendDirection

// Панель моніторингу з ручним керуванням і автоматичним оновленням модельованих показників.
@Composable
fun AdvancedApp(viewModel: GeothermalAnimationViewModel) {
    val state by viewModel.uiState.collectAsState()

    val trendText = when (state.powerTrend) {
        TrendDirection.UP -> "▲ Зростання генерації"
        TrendDirection.DOWN -> "▼ Зниження генерації"
        TrendDirection.STABLE -> "● Стабільний режим"
    }
    val trendColor by animateColorAsState(
        targetValue = when (state.powerTrend) {
            TrendDirection.UP -> Color(0xFF2E7D32)
            TrendDirection.DOWN -> Color(0xFFD32F2F)
            TrendDirection.STABLE -> Color(0xFF1565C0)
        },
        animationSpec = tween(400),
        label = "trendColor"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Моніторинг моделі станції",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = trendText,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = trendColor
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Панель керування потоковим режимом
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Оновлення кожні 1,5 с", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = state.isLiveMode,
                onCheckedChange = { viewModel.toggleLiveMode(it) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Взаємозалежні інтерактивні шкали (натискання відкриває деталі та кнопки +/-)
        InteractiveBar(
            label = "Температура теплоносія",
            value = state.temperatureC,
            unit = "°C",
            minValue = 80f,
            maxValue = 260f,
            step = 15f,
            isDangerHigh = true,
            detailsText = "Оптимальний діапазон для бінарного циклу: 150–225 °C. Понад 230 °C знижує ККД через теплове навантаження.",
            onValueChange = { viewModel.updateTemperature(it) }
        )

        InteractiveBar(
            label = "Тиск пари на гирлі",
            value = state.pressureBar,
            unit = "бар",
            minValue = 5f,
            maxValue = 35f,
            step = 3f,
            isDangerHigh = true,
            detailsText = "Номінальний тиск у контурі: 12–28 бар. Перевищення 29 бар вимагає спрацювання запобіжного клапана.",
            onValueChange = { viewModel.updatePressure(it) }
        )

        InteractiveBar(
            label = "Витрата флюїду",
            value = state.flowRateKgS,
            unit = "кг/с",
            minValue = 5f,
            maxValue = 60f,
            step = 5f,
            isDangerHigh = false,
            detailsText = "Масова витрата геотермального теплоносія безпосередньо визначає вихідну електричну потужність турбіни.",
            onValueChange = { viewModel.updateFlowRate(it) }
        )

        // Похідні синхронізовані показники (автоматично перераховуються при зміні верхніх)
        InteractiveBar(
            label = "Електрична потужність",
            value = state.powerKw,
            unit = "кВт",
            minValue = 0f,
            maxValue = 5000f,
            step = 0f,
            isDangerHigh = false,
            detailsText = "Розраховується автоматично за температурою, тиском, витратою флюїду та поточним ККД станції."
        )

        InteractiveBar(
            label = "Ефективність циклу (ККД)",
            value = state.efficiencyPercent,
            unit = "%",
            minValue = 0f,
            maxValue = 100f,
            step = 0f,
            isDangerHigh = false,
            detailsText = "Інтегральний показник ефективності перетворення геотермальної енергії в електричну."
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Анімований графік історії змін потужності
        AnimatedTrendChart(history = state.powerHistory)

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { viewModel.simulateTelemetryStep() },
                modifier = Modifier.weight(1f)
            ) {
                Text("Оновити дані")
            }
            OutlinedButton(
                onClick = { viewModel.resetDefaults() },
                modifier = Modifier.weight(1f)
            ) {
                Text("Скинути")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Натисніть на будь-яку шкалу для перегляду деталей і ручного коригування",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}