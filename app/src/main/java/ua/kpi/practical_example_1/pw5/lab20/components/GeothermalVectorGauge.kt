package ua.kpi.practical_example_1.pw5.lab20.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Canvas малює дугу модуля прискорення XY і стрілки прискорення та кутової швидкості
@Composable
fun GeothermalVectorGauge(
    accelX: Float,
    accelY: Float,
    gyroZ: Float,
    tiltMagnitude: Float,
    accelVectorColor: Color,
    gyroVectorColor: Color,
    arcColor: Color,
    scale: Float = 1.0f,
    strokeWidthPx: Float = 8f,
    showGrid: Boolean = true,
    modifier: Modifier = Modifier.size(250.dp)
) {
    // Анімуємо перехід між сусідніми показниками
    val animX by animateFloatAsState(
        targetValue = accelX,
        animationSpec = tween(durationMillis = 120),
        label = "accelX"
    )
    val animY by animateFloatAsState(
        targetValue = accelY,
        animationSpec = tween(durationMillis = 120),
        label = "accelY"
    )
    val animGyro by animateFloatAsState(
        targetValue = gyroZ,
        animationSpec = tween(durationMillis = 120),
        label = "gyroZ"
    )
    val animTilt by animateFloatAsState(
        targetValue = tiltMagnitude,
        animationSpec = tween(durationMillis = 150),
        label = "tilt"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = (size.minDimension / 2f) - strokeWidthPx - 8f

        val arcSize = Size(outerRadius * 2f, outerRadius * 2f)
        val arcTopLeft = Offset(center.x - outerRadius, center.y - outerRadius)

        drawArc(
            color = Color.LightGray.copy(alpha = 0.35f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokeWidthPx * 1.4f)
        )

        // Дуга відображає модуль прискорення XY від 0 до 12 м/с² на шкалі від 0 до 360°
        val sweepAngle = ((animTilt / 12f) * 360f).coerceIn(0f, 360f)
        drawArc(
            color = arcColor,
            startAngle = -90f,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokeWidthPx * 1.4f, cap = StrokeCap.Round)
        )

        val innerRadius = outerRadius * 0.82f
        if (showGrid) {
            drawCircle(
                color = Color.Gray.copy(alpha = 0.25f),
                radius = innerRadius,
                center = center,
                style = Stroke(width = 2f)
            )
            drawCircle(
                color = Color.Gray.copy(alpha = 0.2f),
                radius = innerRadius * 0.5f,
                center = center,
                style = Stroke(width = 2f)
            )
            drawLine(
                color = Color.Gray.copy(alpha = 0.3f),
                start = Offset(center.x - innerRadius, center.y),
                end = Offset(center.x + innerRadius, center.y),
                strokeWidth = 2f
            )
            drawLine(
                color = Color.Gray.copy(alpha = 0.3f),
                start = Offset(center.x, center.y - innerRadius),
                end = Offset(center.x, center.y + innerRadius),
                strokeWidth = 2f
            )
        }

        // Змінюємо знак Y для координат Canvas і обмежуємо довжину стрілки
        val rawDx = animX * 14f * scale
        val rawDy = -animY * 14f * scale
        val vectorLen = kotlin.math.hypot(rawDx, rawDy)
        val clampedRatio = if (vectorLen > innerRadius && vectorLen > 0f) innerRadius / vectorLen else 1f
        val accelEnd = Offset(
            x = center.x + rawDx * clampedRatio,
            y = center.y + rawDy * clampedRatio
        )

        drawLine(
            color = accelVectorColor,
            start = center,
            end = accelEnd,
            strokeWidth = strokeWidthPx,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = accelVectorColor,
            radius = strokeWidthPx * 1.45f,
            center = accelEnd
        )

        // Кут стрілки залежить від кутової швидкості навколо осі Z
        val gyroAngle = atan2(animGyro.toDouble(), 1.0).toFloat()
        val gyroLen = (innerRadius * 0.72f * (0.6f + 0.4f * scale)).coerceAtMost(innerRadius)
        val gyroEnd = Offset(
            x = center.x + gyroLen * cos(gyroAngle),
            y = center.y + gyroLen * sin(gyroAngle)
        )

        drawLine(
            color = gyroVectorColor,
            start = center,
            end = gyroEnd,
            strokeWidth = strokeWidthPx,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = gyroVectorColor,
            radius = strokeWidthPx * 1.1f,
            center = gyroEnd
        )

        drawCircle(
            color = Color.DarkGray,
            radius = strokeWidthPx,
            center = center
        )
    }
}