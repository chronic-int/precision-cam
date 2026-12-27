package com.precisioncam.app.camera

import android.os.SystemClock
import android.view.Choreographer
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.performance.CadenceSnapshot
import com.precisioncam.core.performance.FrameCadence
import com.precisioncam.core.performance.FrameDelivery
import com.precisioncam.core.performance.FrameDeliverySnapshot

data class PreviewResponsiveness(val uiCallbackGaps: CadenceSnapshot, val previewResultGaps: CadenceSnapshot,
    val delivery: FrameDeliverySnapshot? = null,
    /** What was given up for a flowing viewfinder, see [com.precisioncam.core.camera.ViewfinderPace]. */ val reliefs: Set<com.precisioncam.core.camera.PaceRelief> = emptySet())
/** No Compose state writes per frame. UI callback cadence and preview capture-result cadence
 * are independent proxies; neither observes display presentation or proves camera frame rate. */
class PreviewResponsivenessMonitor : Choreographer.FrameCallback {
    private val ui = FrameCadence()
    private val sensor = FrameCadence()
    private val delivery = FrameDelivery()
    /** The same two for the last second only. */ private val uiNow = FrameCadence(120); private val sensorNow = FrameCadence(120)
    private var active = false
    @Volatile private var generation: SessionGeneration? = null
    @Synchronized fun start(current: SessionGeneration) {
        stop(); ui.reset(); sensor.reset(); uiNow.reset(); sensorNow.reset(); delivery.reset(); generation = current; active = true
        Choreographer.getInstance().postFrameCallback(this)
    }
    @Synchronized fun stop() {
        active = false; generation = null
        Choreographer.getInstance().removeFrameCallback(this)
    }
    override fun doFrame(frameTimeNanos: Long) {
        if (!active) return
        val wall = SystemClock.elapsedRealtimeNanos()
        ui.observe(wall); uiNow.observe(wall)
        delivery.observe(wall, frameTimeNanos, System.nanoTime(), android.os.Debug.threadCpuTimeNanos())
        Choreographer.getInstance().postFrameCallback(this)
    }
    @Synchronized fun previewResult(current: SessionGeneration, timestamp: Long) { if (generation == current) { sensor.observe(timestamp); sensorNow.observe(timestamp) } }
    /** Screen and camera since the last call. */
    @Synchronized fun lately(): Pair<CadenceSnapshot, CadenceSnapshot> { val seen = uiNow.snapshot() to sensorNow.snapshot(); uiNow.reset(); sensorNow.reset(); return seen }
    @Synchronized fun snapshot() = PreviewResponsiveness(ui.snapshot(), sensor.snapshot(), delivery.snapshot())
}
