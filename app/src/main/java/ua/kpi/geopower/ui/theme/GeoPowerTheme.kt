package ua.kpi.geopower.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ua.kpi.geopower.data.local.AppThemeMode

// Палітра теми GeoPower.
val GeoTerracotta = Color(0xFFC84B24)
val GeoTerracottaLight = Color(0xFFFF8A65)
val GeoMineralTeal = Color(0xFF0F766E)
val GeoMineralTealLight = Color(0xFF4DB6AC)
val GeoSlateHero = Color(0xFF1E2930)
val GeoSlateHeroDark = Color(0xFF141C21)

val StatusNormalColor = Color(0xFF1B8A5A)
val StatusWarningColor = Color(0xFFD97706)
val StatusCriticalColor = Color(0xFFDC2626)

private val LightMineralColors = lightColorScheme(
    primary = GeoTerracotta,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4D9),
    onPrimaryContainer = Color(0xFF4A1606),
    secondary = GeoMineralTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0F0EC),
    onSecondaryContainer = Color(0xFF063A36),
    tertiary = GeoSlateHero,
    onTertiary = Color.White,
    background = Color(0xFFF6F3EE),
    onBackground = Color(0xFF1C2327),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C2327),
    surfaceVariant = Color(0xFFECE7DF),
    onSurfaceVariant = Color(0xFF556066),
    outline = Color(0xFFD5CEC4),
    outlineVariant = Color(0xFFE3DDD4),
    error = StatusCriticalColor
)

private val DarkBasaltColors = darkColorScheme(
    primary = GeoTerracottaLight,
    onPrimary = Color(0xFF4A1404),
    primaryContainer = Color(0xFF6B2510),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = GeoMineralTealLight,
    onSecondary = Color(0xFF003731),
    secondaryContainer = Color(0xFF0B4F49),
    onSecondaryContainer = Color(0xFFC2F0EA),
    tertiary = Color(0xFFFFB74D),
    onTertiary = Color(0xFF3E2200),
    background = Color(0xFF121619),
    onBackground = Color(0xFFE8E4DE),
    surface = Color(0xFF1B2226),
    onSurface = Color(0xFFE8E4DE),
    surfaceVariant = Color(0xFF252E34),
    onSurfaceVariant = Color(0xFFA7B3BA),
    outline = Color(0xFF3A464D),
    outlineVariant = Color(0xFF2C363C),
    error = Color(0xFFFF7B7B)
)

@Composable
fun GeoPowerTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (useDark) DarkBasaltColors else LightMineralColors,
        content = content
    )
}