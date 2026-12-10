package ua.kpi.practical_example_1.pw6.lab27.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ua.kpi.practical_example_1.pw6.lab27.viewmodel.GeothermalReleaseViewModel

private enum class ReleaseTab(val title: String) {
    FORECAST("Прогноз"),
    HISTORY("Історія"),
    ANALYTICS("Аналітика"),
    SETTINGS("Реліз")
}

// Прогноз, історія, аналітика й експорт CSV з урахуванням обмежень Demo та Full.
@Composable
fun AdvancedApp(viewModel: GeothermalReleaseViewModel) {
    val state by viewModel.uiState.collectAsState()
    var activeTab by remember { mutableStateOf(ReleaseTab.FORECAST) }

    val visibleHistory = if (state.buildInfo.isDemoFlavor) {
        state.history.take(3)
    } else {
        state.history
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        // Заголовок із бейджем активного flavor (DEMO / FULL)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GeoPower Release",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            AssistChip(
                onClick = { activeTab = ReleaseTab.SETTINGS },
                label = {
                    Text(
                        text = if (state.buildInfo.isDemoFlavor) "DEMO" else "FULL v${state.buildInfo.versionName}",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Верхня навігація між 4 вкладками
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ReleaseTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Button(
                    onClick = { activeTab = tab },
                    enabled = !selected,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(tab.title, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (activeTab) {
            ReleaseTab.FORECAST -> {
                Text(
                    text = "Демонстраційний прогноз на сьогодні",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(state.todayForecast) { item ->
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(item.timeSlot, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "T = ${item.temperatureC} °C • p = ${item.pressureBar} бар",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${item.powerKw} кВт",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.refreshForecast() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Оновити прогноз")
                }
            }

            ReleaseTab.HISTORY -> {
                Text(
                    text = "Історія прогнозів (${visibleHistory.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (state.buildInfo.isDemoFlavor) {
                    Text(
                        text = "У DEMO-збірці відображаються лише 3 останні записи. Повна історія доступна у FULL-збірці.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleHistory) { h ->
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(h.dateTime, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${h.wellName} • ${h.temperatureC} °C",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${h.powerKw} кВт",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            ReleaseTab.ANALYTICS -> {
                val maxPower = (state.todayForecast.maxOfOrNull { it.powerKw } ?: 2500).coerceAtLeast(1)
                val avgPower = state.todayForecast.map { it.powerKw }.average().toInt()

                Text(
                    text = "Середня прогнозована потужність — $avgPower кВт",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.todayForecast.forEach { item ->
                        val ratio = (item.powerKw.toFloat() / maxPower.toFloat()).coerceIn(0.1f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.timeSlot,
                                modifier = Modifier.width(52.dp),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF0F766E))
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${item.powerKw} кВт",
                                modifier = Modifier.width(74.dp),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            ReleaseTab.SETTINGS -> {
                Text(
                    text = "Інформація про реліз та експорт",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(10.dp))

                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Ідентифікатор застосунку: ${state.buildInfo.applicationId}", style = MaterialTheme.typography.bodyMedium)
                        Text("Версія: ${state.buildInfo.versionName} (код: ${state.buildInfo.versionCode})", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Варіант збірки: ${if (state.buildInfo.isDemoFlavor) "Demo" else "Full"}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("Параметри оптимізації задаються під час збірки", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { viewModel.exportForecastToCsv() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Експорт прогнозів у CSV")
                }

                state.exportMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}