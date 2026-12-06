package ua.kpi.geopower.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ua.kpi.geopower.domain.GeothermalCalculator
import ua.kpi.geopower.domain.OperationalStatus
import ua.kpi.geopower.ui.theme.GeoMineralTeal
import ua.kpi.geopower.ui.theme.GeoTerracotta
import ua.kpi.geopower.ui.theme.StatusCriticalColor
import ua.kpi.geopower.ui.theme.StatusNormalColor
import ua.kpi.geopower.ui.theme.StatusWarningColor
import kotlin.math.cos
import kotlin.math.sin

fun OperationalStatus.toColor(): Color = when (this) {
    OperationalStatus.NORMAL -> StatusNormalColor
    OperationalStatus.WARNING -> StatusWarningColor
    OperationalStatus.CRITICAL -> StatusCriticalColor
}

@Composable
fun StatusBadge(
    status: OperationalStatus,
    modifier: Modifier = Modifier
) {
    val tint = status.toColor()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f))
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = tint,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1
            )
        }
    }
}

// Круговий індикатор відношення поточної потужності до максимальної.
@Composable
fun CircularUtilizationRing(
    percent: Double,
    color: Color,
    sizeDp: Dp = 54.dp
) {
    val animatedFraction by animateFloatAsState(
        targetValue = (percent / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "ring"
    )
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = Modifier.size(sizeDp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(sizeDp)) {
            val stroke = 5.5.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * animatedFraction,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            text = "${percent.toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

// Canvas плавно змінює довжину дуги відповідно до частки максимальної потужності.
@Composable
fun PowerSemiGaugeCanvas(
    currentKw: Double,
    maxKw: Double,
    statusColor: Color,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val fraction = if (maxKw > 0.0) (currentKw / maxKw).toFloat().coerceIn(0f, 1f) else 0f
    val animFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "semiGauge"
    )
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(165.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(
            modifier = Modifier
                .size(width = 250.dp, height = 145.dp)
                .align(Alignment.TopCenter)
        ) {
            val stroke = 16.dp.toPx()
            val diameter = size.width - stroke
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = trackColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = statusColor,
                startAngle = 180f,
                sweepAngle = 180f * animFraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            Text(
                text = "${"%.0f".format(currentKw)} кВт",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

enum class GaugePalette(
    val title: String,
    val ringColor: Color,
    val accelVectorColor: Color,
    val gyroVectorColor: Color
) {
    TERRACOTTA("Теракота", GeoTerracotta, Color(0xFFFF7043), Color(0xFF0F766E)),
    MINERAL("Бірюза", GeoMineralTeal, Color(0xFF26A69A), Color(0xFFFFB300)),
    EMERALD("Смарагд", Color(0xFF2E7D32), Color(0xFF43A047), Color(0xFF0288D1))
}

@Composable
fun GeothermalVectorGauge(
    accelX: Float,
    accelY: Float,
    gyroZ: Float,
    isAlert: Boolean,
    palette: GaugePalette = GaugePalette.TERRACOTTA,
    sizeDp: Dp = 210.dp,
    strokeWidthPx: Float = 8f,
    scaleMultiplier: Float = 1.0f,
    modifier: Modifier = Modifier
) {
    val animX by animateFloatAsState(
        targetValue = accelX,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "accelX"
    )
    val animY by animateFloatAsState(
        targetValue = accelY,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "accelY"
    )
    val animGyro by animateFloatAsState(
        targetValue = gyroZ,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "gyroZ"
    )

    val ringBase = if (isAlert) StatusCriticalColor else palette.ringColor
    val vectorColor = if (isAlert) StatusCriticalColor else palette.accelVectorColor

    Canvas(modifier = modifier.size(sizeDp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = (size.minDimension / 2f) * 0.88f

        listOf(1.0f, 0.66f, 0.33f).forEach { factor ->
            drawCircle(
                color = ringBase.copy(alpha = 0.25f),
                radius = maxRadius * factor,
                center = center,
                style = Stroke(width = 3f)
            )
        }

        drawLine(
            color = ringBase.copy(alpha = 0.32f),
            start = Offset(center.x - maxRadius, center.y),
            end = Offset(center.x + maxRadius, center.y),
            strokeWidth = 2f
        )
        drawLine(
            color = ringBase.copy(alpha = 0.32f),
            start = Offset(center.x, center.y - maxRadius),
            end = Offset(center.x, center.y + maxRadius),
            strokeWidth = 2f
        )

        val normScale = (maxRadius / 10f) * scaleMultiplier
        val targetX = (center.x - animX * normScale).coerceIn(center.x - maxRadius, center.x + maxRadius)
        val targetY = (center.y + animY * normScale).coerceIn(center.y - maxRadius, center.y + maxRadius)
        val accelEnd = Offset(targetX, targetY)

        drawLine(
            color = vectorColor,
            start = center,
            end = accelEnd,
            strokeWidth = strokeWidthPx,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = vectorColor,
            radius = strokeWidthPx * 1.4f,
            center = accelEnd
        )

        val gyroAngleRad = (animGyro * 0.9f).coerceIn(-2.8f, 2.8f)
        val gyroLen = maxRadius * 0.72f
        val gyroEnd = Offset(
            x = center.x + gyroLen * sin(gyroAngleRad),
            y = center.y - gyroLen * cos(gyroAngleRad)
        )
        drawLine(
            color = palette.gyroVectorColor,
            start = center,
            end = gyroEnd,
            strokeWidth = strokeWidthPx * 0.7f,
            cap = StrokeCap.Round
        )

        drawCircle(
            color = ringBase,
            radius = 8f,
            center = center
        )
    }
}

@Composable
fun GeothermalCalculatorDialog(
    onDismiss: () -> Unit
) {
    var flowInput by remember { mutableStateOf("25.0") }
    var wellTempInput by remember { mutableStateOf("205.0") }
    var reinjTempInput by remember { mutableStateOf("70.0") }
    var efficiencyInput by remember { mutableStateOf("15.0") }

    val flow = flowInput.replace(",", ".").toDoubleOrNull() ?: 0.0
    val wellTemp = wellTempInput.replace(",", ".").toDoubleOrNull() ?: 0.0
    val reinjTemp = reinjTempInput.replace(",", ".").toDoubleOrNull() ?: 70.0
    val eta = (efficiencyInput.replace(",", ".").toDoubleOrNull() ?: 15.0) / 100.0

    val resultKw = GeothermalCalculator.calculateElectricalPowerKw(
        flowRateKgS = flow,
        wellTempC = wellTemp,
        reinjectionTempC = reinjTemp,
        efficiency = eta
    )
    val thermalReserve = GeothermalCalculator.calculateThermalReserveC(wellTemp)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Калькулятор свердловини") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Формула: P = m · cₚ · (Tсв − Tзак) · η",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = flowInput,
                    onValueChange = { flowInput = it },
                    label = { Text("Витрата флюїду m (кг/с)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wellTempInput,
                    onValueChange = { wellTempInput = it },
                    label = { Text("Температура свердловини (°C)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reinjTempInput,
                        onValueChange = { reinjTempInput = it },
                        label = { Text("Температура закачування (°C)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = efficiencyInput,
                        onValueChange = { efficiencyInput = it },
                        label = { Text("ККД η (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Потужність: ${"%.1f".format(resultKw)} кВт (${"%.2f".format(resultKw / 1000.0)} МВт)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Тепловий запас до 235 °C: ${"%.1f".format(thermalReserve)} °C",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Готово") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрити") }
        }
    )
}