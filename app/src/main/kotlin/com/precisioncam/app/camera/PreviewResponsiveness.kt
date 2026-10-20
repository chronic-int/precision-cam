package com.precisioncam.app.camera

import android.os.SystemClock
import android.view.Choreographer
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.performance.CadenceSnapshot
import com.precisioncam.core.performance.FrameCadence

data class PreviewResponsiveness(val uiCallbackGaps: CadenceSnapshot, val previewResultGaps: CadenceSnapshot)
/** No Compose state writes per frame. UI callback cadence and preview capture-result cadence
 * are independent proxies; neither observes display presentation or proves camera frame rate. */
class PreviewResponsivenessMonitor : Choreographer.FrameCallback {
    private val ui = FrameCadence()
    private val sensor = FrameCadence()
    private var active = false
    @Volatile private var generation: SessionGeneration? = null
    @Synchronized fun start(current: SessionGeneration) {
        stop(); ui.reset(); sensor.reset(); generation = current; active = true
        Choreographer.getInstance().postFrameCallback(this)
    }
    @Synchronized fun stop() {
        active = false; generation = null
        Choreographer.getInstance().removeFrameCallback(this)
    }
    override fun doFrame(frameTimeNanos: Long) {
        if (!active) return
        ui.observe(SystemClock.elapsedRealtimeNanos())
        Choreographer.getInstance().postFrameCallback(this)
    }
    @Synchronized fun previewResult(current: SessionGeneration, timestamp: Long) { if (generation == current) sensor.observe(timestamp) }
    @Synchronized fun snapshot() = PreviewResponsiveness(ui.snapshot(), sensor.snapshot())
}
