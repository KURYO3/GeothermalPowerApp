package ua.kpi.practical_example_1.pw6.lab21.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// animateFloatAsState і animateColorAsState плавно змінюють заповнення та колір шкали.
// animateContentSize і AnimatedVisibility розгортають довідку та кнопки зміни параметра.
@Composable
fun InteractiveBar(
    label: String,
    value: Float,
    unit: String,
    minValue: Float,
    maxValue: Float,
    step: Float,
    detailsText: String,
    isDangerHigh: Boolean = false,
    onValueChange: ((Float) -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }

    // Нормалізація значення до діапазону [0f..1f]
    val fraction = ((value - minValue) / (maxValue - minValue)).coerceIn(0f, 1f)

    // Плавна анімація числового значення та ширини заповнення
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "barFraction"
    )
    val animatedDisplayValue by animateFloatAsState(
        targetValue = value,
        animationSpec = tween(durationMillis = 450),
        label = "displayValue"
    )

    // Кольорове кодування робочих зон із плавним переходом
    val targetColor = if (isDangerHigh) {
        when {
            fraction > 0.80f -> Color(0xFFD32F2F) // Перегрів / критичний тиск
            fraction > 0.50f -> Color(0xFFF9A825) // Підвищений режим
            else -> Color(0xFF2E7D32)             // Безпечна зона
        }
    } else {
        when {
            fraction > 0.70f -> Color(0xFF2E7D32) // Висока продуктивність / ККД
            fraction > 0.40f -> Color(0xFFF9A825) // Середній рівень
            else -> Color(0xFFD32F2F)             // Низький рівень
        }
    }

    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 500),
        label = "barColor"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .animateContentSize()
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${animatedDisplayValue.toInt()} $unit",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = animatedColor
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Анімована шкала заповнення
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .width(maxWidth * animatedFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(11.dp))
                        .background(animatedColor)
                )
            }

            // Інтерактивна секція з поясненням та ручним регулюванням
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Text(
                        text = detailsText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (onValueChange != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onValueChange((value - step).coerceIn(minValue, maxValue)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("-${step.toInt()} $unit")
                            }
                            Button(
                                onClick = { onValueChange((value + step).coerceIn(minValue, maxValue)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("+${step.toInt()} $unit")
                            }
                        }
                    }
                }
            }
        }
    }
}