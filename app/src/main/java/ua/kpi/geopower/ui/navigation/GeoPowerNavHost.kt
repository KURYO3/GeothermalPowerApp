package ua.kpi.geopower.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import ua.kpi.geopower.data.local.AppThemeMode
import ua.kpi.geopower.ui.screens.AnalyticsScreen
import ua.kpi.geopower.ui.screens.AuthScreen
import ua.kpi.geopower.ui.screens.DashboardScreen
import ua.kpi.geopower.ui.screens.DiagnosticsScreen
import ua.kpi.geopower.ui.screens.LiveTelemetryScreen
import ua.kpi.geopower.ui.screens.ProfileAndLogsScreen
import ua.kpi.geopower.ui.screens.WellDetailsScreen
import ua.kpi.geopower.ui.screens.WellFormScreen
import ua.kpi.geopower.ui.screens.WellsMapScreen
import ua.kpi.geopower.ui.screens.WellsScreen
import ua.kpi.geopower.ui.theme.GeoSlateHero
import ua.kpi.geopower.ui.theme.GeoTerracotta
import ua.kpi.geopower.viewmodel.AnalyticsViewModel
import ua.kpi.geopower.viewmodel.AuthViewModel
import ua.kpi.geopower.viewmodel.DiagnosticsViewModel
import ua.kpi.geopower.viewmodel.GeoPowerViewModelFactory
import ua.kpi.geopower.viewmodel.LiveTelemetryViewModel
import ua.kpi.geopower.viewmodel.WellsViewModel

object AppRoutes {
    const val AUTH = "auth"
    const val MAIN = "main"
    const val WELL_FORM = "well_form"
    const val WELL_DETAILS = "well_details"
}

enum class DrawerSection(val title: String, val icon: ImageVector) {
    DASHBOARD("Панель моніторингу", Icons.Default.Dashboard),
    WELLS("Свердловини", Icons.Default.Bolt),
    MAP("Мапа свердловин", Icons.Default.Map),
    LIVE("Телеметрія", Icons.Default.WifiTethering),
    ANALYTICS("Аналітика", Icons.AutoMirrored.Filled.ShowChart),
    DIAGNOSTICS("Діагностика і тривоги", Icons.Default.Sensors),
    PROFILE("Профіль і журнал", Icons.Default.Person)
}

