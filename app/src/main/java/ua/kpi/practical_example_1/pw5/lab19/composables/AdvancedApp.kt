package ua.kpi.practical_example_1.pw5.lab19.composables

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.mikephil.charting.charts.CombinedChart
import com.github.mikephil.charting.components.LimitLine
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.*
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import ua.kpi.practical_example_1.pw5.lab19.viewmodel.ChartInterval
import ua.kpi.practical_example_1.pw5.lab19.viewmodel.GeothermalChartPoint
import ua.kpi.practical_example_1.pw5.lab19.viewmodel.GeothermalChartViewModel

// MPAndroidChart поєднує стовпчики й лінію та підтримує масштабування і переміщення
@Composable
fun AdvancedApp(
    viewModel: GeothermalChartViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()

    var selectedPoint by remember { mutableStateOf<GeothermalChartPoint?>(null) }

    // Зміна версії набору даних скидає підказку
    LaunchedEffect(state.version) {
        selectedPoint = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp)
    ) {
        Text(
            text = "Аналіз потужності станції",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Демонстраційні дані генерації",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChartInterval.entries.forEach { interval ->
                val isSelected = state.interval == interval
                Button(
                    onClick = { viewModel.selectInterval(interval) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected)
                            MaterialTheme.colorScheme.primary
                        else
                            MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isSelected)
                            MaterialTheme.colorScheme.onPrimary
                        else
                            MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Text(
                        text = interval.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Середнє, максимум і мінімум стовпчикового ряду
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryMetricTile(
                title = "Середнє",
                value = "${"%.1f".format(state.averageKw)} кВт",
                modifier = Modifier.weight(1f)
            )
            SummaryMetricTile(
                title = "Пікове",
                value = "${"%.1f".format(state.peakKw)} кВт",
                modifier = Modifier.weight(1f)
            )
            SummaryMetricTile(
                title = "Мінімум",
                value = "${"%.1f".format(state.minKw)} кВт",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    CombinedChart(context).apply {
                        description.text = "Потужність, кВт"
                        description.textSize = 11f
                        setTouchEnabled(true)
                        setPinchZoom(true)
                        setScaleEnabled(true)
                        isDragEnabled = true
                        isHighlightFullBarEnabled = false
                        axisRight.isEnabled = false

                        // Лінія прогнозу малюється поверх стовпчиків
                        drawOrder = arrayOf(
                            CombinedChart.DrawOrder.BAR,
                            CombinedChart.DrawOrder.LINE
                        )

                        xAxis.apply {
                            position = XAxis.XAxisPosition.BOTTOM
                            granularity = 1f
                            isGranularityEnabled = true
                            setDrawGridLines(false)
                        }

                        axisLeft.apply {
                            setDrawGridLines(true)
                            spaceTop = 18f
                        }
                    }
                },
                update = { chart ->
                    // Оновлюємо графік за версією набору, щоб вибір точки зберігав масштаб
                    if (chart.tag != state.version) {
                        chart.tag = state.version

                        val points = state.points
                        val barEntries = points.mapIndexed { i, p ->
                            BarEntry(i.toFloat(), p.actualPowerKw)
                        }
                        val lineEntries = points.mapIndexed { i, p ->
                            Entry(i.toFloat(), p.forecastPowerKw)
                        }

                        val barDataSet = BarDataSet(barEntries, "Модель (кВт)").apply {
                            color = AndroidColor.rgb(0, 150, 136)
                            valueTextColor = AndroidColor.DKGRAY
                            valueTextSize = 9f
                            isHighlightEnabled = true
                            setDrawValues(points.size <= 10) // Підписуємо стовпчики лише в коротких рядах
                        }

                        val lineDataSet = LineDataSet(lineEntries, "Прогноз (кВт)").apply {
                            color = AndroidColor.rgb(216, 67, 21)
                            lineWidth = 2.5f
                            setCircleColor(AndroidColor.rgb(191, 54, 12))
                            circleRadius = 3.5f
                            setDrawValues(false)
                            mode = LineDataSet.Mode.CUBIC_BEZIER
                        }

                        val barData = BarData(barDataSet).apply {
                            barWidth = 0.65f
                        }

                        val combinedData = CombinedData().apply {
                            setData(barData)
                            setData(LineData(lineDataSet))
                        }

                        // Лінії на осі Y позначають середнє й максимальне значення
                        chart.axisLeft.removeAllLimitLines()
                        val avgLine = LimitLine(state.averageKw, "Середнє: ${"%.0f".format(state.averageKw)}").apply {
                            lineWidth = 1.5f
                            enableDashedLine(10f, 8f, 0f)
                            lineColor = AndroidColor.rgb(25, 118, 210)
                            textColor = AndroidColor.rgb(25, 118, 210)
                            textSize = 10f
                        }
                        val peakLine = LimitLine(state.peakKw, "Пік: ${"%.0f".format(state.peakKw)}").apply {
                            lineWidth = 1.5f
                            enableDashedLine(12f, 6f, 0f)
                            lineColor = AndroidColor.rgb(211, 47, 47)
                            textColor = AndroidColor.rgb(211, 47, 47)
                            textSize = 10f
                        }
                        chart.axisLeft.addLimitLine(avgLine)
                        chart.axisLeft.addLimitLine(peakLine)

                        // Запас на осі X залишає крайні стовпчики видимими
                        chart.xAxis.axisMinimum = -0.5f
                        chart.xAxis.axisMaximum = points.size - 0.5f
                        chart.xAxis.valueFormatter = object : ValueFormatter() {
                            override fun getFormattedValue(value: Float): String {
                                val index = value.toInt()
                                return if (index in points.indices) points[index].label else ""
                            }
                        }

                        // Вибір стовпчика або точки лінії відкриває підказку для обох рядів
                        chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                            override fun onValueSelected(e: Entry?, h: Highlight?) {
                                val idx = e?.x?.toInt() ?: return
                                if (idx in points.indices) {
                                    selectedPoint = points[idx]
                                }
                            }

                            override fun onNothingSelected() {
                                selectedPoint = null
                            }
                        })

                        chart.data = combinedData
                        chart.fitScreen()
                        chart.animateY(600)
                        chart.invalidate()
                    }
                }
            )

            selectedPoint?.let { point ->
                Card(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = "Період або зона: ${point.label}",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "Модель: ${"%.1f".format(point.actualPowerKw)} кВт | Прогноз: ${"%.1f".format(point.forecastPowerKw)} кВт",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = { viewModel.refreshData() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Оновити дані")
        }
    }
}

@Composable
private fun SummaryMetricTile(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}