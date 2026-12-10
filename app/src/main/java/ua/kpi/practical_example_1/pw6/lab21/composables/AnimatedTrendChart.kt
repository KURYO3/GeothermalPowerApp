package ua.kpi.practical_example_1.pw6.lab21.composables

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Compose Canvas анімує стовпчики історії потужності.
@Composable
fun AnimatedTrendChart(
    history: List<Float>,
    maxPowerKw: Float = 5000f
) {
    // Анімуємо висоту кожного стовпчика незалежно для плавного переходу
    val animatedHeights = history.mapIndexed { index, value ->
        val animated by animateFloatAsState(
            targetValue = (value / maxPowerKw).coerceIn(0.05f, 1f),
            animationSpec = tween(durationMillis = 450),
            label = "chartBar_$index"
        )
        animated
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Динаміка генерації (останні ${history.size} вимірів)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(10.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                val count = animatedHeights.size.coerceAtLeast(1)
                val gap = 10f
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(6f)

                // Горизонтальні лінії сітки
                for (i in 0..3) {
                    val y = size.height * (i / 3f)
                    drawLine(
                        color = Color.Gray.copy(alpha = 0.25f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5f
                    )
                }

                // Анімовані стовпчики потужності
                animatedHeights.forEachIndexed { idx, fraction ->
                    val barHeight = size.height * fraction
                    val left = idx * (barWidth + gap)
                    val top = size.height - barHeight
                    val barColor = when {
                        fraction > 0.65f -> Color(0xFF2E7D32)
                        fraction > 0.35f -> Color(0xFF00897B)
                        else -> Color(0xFFF9A825)
                    }
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
            }
        }
    }
}