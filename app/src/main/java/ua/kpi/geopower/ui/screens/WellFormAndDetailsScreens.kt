package ua.kpi.geopower.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.location.LocationServices
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import ua.kpi.geopower.data.local.entity.GeothermalWellEntity
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.ui.components.MetricTile
import ua.kpi.geopower.ui.components.StatusBadge
import ua.kpi.geopower.viewmodel.WellsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DEFAULT_GEO_POINT = GeoPoint(48.441000, 22.718000)

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun WellFormScreen(
    wellsViewModel: WellsViewModel,
    editingWellId: Int?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val existingWell by remember(editingWellId) {
        if (editingWellId != null) wellsViewModel.observeWell(editingWellId)
        else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)

    var name by remember { mutableStateOf("") }
    var stationType by remember { mutableStateOf("Геотермальна") }
    var serviceStatus by remember { mutableStateOf("Активна") }
    var location by remember { mutableStateOf("48.441000, 22.718000") }
    var locationInputMode by remember { mutableIntStateOf(0) }
    var temperature by remember { mutableStateOf("195.0") }
    var pressure by remember { mutableStateOf("19.5") }
    var flowRate by remember { mutableStateOf("25.0") }
    var maxPower by remember { mutableStateOf("2600.0") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(existingWell) {
        if (existingWell != null && !initialized) {
            val w = existingWell!!
            name = w.name
            stationType = w.stationType
            serviceStatus = w.serviceStatus
            location = w.location
            temperature = w.temperatureC.toString()
            pressure = w.pressureBar.toString()
            flowRate = w.flowRateKgS.toString()
            maxPower = w.maxPowerKw.toString()
            initialized = true
        }
    }

    val fusedClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    val gpsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    location = GeothermalCalculator.formatCoordinates(loc.latitude, loc.longitude)
                }
            }
        }
    }

    val stationTypes = listOf("Геотермальна", "Бінарна ГЕОТЕС", "Парогідротермальна")
    val serviceStatuses = listOf("Активна", "На ремонті")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (editingWellId == null) "Нова свердловина" else "Редагувати свердловину") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; validationError = null },
                label = { Text("Назва свердловини (від 3 символів)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Тип установки:", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                stationTypes.forEach { t ->
                    FilterChip(
                        selected = stationType == t,
                        onClick = { stationType = t },
                        label = { Text(t, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                serviceStatuses.forEach { s ->
                    FilterChip(
                        selected = serviceStatus == s,
                        onClick = { serviceStatus = s },
                        label = { Text(s) }
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = locationInputMode == 0,
                    onClick = { locationInputMode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) { Text("Адреса або координати") }
                SegmentedButton(
                    selected = locationInputMode == 1,
                    onClick = { locationInputMode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) { Text("Вибрати на мапі") }
            }

            if (locationInputMode == 0) {
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Адреса або координати") },
                    supportingText = { Text("Наприклад: 48.206000, 22.644000") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                val parsed = GeothermalCalculator.parseCoordinates(location)
                val selectedPoint = if (parsed != null) GeoPoint(parsed.latitude, parsed.longitude) else DEFAULT_GEO_POINT

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            MapView(ctx).apply {
                                setTileSource(TileSourceFactory.MAPNIK)
                                setMultiTouchControls(true)
                                controller.setZoom(11.0)
                                controller.setCenter(selectedPoint)
                            }
                        },
                        update = { mapView ->
                            mapView.overlays.clear()
                            val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                                    location = GeothermalCalculator.formatCoordinates(p.latitude, p.longitude)
                                    return true
                                }
                                override fun longPressHelper(p: GeoPoint): Boolean = false
                            })
                            mapView.overlays.add(eventsOverlay)

                            val marker = Marker(mapView).apply {
                                position = selectedPoint
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                title = "Обрана точка"
                            }
                            mapView.overlays.add(marker)
                            mapView.controller.animateTo(selectedPoint)
                            mapView.invalidate()
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "GPS: $location",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                            == PackageManager.PERMISSION_GRANTED
                        ) {
                            fusedClient.lastLocation.addOnSuccessListener { loc ->
                                if (loc != null) {
                                    location = GeothermalCalculator.formatCoordinates(loc.latitude, loc.longitude)
                                }
                            }
                        } else {
                            gpsPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    }) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Мої координати")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = temperature,
                    onValueChange = { temperature = it },
                    label = { Text("Температура (°C)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = pressure,
                    onValueChange = { pressure = it },
                    label = { Text("Тиск (бар)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = flowRate,
                    onValueChange = { flowRate = it },
                    label = { Text("Витрата (кг/с)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maxPower,
                    onValueChange = { maxPower = it },
                    label = { Text("Макс. потужність (кВт)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            val previewPower = GeothermalCalculator.calculateElectricalPowerKw(
                flowRateKgS = flowRate.replace(",", ".").toDoubleOrNull() ?: 0.0,
                wellTempC = temperature.replace(",", ".").toDoubleOrNull() ?: 0.0
            )
            Text(
                text = "Розрахункова потужність: ${"%.1f".format(previewPower)} кВт",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )

            validationError?.let { err ->
                Text(text = err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    val tempVal = temperature.replace(",", ".").toDoubleOrNull()
                    val pressVal = pressure.replace(",", ".").toDoubleOrNull()
                    val flowVal = flowRate.replace(",", ".").toDoubleOrNull()
                    val maxVal = maxPower.replace(",", ".").toDoubleOrNull()

                    when {
                        name.trim().length < 3 -> validationError = "Назва має містити щонайменше 3 символи"
                        location.isBlank() -> validationError = "Вкажіть адресу або GPS-координати"
                        tempVal == null || tempVal !in 71.0..350.0 -> validationError = "Температура має бути від 71 до 350 °C"
                        pressVal == null || pressVal !in 1.0..60.0 -> validationError = "Тиск має бути від 1 до 60 бар"
                        flowVal == null || flowVal !in 0.5..500.0 -> validationError = "Витрата флюїду має бути від 0,5 до 500 кг/с"
                        maxVal == null || maxVal <= 0.0 -> validationError = "Максимальна потужність має бути більшою за 0 кВт"
                        else -> {
                            val calculatedKw = GeothermalCalculator.calculateElectricalPowerKw(flowVal, tempVal)
                            wellsViewModel.saveWell(
                                GeothermalWellEntity(
                                    id = editingWellId ?: 0,
                                    name = name.trim(),
                                    stationType = stationType,
                                    location = location.trim(),
                                    temperatureC = tempVal,
                                    pressureBar = pressVal,
                                    flowRateKgS = flowVal,
                                    currentPowerKw = calculatedKw,
                                    maxPowerKw = maxVal,
                                    serviceStatus = serviceStatus
                                ),
                                onSuccess = onBack
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Зберегти свердловину")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WellDetailsScreen(
    wellId: Int,
    wellsViewModel: WellsViewModel,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onEditClick: (Int) -> Unit
) {
    val well by remember(wellId) { wellsViewModel.observeWell(wellId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val telemetryList by remember(wellId) { wellsViewModel.observeTelemetry(wellId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val extra by wellsViewModel.detailsExtra.collectAsStateWithLifecycle()

    var showAddReadingDialog by remember { mutableStateOf(false) }

    LaunchedEffect(wellId) {
        wellsViewModel.loadWellAnalytics(wellId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(well?.name ?: "Деталі свердловини") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { showAddReadingDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Додати замір")
                    }
                    if (isAdmin && well != null) {
                        IconButton(onClick = { onEditClick(well!!.id) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Редагувати")
                        }
                        IconButton(onClick = { wellsViewModel.deleteWell(well!!, onDeleted = onBack) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Видалити")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val currentWell = well
        if (currentWell == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val timeFormat = remember { SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()) }
        val coords = GeothermalCalculator.parseCoordinates(currentWell.location)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            extra.message?.let { okMsg ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = okMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { wellsViewModel.clearDetailsMessages() }) { Text("ОК") }
                        }
                    }
                }
            }

            extra.errorMessage?.let { errMsg ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { wellsViewModel.clearDetailsMessages() }) { Text("ОК") }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${currentWell.stationType} • ${currentWell.serviceStatus}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            StatusBadge(status = currentWell.operationalStatus)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricTile("Температура", "${"%.1f".format(currentWell.temperatureC)} °C", Modifier.weight(1f))
                            MetricTile("Тиск пари", "${"%.1f".format(currentWell.pressureBar)} бар", Modifier.weight(1f))
                            MetricTile("Потужність", "${"%.0f".format(currentWell.currentPowerKw)} кВт", Modifier.weight(1f))
                        }
                        Text(
                            text = "Місце: ${currentWell.location} | Витрата: ${"%.1f".format(currentWell.flowRateKgS)} кг/с | КВП: ${"%.1f".format(currentWell.utilizationPercent)}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (coords != null) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                MapView(ctx).apply {
                                    setTileSource(TileSourceFactory.MAPNIK)
                                    setMultiTouchControls(false)
                                    val pt = GeoPoint(coords.latitude, coords.longitude)
                                    controller.setZoom(13.0)
                                    controller.setCenter(pt)
                                    val m = Marker(this).apply {
                                        position = pt
                                        title = currentWell.name
                                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                    }
                                    overlays.add(m)
                                }
                            }
                        )
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Середні показники за замірами",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Середня температура: ${extra.avgTemperatureC?.let { "${"%.1f".format(it)} °C" } ?: "—"}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Середня потужність: ${extra.avgPowerKw?.let { "${"%.1f".format(it)} кВт" } ?: "—"}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Демонстраційний прогноз на 7 днів",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (extra.isForecastLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        } else if (extra.forecasts.isEmpty()) {
                            Text(
                                text = extra.errorMessage ?: "Не вдалося отримати прогноз",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            extra.forecasts.forEach { f ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(f.dayLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${"%.0f".format(f.predictedPowerKw)} кВт • ${"%.1f".format(f.expectedTempC)} °C • ${"%.1f".format(f.expectedPressureBar)} бар",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Історія замірів (${telemetryList.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { showAddReadingDialog = true }) {
                        Text("Додати замір")
                    }
                }
            }

            items(telemetryList, key = { it.id }) { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${"%.1f".format(item.powerKw)} кВт • ${"%.1f".format(item.temperatureC)} °C • ${"%.1f".format(item.pressureBar)} бар",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Витрата: ${"%.1f".format(item.flowRateKgS)} кг/с • ${timeFormat.format(Date(item.timestampMs))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { wellsViewModel.deleteTelemetryReading(item) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Видалити замір",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddReadingDialog) {
        var tempIn by remember { mutableStateOf(well?.temperatureC?.toString() ?: "200.0") }
        var pressIn by remember { mutableStateOf(well?.pressureBar?.toString() ?: "20.0") }
        var flowIn by remember { mutableStateOf(well?.flowRateKgS?.toString() ?: "25.0") }
        var dialogError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddReadingDialog = false },
            title = { Text("Новий замір") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tempIn,
                        onValueChange = { tempIn = it; dialogError = null },
                        label = { Text("Температура (71–350 °C)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = pressIn,
                        onValueChange = { pressIn = it; dialogError = null },
                        label = { Text("Тиск пари (1–60 бар)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = flowIn,
                        onValueChange = { flowIn = it; dialogError = null },
                        label = { Text("Витрата флюїду (0,5–500 кг/с)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    HorizontalDivider()
                    val previewKw = GeothermalCalculator.calculateElectricalPowerKw(
                        flowIn.replace(",", ".").toDoubleOrNull() ?: 0.0,
                        tempIn.replace(",", ".").toDoubleOrNull() ?: 0.0
                    )
                    Text(
                        text = "Розрахункова потужність: ${"%.1f".format(previewKw)} кВт",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    dialogError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val t = tempIn.replace(",", ".").toDoubleOrNull()
                    val p = pressIn.replace(",", ".").toDoubleOrNull()
                    val f = flowIn.replace(",", ".").toDoubleOrNull()
                    val error = wellsViewModel.validateTelemetryParameters(t, p, f)
                    if (error != null) {
                        dialogError = error
                    } else {
                        wellsViewModel.addTelemetryReading(wellId, t, p, f) {
                            showAddReadingDialog = false
                        }
                    }
                }) { Text("Зберегти") }
            },
            dismissButton = {
                TextButton(onClick = { showAddReadingDialog = false }) { Text("Скасувати") }
            }
        )
    }
}