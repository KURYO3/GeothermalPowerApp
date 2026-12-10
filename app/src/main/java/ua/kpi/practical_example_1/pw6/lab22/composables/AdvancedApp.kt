package ua.kpi.practical_example_1.pw6.lab22.composables

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import ua.kpi.practical_example_1.pw6.lab22.viewmodel.DataFormat
import ua.kpi.practical_example_1.pw6.lab22.viewmodel.GeothermalFilesViewModel
import ua.kpi.practical_example_1.pw6.lab22.viewmodel.SortOption

@Composable
fun AdvancedApp(viewModel: GeothermalFilesViewModel) {
    val state by viewModel.uiState.collectAsState()
    val filterEval by remember(state) {
        derivedStateOf { viewModel.evaluateFilters(state) }
    }
    val filteredRecords = filterEval.records

    var dateInput by remember { mutableStateOf("2026-11-12") }
    var wellInput by remember { mutableStateOf("Берегівська Св-1") }
    var powerInput by remember { mutableStateOf("2250") }
    var tempInput by remember { mutableStateOf("195") }
    var statusInput by remember { mutableStateOf("Активна") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "Дані станції в CSV та JSON",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DataFormat.entries.forEach { format ->
                FilterChip(
                    selected = state.activeFormat == format,
                    onClick = { viewModel.setFormat(format) },
                    label = { Text("Формат ${format.name}") },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Новий запис (${state.activeFormat.name})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateInput,
                        onValueChange = { dateInput = it },
                        label = { Text("Дата (yyyy-MM-dd)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wellInput,
                        onValueChange = { wellInput = it },
                        label = { Text("Свердловина") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = powerInput,
                        onValueChange = { powerInput = it },
                        label = { Text("Потужність (кВт)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tempInput,
                        onValueChange = { tempInput = it },
                        label = { Text("Темп. (°C)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Активна", "Обслуговування", "Помилка").forEach { st ->
                        FilterChip(
                            selected = statusInput == st,
                            onClick = { statusInput = st },
                            label = { Text(st) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.saveRecord(dateInput, wellInput, powerInput, tempInput, statusInput)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Зберегти у ${state.activeFormat.name}")
                    }
                    OutlinedButton(
                        onClick = { viewModel.seedSampleData() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Додати зразки")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.loadRecords() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Завантажити")
                    }
                    Button(
                        onClick = { viewModel.deleteActiveFile() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Видалити файл")
                    }
                }
            }
        }

        state.errorMessage?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        state.statusMessage?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(text = it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text("Фільтрація та сортування", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.startDate,
                onValueChange = { viewModel.setStartDate(it) },
                label = { Text("Дата від") },
                placeholder = { Text("2026-11-01") },
                isError = filterEval.errorMessage != null,
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.endDate,
                onValueChange = { viewModel.setEndDate(it) },
                label = { Text("Дата до") },
                placeholder = { Text("2026-11-15") },
                isError = filterEval.errorMessage != null,
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        filterEval.errorMessage?.let {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Всі", "Активна", "Обслуговування", "Помилка").forEach { status ->
                FilterChip(
                    selected = state.statusFilter == status,
                    onClick = { viewModel.setStatusFilter(status) },
                    label = { Text(status) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SortOption.entries.forEach { opt ->
                FilterChip(
                    selected = state.sortOption == opt,
                    onClick = { viewModel.setSortOption(opt) },
                    label = { Text(opt.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Графік потужності (відібрано: ${filteredRecords.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))

        AndroidView(
            factory = { ctx ->
                LineChart(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        560
                    )
                    description.isEnabled = false
                    xAxis.position = XAxis.XAxisPosition.BOTTOM
                    xAxis.granularity = 1f
                    xAxis.isGranularityEnabled = true
                    axisRight.isEnabled = false
                    legend.isEnabled = true
                    setTouchEnabled(true)
                    isDragEnabled = true
                    setScaleEnabled(true)
                }
            },
            update = { chart ->
                if (filteredRecords.isNotEmpty()) {
                    val entries = filteredRecords.mapIndexed { idx, rec ->
                        Entry(idx.toFloat(), rec.powerKw.toFloat())
                    }
                    val dataSet = LineDataSet(entries, "Потужність станції (кВт)").apply {
                        color = AndroidColor.rgb(0, 121, 107)
                        setCircleColor(AndroidColor.rgb(211, 47, 47))
                        lineWidth = 2.5f
                        circleRadius = 4.5f
                        valueTextSize = 11f
                    }
                    chart.data = LineData(dataSet)
                    chart.xAxis.valueFormatter = IndexAxisValueFormatter(filteredRecords.map { it.date.takeLast(5) })
                    chart.invalidate()
                } else {
                    chart.clear()
                    chart.invalidate()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text("Записи з файла ${state.activeFormat.name}:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(6.dp))

        if (filteredRecords.isEmpty()) {
            Text(
                text = filterEval.errorMessage ?: "Немає даних для відображення. Натисніть «Додати зразки» або додайте запис вручну.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            filteredRecords.forEach { rec ->
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Text(
                        text = "${rec.date} • ${rec.wellName} (${rec.status})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Потужність: ${rec.powerKw} кВт | Температура: ${rec.temperatureC} °C",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider()
            }
        }
    }
}