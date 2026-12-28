package com.precisioncam.app.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.precisioncam.core.camera.Resting

/** Listens to the acceleration sensor while a long exposure could be worth it. Belongs to the main thread. */
class RestWatch(context: Context, private val changed: (Boolean) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java); private val resting = Resting(); private var running = false
    var still = false; private set
    fun run(wanted: Boolean) {
        if (wanted == running) return
        running = wanted; resting.reset(); say(false)
        if (wanted) manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) } else manager?.unregisterListener(this)
    }
    private fun say(value: Boolean) { if (value != still) { still = value; changed(value) } }
    override fun onSensorChanged(event: SensorEvent) { if (!running) return; resting.add(event.timestamp, event.values[0], event.values[1], event.values[2]); say(resting.still) }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
