package ua.kpi.practical_example_1.pw6.lab26.composables

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Плавно змінює ширину й колір індикатора залежно від показника.
@Composable
fun AnimatedResourceBar(
    title: String,
    percent: Float,
    subtitle: String,
    invertThresholds: Boolean = false
) {
    val clamped = percent.coerceIn(0f, 100f)
    val animatedFraction by animateFloatAsState(
        targetValue = clamped / 100f,
        animationSpec = tween(durationMillis = 450),
        label = "resourceFraction"
    )

    val targetColor = if (invertThresholds) {
        // Для батареї: високий рівень — зелений, низький — червоний
        when {
            clamped >= 50f -> Color(0xFF2E7D32)
            clamped >= 20f -> Color(0xFFF9A825)
            else -> Color(0xFFD32F2F)
        }
    } else {
        // Для CPU / RAM / Сховища / Мережі: низьке завантаження — зелене, високе — червоне
        when {
            clamped < 55f -> Color(0xFF2E7D32)
            clamped < 80f -> Color(0xFFF9A825)
            else -> Color(0xFFD32F2F)
        }
    }

    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 450),
        label = "resourceColor"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${clamped.toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = animatedColor
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .width(maxWidth * animatedFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(7.dp))
                        .background(animatedColor)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}