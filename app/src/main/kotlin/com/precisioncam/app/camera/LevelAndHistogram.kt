package com.precisioncam.app.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Tracks real hardware gravity/accelerometer roll angle for the optical electronic spirit level
 * and exact Surface rotation (0/90/180/270) for ImageCapture/VideoCapture targetRotation.
 */
class OrientationAndLevelTracker(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _rollDegrees = MutableStateFlow(0f)
    val rollDegrees: StateFlow<Float> = _rollDegrees.asStateFlow()

    private val _surfaceRotation = MutableStateFlow(Surface.ROTATION_0)
    val surfaceRotation: StateFlow<Int> = _surfaceRotation.asStateFlow()

    private var smoothedRoll = 0f

    private val orientationListener = object : OrientationEventListener(context.applicationContext) {
        override fun onOrientationChanged(orientation: Int) {
            if (orientation == ORIENTATION_UNKNOWN) return
            val rotation = when (orientation) {
                in 45..134 -> Surface.ROTATION_270
                in 135..224 -> Surface.ROTATION_180
                in 225..314 -> Surface.ROTATION_90
                else -> Surface.ROTATION_0
            }
            if (_surfaceRotation.value != rotation) {
                _surfaceRotation.value = rotation
            }
        }
    }

    fun start() {
        if (orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        }
        gravitySensor?.let { sensor ->
            sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        orientationListener.disable()
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.values.size < 2) return
        val gx = event.values[0]
        val gy = event.values[1]
        // Compute angle relative to nearest 90-degree horizon axis so level works in both portrait & landscape
        val rawDeg = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
        val snappedBase = (rawDeg / 90f).roundToInt() * 90f
        var delta = rawDeg - snappedBase
        while (delta > 45f) delta -= 90f
        while (delta < -45f) delta += 90f
        smoothedRoll = smoothedRoll * 0.8f + delta * 0.2f
        _rollDegrees.value = smoothedRoll
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

/**
 * Lightweight 32-bin real-time luminance histogram analyzer sampling the Y plane of YUV_420_888 frames.
 * Deterministically closes ImageProxy on every exit path and throttles to ~8 Hz.
 */
class LumaHistogramAnalyzer(
    private val onBinsUpdated: (List<Float>) -> Unit,
) : ImageAnalysis.Analyzer {

    private var lastAnalyzedMillis = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            if (now - lastAnalyzedMillis < 120L) return
            lastAnalyzedMillis = now

            val yPlane = image.planes.firstOrNull() ?: return
            val buffer = yPlane.buffer
            val remaining = buffer.remaining()
            if (remaining <= 0) return

            val bins = IntArray(32)
            // Sample every 64th byte for sub-millisecond performance without allocations
            val stride = 64
            var samples = 0
            var idx = 0
            while (idx < remaining) {
                val luma = buffer.get(idx).toInt() and 0xFF
                bins[luma ushr 3]++
                samples++
                idx += stride
            }
            if (samples == 0) return
            val maxBin = bins.maxOrNull()?.coerceAtLeast(1) ?: 1
            val normalized = List(32) { i -> (bins[i].toFloat() / maxBin.toFloat()).coerceIn(0f, 1f) }
            onBinsUpdated(normalized)
        } catch (_: Exception) {
            // Non-critical telemetry
        } finally {
            image.close()
        }
    }
}
