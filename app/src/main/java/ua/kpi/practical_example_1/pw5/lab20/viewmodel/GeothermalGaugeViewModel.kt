package ua.kpi.practical_example_1.pw5.lab20.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.sqrt

// Згладжені показники акселерометра й гіроскопа пристрою
data class TurbineSensorState(
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 9.81f,
    val gyroZ: Float = 0f,
    val tiltMagnitude: Float = 0f,
    val hasAccelerometer: Boolean = false,
    val hasGyroscope: Boolean = false
)

// Перевіряє та згладжує показники перед оновленням StateFlow
class GeothermalGaugeViewModel : ViewModel() {

    // Коефіцієнт експоненційного згладжування прискорення
    private val alpha = 0.25f

    private val _state = MutableStateFlow(TurbineSensorState())
    val state: StateFlow<TurbineSensorState> = _state.asStateFlow()

    fun setSensorAvailability(hasAccel: Boolean, hasGyro: Boolean) {
        _state.update {
            it.copy(hasAccelerometer = hasAccel, hasGyroscope = hasGyro)
        }
    }

    // Модуль у площині XY обчислюється зі згладжених компонентів прискорення
    fun onAccelerometerChanged(x: Float, y: Float, z: Float) {
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return

        _state.update { current ->
            val smoothX = current.accelX + alpha * (x - current.accelX)
            val smoothY = current.accelY + alpha * (y - current.accelY)
            val smoothZ = current.accelZ + alpha * (z - current.accelZ)
            val tilt = sqrt(smoothX * smoothX + smoothY * smoothY)
            current.copy(
                accelX = smoothX,
                accelY = smoothY,
                accelZ = smoothZ,
                tiltMagnitude = tilt
            )
        }
    }

    fun onGyroscopeChanged(z: Float) {
        if (!z.isFinite()) return

        _state.update { current ->
            val smoothGyro = current.gyroZ + 0.4f * (z - current.gyroZ)
            current.copy(gyroZ = smoothGyro)
        }
    }

    // Корутина послідовно підставляє демонстраційні значення кутової швидкості навколо осі Z
    fun triggerTestImpulse() {
        viewModelScope.launch {
            val steps = listOf(1.2f, 2.8f, 4.0f, 3.2f, 1.5f, 0f)
            for (g in steps) {
                _state.update { it.copy(gyroZ = g) }
                delay(350)
            }
        }
    }
}