@Composable
fun GeoPowerNavHost(
    factory: GeoPowerViewModelFactory,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit
) {
    val navController = rememberNavController()

    val authViewModel: AuthViewModel = viewModel(factory = factory)
    val wellsViewModel: WellsViewModel = viewModel(factory = factory)
    val liveTelemetryViewModel: LiveTelemetryViewModel = viewModel(factory = factory)
    val analyticsViewModel: AnalyticsViewModel = viewModel(factory = factory)
    val diagnosticsViewModel: DiagnosticsViewModel = viewModel(factory = factory)

    val session by authViewModel.session.collectAsStateWithLifecycle()

    LaunchedEffect(session.isAuthenticated) {
        val currentRoute = navController.currentDestination?.route
        if (session.isAuthenticated && currentRoute == AppRoutes.AUTH) {
            navController.navigate(AppRoutes.MAIN) {
                popUpTo(AppRoutes.AUTH) { inclusive = true }
            }
        } else if (!session.isAuthenticated && currentRoute != null && currentRoute != AppRoutes.AUTH) {
            navController.navigate(AppRoutes.AUTH) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = if (session.isAuthenticated) AppRoutes.MAIN else AppRoutes.AUTH
    ) {
        composable(AppRoutes.AUTH) {
            AuthScreen(authViewModel = authViewModel)
        }

        composable(AppRoutes.MAIN) {
            MainDrawerShell(
                authViewModel = authViewModel,
                wellsViewModel = wellsViewModel,
                liveTelemetryViewModel = liveTelemetryViewModel,
                analyticsViewModel = analyticsViewModel,
                diagnosticsViewModel = diagnosticsViewModel,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                onOpenWellForm = { id ->
                    val route = if (id != null) "${AppRoutes.WELL_FORM}?wellId=$id" else AppRoutes.WELL_FORM
                    navController.navigate(route)
                },
                onOpenWellDetails = { id ->
                    navController.navigate("${AppRoutes.WELL_DETAILS}/$id")
                }
            )
        }

        composable(
            route = "${AppRoutes.WELL_FORM}?wellId={wellId}",
            arguments = listOf(
                navArgument("wellId") {
                    type = NavType.IntType
                    defaultValue = -1
                }
            )
        ) { entry ->
            val argId = entry.arguments?.getInt("wellId") ?: -1
            WellFormScreen(
                wellsViewModel = wellsViewModel,
                editingWellId = argId.takeIf { it > 0 },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "${AppRoutes.WELL_DETAILS}/{wellId}",
            arguments = listOf(navArgument("wellId") { type = NavType.IntType })
        ) { entry ->
            val wellId = entry.arguments?.getInt("wellId") ?: return@composable
            WellDetailsScreen(
                wellId = wellId,
                wellsViewModel = wellsViewModel,
                isAdmin = session.isAdmin,
                onBack = { navController.popBackStack() },
                onEditClick = { id -> navController.navigate("${AppRoutes.WELL_FORM}?wellId=$id") }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainDrawerShell(
    authViewModel: AuthViewModel,
    wellsViewModel: WellsViewModel,
    liveTelemetryViewModel: LiveTelemetryViewModel,
    analyticsViewModel: AnalyticsViewModel,
    diagnosticsViewModel: DiagnosticsViewModel,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onOpenWellForm: (Int?) -> Unit,
    onOpenWellDetails: (Int) -> Unit
) {
    val session by authViewModel.session.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var currentSectionName by rememberSaveable { mutableStateOf(DrawerSection.DASHBOARD.name) }
    val currentSection = DrawerSection.entries.find { it.name == currentSectionName } ?: DrawerSection.DASHBOARD

    fun navigateTo(section: DrawerSection) {
        currentSectionName = section.name
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        // На мапі вимикаємо жест відкриття меню, щоб він не заважав перетягуванню.
        gesturesEnabled = currentSection != DrawerSection.MAP,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GeoSlateHero)
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = GeoTerracotta,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.LocalFireDepartment,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "GeoPower Monitor",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${session.username.ifBlank { "Оператор" }} • ${session.role}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                        Text(
                            text = "${session.shiftNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    DrawerSection.entries.forEach { section ->
                        NavigationDrawerItem(
                            label = { Text(section.title) },
                            icon = { Icon(section.icon, contentDescription = null) },
                            selected = currentSection == section,
                            onClick = { navigateTo(section) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp))

                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Тема інтерфейсу",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    label = { Text(mode.title, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = currentSection.title,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Меню навігації")
                        }
                    },
                    actions = {
                        AssistChip(
                            onClick = { currentSectionName = DrawerSection.PROFILE.name },
                            label = { Text(session.role) },
                            modifier = Modifier.padding(end = 10.dp)
                        )
                    }
                )
            }
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding)) {
                when (currentSection) {
                    DrawerSection.DASHBOARD -> DashboardScreen(
                        operatorName = session.username,
                        shiftLabel = session.shiftNumber,
                        wellsViewModel = wellsViewModel,
                        diagnosticsViewModel = diagnosticsViewModel,
                        onOpenWells = { currentSectionName = DrawerSection.WELLS.name },
                        onOpenMap = { currentSectionName = DrawerSection.MAP.name },
                        onOpenLive = { currentSectionName = DrawerSection.LIVE.name },
                        onOpenAnalytics = { currentSectionName = DrawerSection.ANALYTICS.name },
                        onOpenDiagnostics = { currentSectionName = DrawerSection.DIAGNOSTICS.name },
                        onOpenWellDetails = onOpenWellDetails
                    )

                    DrawerSection.WELLS -> WellsScreen(
                        wellsViewModel = wellsViewModel,
                        isAdmin = session.isAdmin,
                        onAddWellClick = { onOpenWellForm(null) },
                        onOpenDetails = onOpenWellDetails,
                        onShowOnMap = { currentSectionName = DrawerSection.MAP.name }
                    )

                    DrawerSection.MAP -> WellsMapScreen(
                        wellsViewModel = wellsViewModel,
                        onOpenDetails = onOpenWellDetails
                    )

                    DrawerSection.LIVE -> LiveTelemetryScreen(
                        liveViewModel = liveTelemetryViewModel
                    )

                    DrawerSection.ANALYTICS -> AnalyticsScreen(
                        analyticsViewModel = analyticsViewModel
                    )

                    DrawerSection.DIAGNOSTICS -> DiagnosticsScreen(
                        diagnosticsViewModel = diagnosticsViewModel
                    )

                    DrawerSection.PROFILE -> ProfileAndLogsScreen(
                        authViewModel = authViewModel,
                        wellsViewModel = wellsViewModel,
                        themeMode = themeMode,
                        onThemeModeChange = onThemeModeChange
                    )
                }
            }
        }
    }
}