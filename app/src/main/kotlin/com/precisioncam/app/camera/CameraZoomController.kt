package com.precisioncam.app.camera

import android.os.Handler
import android.os.SystemClock
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.ZoomState
import androidx.lifecycle.Observer
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.SessionGeneration
import org.json.JSONObject
import java.util.concurrent.CancellationException
import java.util.concurrent.Executor

/** Main-executor adapter; accepts intent independently of CameraX future completion.
 * A single timer drains the latest target. It never touches focus/EV/flash busy state. */
internal class CameraZoomController(private val handler: Handler, private val executor: Executor,
    private val current: (SessionGeneration) -> Boolean, private val allowed: () -> Boolean,
    private val changed: (ZoomControlState?) -> Unit, /** The ratio on its way, for every step. */ private val shown: (Float) -> Unit,
    /** Above 1 for a slower glide. */ private val pace: () -> Double, private val failed: () -> Unit) {
    private var told: ZoomControlState? = null
    private var engine: ConflatedZoom? = null
    private var camera: Camera? = null
    private var observer: Observer<ZoomState>? = null
    private var scheduled = false
    private var secondTry = false
    private val pump = Runnable { scheduled = false; drain() }
    fun start(camera: Camera, token: SessionGeneration, range: ZoomRange, confirmed: Double) {
        clear()
        this.camera = camera
        val engine = ConflatedZoom(token, range, confirmed, ZoomMotion(range, confirmed)); this.engine = engine
        observer = Observer<ZoomState> { state ->
            if (this.engine !== engine || !current(token)) return@Observer
            engine.observe(token, state.zoomRatio.toDouble(), SystemClock.elapsedRealtimeNanos())
            shown(state.zoomRatio); tell(engine)
        }.also { camera.cameraInfo.zoomState.observeForever(it) }
        tell(engine)
    }
    /** Steps on the way change only what [shown] says. The whole screen must not be drawn again for each of them. */
    private fun tell(engine: ConflatedZoom) { val now = engine.snapshot(); if (told?.copy(observedRatio = now.observedRatio) == now) return; told = now; changed(now) }
    fun request(value: Double, source: ZoomInput) {
        val engine = engine ?: return
        if (!current(engine.generation) || !allowed()) return
        secondTry = false
        if (engine.request(value, source, SystemClock.elapsedRealtimeNanos(), pace())) { tell(engine); schedule(0) }
    }
    /**
     * The phone let go of the last command: it gave no answer in time, or something else took its place. The fingers have left the screen by then,
     * so nobody asks again. The wish itself is sent once more, directly, and only then it counts as failed. A refusal stays a refusal.
     */
    private fun lost(engine: ConflatedZoom) {
        val now = engine.snapshot()
        if (now.failure == null) return
        if (now.failure != ZoomFailure.REJECTED && !secondTry && engine.request(now.requestedRatio, ZoomInput.PINCH, SystemClock.elapsedRealtimeNanos())) { secondTry = true; tell(engine); return }
        failed()
    }
    /** The shutter does not wait for the end of a glide. */
    fun hurry() { engine?.hurry() }
    fun position(): Float? = engine?.position?.toFloat()
    fun requestedRatio(): Float? = engine?.snapshot()?.requestedRatio?.toFloat()
    fun hasWork(): Boolean = engine?.hasWork == true
    private fun schedule(delay: Long) { if (!scheduled) { scheduled = true; handler.postDelayed(pump, delay) } }
    private fun drain() {
        val engine = engine ?: return
        if (!current(engine.generation)) { clear(); return }
        if (engine.expire(SystemClock.elapsedRealtimeNanos())) { tell(engine); lost(engine) }
        engine.take(SystemClock.elapsedRealtimeNanos(), allowed())?.let { command ->
            tell(engine)
            try {
                val control = checkNotNull(camera).cameraControl
                val linear = command.linear
                val future = if (linear == null) control.setZoomRatio(command.ratio.toFloat()) else control.setLinearZoom(linear.toFloat())
                future.addListener({
                    if (this.engine !== engine || !current(command.generation)) return@addListener
                    val outcome = try { future.get(); ZoomCompletion.ACKNOWLEDGED } catch (error: Exception) {
                        val cause = error.cause ?: error
                        if (cause is CameraControl.OperationCanceledException || cause is CancellationException) ZoomCompletion.CANCELLED else ZoomCompletion.FAILED
                    }
                    if (engine.complete(command, outcome, SystemClock.elapsedRealtimeNanos())) {
                        tell(engine)
                        lost(engine)
                    }
                    if (engine.hasWork) schedule(16)
                }, executor)
            } catch (_: Exception) {
                if (engine.complete(command, ZoomCompletion.FAILED, SystemClock.elapsedRealtimeNanos())) { tell(engine); lost(engine) }
            }
        }
        tell(engine)
        if (engine.hasWork) schedule(16)
    }
    fun clear() {
        handler.removeCallbacks(pump); scheduled = false
        observer?.let { camera?.cameraInfo?.zoomState?.removeObserver(it) }; observer = null
        engine?.invalidate(); engine = null; camera = null; told = null; secondTry = false
        changed(null)
    }
    fun diagnostics(): JSONObject {
        val value = engine?.diagnostics() ?: return JSONObject().put("active", false)
        fun latency(v: ZoomLatency) = JSONObject().put("samples", v.samples).put("median_ms", v.medianMillis ?: JSONObject.NULL)
            .put("p95_ms", v.p95Millis ?: JSONObject.NULL).put("worst_ms", v.worstMillis ?: JSONObject.NULL)
        return JSONObject().put("schema", 1).put("active", true).put("input_events", value.inputEvents)
            .put("coalesced_targets", value.coalescedTargets).put("submissions", value.submissions)
            .put("superseded_completions", value.supersededCompletions).put("expected_cancellations", value.expectedCancellations)
            .put("failures", value.failures).put("observations", value.observations)
            .put("input_to_command", latency(value.inputToCommand)).put("command_to_zoom_state", latency(value.commandToObservation))
            .put("command_to_repeating_ack", latency(value.commandToAcknowledgement))
    }
}
