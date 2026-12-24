package com.precisioncam.app.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.precisioncam.app.R
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.camera.HorizonLevel
import com.precisioncam.core.camera.SelfTimer
import com.precisioncam.core.device.Feature

/** Interface preferences only; camera state is never restored from disk. */
internal class CompositionPreferences(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("composition", Context.MODE_PRIVATE)
    fun read(key: String) = store.getBoolean(key, false)
    fun write(key: String, value: Boolean) = store.edit { putBoolean(key, value) }
    companion object { const val GRID = "grid"; const val GRID_CROSS = "grid_cross"; const val LEVEL = "level" }
}

internal fun gravitySensor(context: Context): Sensor? = context.getSystemService(SensorManager::class.java)
    ?.let { it.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: it.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }

internal fun torchAvailable(model: CameraUiState) =
    model.camera.generation?.let { model.capabilities?.supports(Feature.FLASH, it) } == true

/** Composed only while enabled. The sensor runs only while resumed and invalidates drawing, not layout. */
@Composable internal fun HorizonLevelOverlay(owner: LifecycleOwner, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var tilt by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(owner, context) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = gravitySensor(context)
        var level = HorizonLevel()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { tilt = level.update(event.values[0], event.values[1], event.values[2]) }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        // addObserver replays RESUMED for an owner that is already resumed.
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && sensor != null) {
                level = HorizonLevel(); manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            } else if (event == Lifecycle.Event.ON_PAUSE) { manager?.unregisterListener(listener); tilt = null }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); manager?.unregisterListener(listener) }
    }
    Canvas(modifier.size(160.dp, 80.dp)) {
        val value = tilt ?: return@Canvas
        val color = if (HorizonLevel.isLevel(value)) CamColors.Sage else CamColors.Ink
        fun stroke(from: Float, to: Float) {
            val start = Offset(center.x + from.dp.toPx(), center.y); val end = Offset(center.x + to.dp.toPx(), center.y)
            drawLine(Color.Black.copy(alpha = 0.5f), start, end, 3.5.dp.toPx(), StrokeCap.Round)
            drawLine(color, start, end, 1.5.dp.toPx(), StrokeCap.Round)
        }
        stroke(-72f, -56f); stroke(56f, 72f)
        rotate(value) { stroke(-48f, 48f) }
    }
}

@Composable internal fun CountdownOverlay(seconds: Int, modifier: Modifier = Modifier) {
    val label = pluralStringResource(R.plurals.timer_remaining, seconds, seconds)
    Box(modifier.size(112.dp).background(CamColors.Glass, CircleShape)
        .clearAndSetSemantics { contentDescription = label; liveRegion = LiveRegionMode.Assertive }, contentAlignment = Alignment.Center) {
        Text("$seconds", color = CamColors.Ink, style = CamTelemetry.copy(fontSize = 52.sp, fontWeight = FontWeight.Bold))
    }
}

/** Video cannot open settings while recording, so its torch control stays on the viewfinder. */
@Composable internal fun ViewfinderTools(model: CameraUiState, enabled: Boolean, toggleTorch: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(8.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (torchAvailable(model) && (model.camera.mode == CameraMode.VIDEO || model.torchOn))
            CamIconButton(stringResource(if (model.torchOn) R.string.torch_turn_off else R.string.torch_turn_on), CameraGlyph.TORCH,
                enabled = enabled, color = if (model.torchOn) CamColors.Amber else CamColors.Ink, action = toggleTorch)
        if (model.camera.mode == CameraMode.PHOTO && model.selfTimer != SelfTimer.OFF && model.countdown == null) {
            val label = pluralStringResource(R.plurals.timer_active, model.selfTimer.seconds, model.selfTimer.seconds)
            Row(Modifier.background(CamColors.Glass, RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 6.dp)
                .clearAndSetSemantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CamIcon(CameraGlyph.TIMER, Modifier.size(18.dp), CamColors.Gold)
                Text(stringResource(R.string.timer_seconds, model.selfTimer.seconds), color = CamColors.Gold, style = CamTelemetry.copy(fontSize = 12.sp))
            }
        }
    }
}
