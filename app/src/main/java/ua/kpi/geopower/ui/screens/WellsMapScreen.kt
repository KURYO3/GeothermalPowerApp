package ua.kpi.geopower.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.ui.components.StatusBadge
import ua.kpi.geopower.ui.components.toColor
import ua.kpi.geopower.viewmodel.WellsViewModel

private val UKRAINE_DEFAULT_CENTER = GeoPoint(48.620800, 24.500000)

private class MapViewHolder(var mapView: MapView? = null)

@SuppressLint("MissingPermission")
@Composable
fun WellsMapScreen(
    wellsViewModel: WellsViewModel,
    onOpenDetails: (Int) -> Unit
) {
    val context = LocalContext.current
    val state by wellsViewModel.uiState.collectAsStateWithLifecycle()
    val carouselState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val mapHolder = remember { MapViewHolder() }
    var userLocation by remember { mutableStateOf<GeoPoint?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    val fusedClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    fun fetchUserGps() {
        fusedClient.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                val pt = GeoPoint(loc.latitude, loc.longitude)
                userLocation = pt
                mapHolder.mapView?.controller?.animateTo(pt)
                mapHolder.mapView?.controller?.setZoom(12.0)
                infoMessage = "GPS: ${GeothermalCalculator.formatCoordinates(loc.latitude, loc.longitude)}"
            } else {
                infoMessage = "Місцезнаходження пристрою недоступне."
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) fetchUserGps() else infoMessage = "Дозвіл на геолокацію не надано"
    }

    val mappedWells = remember(state.wells) {
        state.wells.mapNotNull { well ->
            GeothermalCalculator.parseCoordinates(well.location)?.let { coords ->
                well to GeoPoint(coords.latitude, coords.longitude)
            }
        }
    }

    LaunchedEffect(mappedWells, state.selectedWellId) {
        val selected = mappedWells.find { it.first.id == state.selectedWellId }
        if (selected != null) {
            mapHolder.mapView?.controller?.animateTo(selected.second)
            mapHolder.mapView?.controller?.setZoom(11.5)
        }
    }

    val overlaySignature = remember(mappedWells, state.selectedWellId, userLocation) {
        Triple(
            mappedWells.map { (w, pt) ->
                "${w.id}|${w.name}|${w.stationType}|${pt.latitude}|${pt.longitude}|" +
                        "${w.operationalStatus}|${w.currentPowerKw}|${w.temperatureC}|${w.serviceStatus}"
            },
            state.selectedWellId,
            userLocation?.let { "${it.latitude},${it.longitude}" }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // osmdroid показує тайли OpenStreetMap та маркери свердловин.
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    controller.setZoom(7.2)
                    controller.setCenter(UKRAINE_DEFAULT_CENTER)
                    onResume()
                    mapHolder.mapView = this
                }
            },
            onRelease = { mapView ->
                mapView.onPause()
                mapView.onDetach()
                if (mapHolder.mapView === mapView) mapHolder.mapView = null
            },
            update = { mapView ->
                if (mapView.tag == overlaySignature) return@AndroidView
                mapView.tag = overlaySignature

                mapView.overlays.clear()

                mappedWells.forEach { (well, point) ->
                    val isSelected = well.id == state.selectedWellId
                    val colorInt = well.operationalStatus.toColor().toArgb()
                    val markerDrawable = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(colorInt)
                        setStroke(if (isSelected) 7 else 4, android.graphics.Color.WHITE)
                        val px = if (isSelected) 50 else 38
                        setSize(px, px)
                    }

                    val marker = Marker(mapView).apply {
                        position = point
                        title = well.name
                        snippet = "${well.stationType} • ${"%.0f".format(well.currentPowerKw)} кВт • ${"%.1f".format(well.temperatureC)} °C"
                        icon = markerDrawable
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        setOnMarkerClickListener { m, _ ->
                            wellsViewModel.selectWell(well.id)
                            m.showInfoWindow()
                            val idx = state.wells.indexOfFirst { it.id == well.id }
                            if (idx >= 0) {
                                scope.launch { carouselState.animateScrollToItem(idx) }
                            }
                            true
                        }
                    }
                    mapView.overlays.add(marker)
                    if (isSelected) marker.showInfoWindow()
                }

                userLocation?.let { pt ->
                    val userDrawable = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(0xFF0F766E.toInt())
                        setStroke(5, android.graphics.Color.WHITE)
                        setSize(40, 40)
                    }
                    val userMarker = Marker(mapView).apply {
                        position = pt
                        title = "Ваше місцезнаходження"
                        icon = userDrawable
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    }
                    mapView.overlays.add(userMarker)
                }

                mapView.invalidate()
            }
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = state.criteria.statusFilter == null,
                    onClick = { wellsViewModel.onStatusFilterChange(null) },
                    label = { Text("Усі (${mappedWells.size}/${state.totalCount})") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                    )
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
                        label = { Text("${st.label} ($cnt)") },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        )
                    )
                }
            }

            infoMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shadowElevation = 2.dp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallFloatingActionButton(
                onClick = {
                    if (mappedWells.size >= 2) {
                        val box = BoundingBox.fromGeoPointsSafe(mappedWells.map { it.second })
                        mapHolder.mapView?.zoomToBoundingBox(box, true, 100)
                    } else if (mappedWells.size == 1) {
                        mapHolder.mapView?.controller?.animateTo(mappedWells.first().second)
                        mapHolder.mapView?.controller?.setZoom(12.0)
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Icon(Icons.Default.CropFree, contentDescription = "Показати всі")
            }

            SmallFloatingActionButton(
                onClick = {
                    val hasFine = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasFine) {
                        fetchUserGps()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Моє місцезнаходження")
            }
        }

        LazyRow(
            state = carouselState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(state.wells, key = { _, w -> w.id }) { _, well ->
                val isSelected = well.id == state.selectedWellId
                val hasGps = GeothermalCalculator.parseCoordinates(well.location) != null

                Surface(
                    modifier = Modifier
                        .width(276.dp)
                        .clickable {
                            wellsViewModel.selectWell(well.id)
                            val coords = GeothermalCalculator.parseCoordinates(well.location)
                            if (coords != null) {
                                mapHolder.mapView?.controller?.animateTo(GeoPoint(coords.latitude, coords.longitude))
                                mapHolder.mapView?.controller?.setZoom(12.0)
                                infoMessage = null
                            } else {
                                infoMessage = "«${well.name}» має адресу без координат"
                            }
                        },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = if (isSelected) 6.dp else 3.dp,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = well.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            StatusBadge(status = well.operationalStatus)
                        }

                        Text(
                            text = "${"%.0f".format(well.currentPowerKw)} / ${"%.0f".format(well.maxPowerKw)} кВт  •  ${"%.1f".format(well.temperatureC)} °C",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${if (hasGps) "Координати" else "Адреса"}: ${well.location}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onOpenDetails(well.id) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Паспорт свердловини",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}