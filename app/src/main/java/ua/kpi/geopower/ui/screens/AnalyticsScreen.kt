package ua.kpi.geopower.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mikephil.charting.charts.CombinedChart
import com.github.mikephil.charting.components.LimitLine
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.CombinedData
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import ua.kpi.geopower.ui.components.MetricTile
import ua.kpi.geopower.ui.theme.GeoMineralTeal
import ua.kpi.geopower.viewmodel.AnalyticsChartPoint
import ua.kpi.geopower.viewmodel.AnalyticsInterval
import ua.kpi.geopower.viewmodel.AnalyticsMode
import ua.kpi.geopower.viewmodel.AnalyticsViewModel
import ua.kpi.geopower.viewmodel.HistoryTimeRange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    analyticsViewModel: AnalyticsViewModel
) {
    val state by analyticsViewModel.uiState.collectAsStateWithLifecycle()
    var selectedPoint by remember(state.dataVersion) { mutableStateOf<AnalyticsChartPoint?>(null) }

    val textColorArgb = MaterialTheme.colorScheme.onSurface.toArgb()
    val barColorArgb = MaterialTheme.colorScheme.primary.toArgb()
    val lineColorArgb = MaterialTheme.colorScheme.secondary.toArgb()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val modes = AnalyticsMode.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { analyticsViewModel.selectMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                    ) {
                        Text(mode.title, maxLines = 1)
                    }
                }
            }
        }

        if (state.mode == AnalyticsMode.ROOM_HISTORY) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Свердловина",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = state.selectedWellId == null,
                            onClick = { analyticsViewModel.selectWell(null) },
                            label = { Text("Усі свердловини") }
                        )
                        state.wells.forEach { well ->
                            FilterChip(
                                selected = state.selectedWellId == well.id,
                                onClick = { analyticsViewModel.selectWell(well.id) },
                                label = { Text(well.name) }
                            )
                        }
                    }
                }
            }

            item {
                val ranges = HistoryTimeRange.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ranges.forEachIndexed { idx, range ->
                        SegmentedButton(
                            selected = state.historyRange == range,
                            onClick = { analyticsViewModel.selectHistoryRange(range) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = ranges.size)
                        ) {
                            Text(range.title, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        } else {
            item {
                val entries = AnalyticsInterval.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    entries.forEachIndexed { idx, interval ->
                        SegmentedButton(
                            selected = state.interval == interval,
                            onClick = { analyticsViewModel.selectInterval(interval) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = entries.size)
                        ) {
                            Text(
                                text = if (interval == AnalyticsInterval.ZONES) "Зони" else interval.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile("Середнє", "${"%.0f".format(state.averageKw)} кВт", Modifier.weight(1f))
                MetricTile("Максимум", "${"%.0f".format(state.peakKw)} кВт", Modifier.weight(1f))
                MetricTile(
                    label = "Мінімум",
                    value = "${"%.0f".format(state.minKw)} кВт",
                    modifier = Modifier.weight(1f),
                    accentColor = GeoMineralTeal
                )
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                if (!state.hasData) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Немає збережених замірів за обраним фільтром",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Додайте замір у паспорті свердловини, змініть період або відкрийте режим «Демо та прогноз».",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val isRoom = state.mode == AnalyticsMode.ROOM_HISTORY
                    val barLegend = if (isRoom) "Замір (кВт)" else "Модель (кВт)"
                    val lineLegend = if (isRoom) "Тренд (кВт)" else "Прогноз (кВт)"

                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (isRoom) {
                                "Потужність за збереженими замірами (${state.recordCount})"
                            } else {
                                "Демонстраційна потужність: модель і прогноз"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Масштабування двома пальцями, прокрутка та вибір точок",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        AndroidView(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp),
                            factory = { ctx ->
                                CombinedChart(ctx).apply {
                                    description.isEnabled = false
                                    setDrawGridBackground(false)
                                    setDrawBarShadow(false)
                                    isHighlightFullBarEnabled = false
                                    setPinchZoom(true)
                                    isDragEnabled = true
                                    setScaleEnabled(true)
                                    drawOrder = arrayOf(
                                        CombinedChart.DrawOrder.BAR,
                                        CombinedChart.DrawOrder.LINE
                                    )
                                    axisRight.isEnabled = false
                                    xAxis.position = XAxis.XAxisPosition.BOTTOM
                                    xAxis.granularity = 1f
                                }
                            },
                            update = { chart ->
                                chart.setOnChartValueSelectedListener(object : OnChartValueSelectedListener {
                                    override fun onValueSelected(e: Entry?, h: Highlight?) {
                                        val idx = e?.x?.toInt() ?: return
                                        selectedPoint = state.points.getOrNull(idx)
                                    }

                                    override fun onNothingSelected() {
                                        selectedPoint = null
                                    }
                                })

                                val renderKey = Triple(state.dataVersion, textColorArgb, state.mode)
                                if (chart.tag == renderKey) return@AndroidView
                                chart.tag = renderKey

                                val labels = state.points.map { it.label }
                                val barEntries = state.points.mapIndexed { i, p -> BarEntry(i.toFloat(), p.actualPowerKw) }
                                val lineEntries = state.points.mapIndexed { i, p -> Entry(i.toFloat(), p.forecastPowerKw) }

                                val barDataSet = BarDataSet(barEntries, barLegend).apply {
                                    color = barColorArgb
                                    setDrawValues(false)
                                }
                                val lineDataSet = LineDataSet(lineEntries, lineLegend).apply {
                                    color = lineColorArgb
                                    setCircleColor(lineColorArgb)
                                    lineWidth = 2.8f
                                    circleRadius = 4f
                                    mode = LineDataSet.Mode.CUBIC_BEZIER
                                    setDrawValues(false)
                                }

                                val combinedData = CombinedData().apply {
                                    setData(BarData(barDataSet).apply { barWidth = 0.56f })
                                    setData(LineData(lineDataSet))
                                }

                                chart.xAxis.apply {
                                    valueFormatter = IndexAxisValueFormatter(labels)
                                    textColor = textColorArgb
                                    axisMinimum = -0.5f
                                    axisMaximum = (labels.size - 0.5f).coerceAtLeast(0.5f)
                                }

                                chart.axisLeft.apply {
                                    textColor = textColorArgb
                                    axisMinimum = 0f
                                    removeAllLimitLines()
                                    addLimitLine(
                                        LimitLine(state.averageKw, "Сер.: ${"%.0f".format(state.averageKw)}").apply {
                                            lineWidth = 1.5f
                                            enableDashedLine(10f, 8f, 0f)
                                            lineColor = AndroidColor.parseColor("#0F766E")
                                            textColor = textColorArgb
                                        }
                                    )
                                    addLimitLine(
                                        LimitLine(state.peakKw, "Макс.: ${"%.0f".format(state.peakKw)}").apply {
                                            lineWidth = 1.5f
                                            enableDashedLine(12f, 6f, 0f)
                                            lineColor = AndroidColor.parseColor("#DC2626")
                                            textColor = textColorArgb
                                        }
                                    )
                                }

                                chart.legend.textColor = textColorArgb
                                chart.data = combinedData
                                chart.fitScreen()
                                chart.animateY(420)
                                chart.invalidate()
                            }
                        )
                    }
                }
            }
        }

        selectedPoint?.let { pt ->
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Точка: ${pt.label}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        val extraMetrics = if (pt.temperatureC != null && pt.pressureBar != null) {
                            " • ${"%.1f".format(pt.temperatureC)} °C • ${"%.1f".format(pt.pressureBar)} бар"
                        } else ""
                        Text(
                            text = "Потужність: ${"%.1f".format(pt.actualPowerKw)} кВт • Лінія: ${"%.1f".format(pt.forecastPowerKw)} кВт$extraMetrics",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        if (state.mode == AnalyticsMode.DEMO_FORECAST) {
            item {
                OutlinedButton(
                    onClick = { analyticsViewModel.refreshDataset() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Оновити демонстраційні дані")
                }
            }
        }
    }
}