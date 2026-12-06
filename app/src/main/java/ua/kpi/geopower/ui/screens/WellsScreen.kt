package ua.kpi.geopower.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.ui.components.CircularUtilizationRing
import ua.kpi.geopower.ui.components.GeothermalCalculatorDialog
import ua.kpi.geopower.ui.components.StatusBadge
import ua.kpi.geopower.ui.components.toColor
import ua.kpi.geopower.viewmodel.WellSortField
import ua.kpi.geopower.viewmodel.WellsViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WellsScreen(
    wellsViewModel: WellsViewModel,
    isAdmin: Boolean,
    onAddWellClick: () -> Unit,
    onOpenDetails: (Int) -> Unit,
    onShowOnMap: (Int) -> Unit
) {
    val state by wellsViewModel.uiState.collectAsStateWithLifecycle()
    var showFilterSheet by remember { mutableStateOf(false) }
    var showCalculator by remember { mutableStateOf(false) }

    val activeFilterCount = listOfNotNull(
        state.criteria.statusFilter,
        state.criteria.typeFilter
    ).size
    val stationTypes = listOf("Геотермальна", "Бінарна ГЕОТЕС", "Парогідротермальна")

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 86.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.criteria.query,
                        onValueChange = { wellsViewModel.onQueryChange(it) },
                        placeholder = { Text("Пошук свердловини...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.criteria.query.isNotEmpty()) {
                                IconButton(onClick = { wellsViewModel.onQueryChange("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Очистити")
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )

                    BadgedBox(
                        badge = {
                            if (activeFilterCount > 0) {
                                Badge { Text("$activeFilterCount") }
                            }
                        }
                    ) {
                        FilledTonalIconButton(onClick = { showFilterSheet = true }) {
                            Icon(Icons.Default.Tune, contentDescription = "Фільтри та сортування")
                        }
                    }

                    FilledTonalIconButton(onClick = { showCalculator = true }) {
                        Icon(Icons.Default.Calculate, contentDescription = "Калькулятор")
                    }
                }
            }

            if (state.isSyncing) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Показано ${state.wells.size} із ${state.totalCount} • Сортування: ${state.criteria.sortField.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (activeFilterCount > 0 || state.criteria.query.isNotEmpty()) {
                            TextButton(onClick = { wellsViewModel.resetFilters() }) {
                                Text("Скинути")
                            }
                        }
                        IconButton(onClick = { wellsViewModel.syncFromApi() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Синхронізувати")
                        }
                    }
                }
            }

            state.bannerMessage?.let { msg ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { wellsViewModel.clearBanner() }) { Text("ОК") }
                        }
                    }
                }
            }

            if (state.wells.isEmpty() && !state.isSyncing) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Свердловин за запитом не знайдено", fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = { wellsViewModel.resetFilters() }) {
                                Text("Скинути фільтри")
                            }
                        }
                    }
                }
            }

            items(state.wells, key = { it.id }) { well ->
                val isExpanded = state.selectedWellId == well.id
                WellRegistryCard(
                    well = well,
                    isExpanded = isExpanded,
                    onClick = { wellsViewModel.selectWell(if (isExpanded) null else well.id) },
                    onShowOnMap = {
                        wellsViewModel.selectWell(well.id)
                        onShowOnMap(well.id)
                    },
                    onOpenDetails = { onOpenDetails(well.id) }
                )
            }
        }

        if (isAdmin) {
            FloatingActionButton(
                onClick = onAddWellClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Додати свердловину")
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Фільтри та сортування",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text("Експлуатаційний стан", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.criteria.statusFilter == null,
                        onClick = { wellsViewModel.onStatusFilterChange(null) },
                        label = { Text("Усі (${state.totalCount})") }
                    )
                    OperationalStatus.entries.forEach { st ->
                        val cnt = state.statusCounts[st] ?: 0
                        FilterChip(
                            selected = state.criteria.statusFilter == st,
                            onClick = {
                                wellsViewModel.onStatusFilterChange(
                                    if (state.criteria.statusFilter == st) null else st
                                )
                            },
                            label = { Text("${st.label} ($cnt)") }
                        )
                    }
                }

                Text("Тип установки", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.criteria.typeFilter == null,
                        onClick = { wellsViewModel.onTypeFilterChange(null) },
                        label = { Text("Будь-який") }
                    )
                    stationTypes.forEach { t ->
                        FilterChip(
                            selected = state.criteria.typeFilter == t,
                            onClick = {
                                wellsViewModel.onTypeFilterChange(
                                    if (state.criteria.typeFilter == t) null else t
                                )
                            },
                            label = { Text(t) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Сортування", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { wellsViewModel.toggleSortDirection() }) {
                        Icon(
                            imageVector = if (state.criteria.ascending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (state.criteria.ascending) "За зростанням" else "За спаданням")
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WellSortField.entries.forEach { field ->
                        FilterChip(
                            selected = state.criteria.sortField == field,
                            onClick = { wellsViewModel.onSortFieldChange(field) },
                            label = { Text(field.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { wellsViewModel.resetFilters() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Скинути") }
                    Button(
                        onClick = { showFilterSheet = false },
                        modifier = Modifier.weight(1f)
                    ) { Text("Застосувати") }
                }
            }
        }
    }

    if (showCalculator) {
        GeothermalCalculatorDialog(onDismiss = { showCalculator = false })
    }
}

@Composable
private fun WellRegistryCard(
    well: GeothermalWellEntity,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onShowOnMap: () -> Unit,
    onOpenDetails: () -> Unit
) {
    val status = well.operationalStatus
    val statusColor = status.toColor()
    val reserve = GeothermalCalculator.calculateThermalReserveC(well.temperatureC)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = if (isExpanded) statusColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .fillMaxHeight()
                        .background(statusColor)
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = well.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            StatusBadge(status = status)
                        }
                        Text(
                            text = "${well.stationType} • ${well.serviceStatus}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${"%.0f".format(well.currentPowerKw)} / ${"%.0f".format(well.maxPowerKw)} кВт  •  ${"%.1f".format(well.temperatureC)} °C  •  ${"%.1f".format(well.pressureBar)} бар",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = well.location,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    CircularUtilizationRing(
                        percent = well.utilizationPercent,
                        color = statusColor
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.padding(start = 18.dp, end = 14.dp, bottom = 12.dp)) {
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("ID: #${well.id}", style = MaterialTheme.typography.labelMedium)
                        Text("Витрата: ${"%.1f".format(well.flowRateKgS)} кг/с", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "Запас до 235 °C: ${"%.1f".format(reserve)} °C",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (reserve < 0) statusColor else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onShowOnMap,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("На мапі")
                        }
                        Button(
                            onClick = onOpenDetails,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Паспорт свердловини")
                        }
                    }
                }
            }
        }
    }
}