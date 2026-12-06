package ua.kpi.geopower.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs
import kotlin.math.sqrt

data class AccelSample(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = SensorManager.GRAVITY_EARTH,
    val tiltMagnitude: Float = 0f,
    val vibrationMs2: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)

data class GyroSample(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)

interface TurbineSensorSource {
    val hasAccelerometer: Boolean
    val hasGyroscope: Boolean
    fun observeAccelerometer(): Flow<AccelSample>
    fun observeGyroscope(): Flow<GyroSample>
}

class TurbineSensorManager(context: Context) : TurbineSensorSource {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    override val hasAccelerometer: Boolean
        get() = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

    override val hasGyroscope: Boolean
        get() = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null

    override fun observeAccelerometer(): Flow<AccelSample> = callbackFlow {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3) return
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return

                // Для моделі вібрації беремо модуль відхилення повного прискорення від g.
                val totalAcc = sqrt(x * x + y * y + z * z)
                val vibration = abs(totalAcc - SensorManager.GRAVITY_EARTH)
                val tilt = sqrt(x * x + y * y)
                trySend(
                    AccelSample(
                        x = x,
                        y = y,
                        z = z,
                        tiltMagnitude = tilt,
                        vibrationMs2 = vibration,
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    override fun observeGyroscope(): Flow<GyroSample> = callbackFlow {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (sensor == null) {
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3) return
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return

                trySend(
                    GyroSample(
                        x = x,
                        y = y,
                        z = z,
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}