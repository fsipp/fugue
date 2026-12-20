package fr.fugue.wear.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Manages the device orientation sensor to provide compass heading.
 * Uses TYPE_ROTATION_VECTOR for accurate orientation fused from
 * accelerometer, gyroscope and magnetometer.
 */
class CompassSensorManager(context: Context) {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    val isAvailable: Boolean get() = rotationSensor != null

    /**
     * Flow emitting the device heading in degrees (0 = North, 90 = East, etc.)
     * Updates are smoothed with a low-pass filter.
     */
    val heading: Flow<Float> = callbackFlow {
        if (rotationSensor == null) {
            close(IllegalStateException("Rotation vector sensor not available"))
            return@callbackFlow
        }

        val rotationMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        var smoothedAzimuth: Float? = null
        val alpha = 0.15f // low-pass filter factor

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return

                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)

                var azimuth = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                if (azimuth < 0) azimuth += 360f

                // Low-pass filter with wraparound handling
                smoothedAzimuth = smoothedAzimuth?.let { prev ->
                    var diff = azimuth - prev
                    if (diff > 180) diff -= 360f
                    if (diff < -180) diff += 360f
                    var smoothed = prev + alpha * diff
                    if (smoothed < 0) smoothed += 360f
                    if (smoothed >= 360) smoothed -= 360f
                    smoothed
                } ?: azimuth

                trySend(smoothedAzimuth!!)
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }

        sensorManager.registerListener(
            listener,
            rotationSensor,
            SensorManager.SENSOR_DELAY_UI
        )

        awaitClose { sensorManager.unregisterListener(listener) }
    }.distinctUntilChanged { old, new ->
        kotlin.math.abs(old - new) < 0.5f
    }
}
