package com.precisioncam.app.burst

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.LifecycleOwner
import com.precisioncam.app.camera.ThermalMonitor
import com.precisioncam.app.media.PhotoRepository
import com.precisioncam.core.camera.CaptureOutcome
import com.precisioncam.core.camera.PhotoDimensions
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.processing.*
import java.util.Random
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors

enum class BurstPhase { PREPARING, READY, CAPTURING, PROCESSING, DONE, FAILED }
data class BurstResult(val before: Bitmap, val after: Bitmap?, val report: BurstReport?, val fallback: BurstFallback?,
    val size: PhotoDimensions, val saved: List<Uri>, val retained: Int)
data class BurstUiState(val phase: BurstPhase = BurstPhase.PREPARING, val profile: PhotoProfile = PhotoProfile.PRECISION_ADAPTIVE,
    val plan: BurstPlan? = null, val cores: Int = 1, val captured: Int = 0, val result: BurstResult? = null)

/** Laboratory-only camera session for [BurstFusion]. It is separate from the ordinary Photo and Video sessions. */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
class BurstCamera(private val context: Context, private val owner: LifecycleOwner, private val view: PreviewView) {
    var ui by mutableStateOf(BurstUiState(cores = Runtime.getRuntime().availableProcessors())); private set
    private val main = ContextCompat.getMainExecutor(context)
    private val handler = Handler(Looper.getMainLooper())
    private val delivery = Executors.newSingleThreadExecutor()
    private val worker = Executors.newSingleThreadExecutor()
    private val repository = PhotoRepository(context.applicationContext)
    private val preferences = context.getSharedPreferences("burst-laboratory", Context.MODE_PRIVATE)
    private var thermal = ThermalState.UNKNOWN
    private var thermalBlocked = false
    private val monitor = ThermalMonitor(context.applicationContext) { state, blocked, _ -> thermal = state; thermalBlocked = blocked }
    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var analysis: ImageAnalysis? = null
    private var camera: Camera? = null
    private var resumed = false
    @Volatile private var closed = false
    @Volatile private var collector: Collector? = null

    /** Buffers are reserved before the first frame, so allocation cannot stretch the burst. */
    private class Collector(val plan: BurstPlan, val frames: List<YuvFrame>) { var skip = 1; var count = 0; var rotation = 0 }

    init { monitor.start() }
    fun resume() { resumed = true; monitor.foreground(true); prepare() }
    fun pause() {
        resumed = false; monitor.foreground(false); collector = null
        provider?.unbind(*listOfNotNull(preview, analysis).toTypedArray()); preview = null; analysis = null; camera = null
        if (ui.phase == BurstPhase.CAPTURING || ui.phase == BurstPhase.READY) ui = ui.copy(phase = BurstPhase.PREPARING)
    }
    fun close() { closed = true; collector = null; handler.removeCallbacksAndMessages(null); monitor.close(); delivery.shutdown(); worker.shutdownNow() }
    fun select(profile: PhotoProfile) { if (ui.phase == BurstPhase.READY && profile != ui.profile) { ui = ui.copy(profile = profile); bind() } }
    fun continueShooting() { if (ui.phase == BurstPhase.DONE || ui.phase == BurstPhase.FAILED) { ui = ui.copy(phase = BurstPhase.PREPARING, result = null); prepare() } }

    private fun prepare() {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            provider = runCatching { future.get() }.getOrNull()
            if (provider == null) { fail(); return@addListener }
            if (preferences.contains(SPEED)) bind()
            else worker.execute { val speed = runCatching { calibrate() }.getOrNull(); main.execute { if (speed == null) fail() else { remember(speed); bind() } } }
        }, main)
    }
    private fun remember(nanos: Double) = preferences.edit { putFloat(SPEED, nanos.toFloat()) }
    /** Runs the real engine on a small synthetic burst. The first run warms the runtime and is not counted. */
    private fun calibrate(): Double {
        val random = Random(1)
        val frames = List(3) { YuvFrame.allocate(640, 480).also { frame -> random.nextBytes(frame.y); for (i in frame.y.indices) frame.y[i] = (100 + (frame.y[i].toInt() and 15)).toByte(); frame.u.fill(-128); frame.v.fill(-128) } }
        return BurstFusion(BurstPlanner.threads(BurstDevice(ui.cores, 0, 1.0, ThermalState.NOMINAL))).use { engine ->
            engine.fuse(frames)
            (0 until 2).minOf { val started = System.nanoTime(); engine.fuse(frames); (System.nanoTime() - started).toDouble() } / (640 * 480 * 3)
        }
    }
    private fun device(): BurstDevice {
        val runtime = Runtime.getRuntime()
        return BurstDevice(ui.cores, runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()),
            preferences.getFloat(SPEED, 200f).toDouble().coerceAtLeast(0.1), if (thermalBlocked) ThermalState.CRITICAL else thermal)
    }

    private fun bind() {
        val cameras = provider ?: return
        if (closed || !resumed || ui.phase in setOf(BurstPhase.CAPTURING, BurstPhase.PROCESSING, BurstPhase.DONE)) return
        cameras.unbind(*listOfNotNull(preview, analysis).toTypedArray())
        try {
            val selector = if (cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
            val map = Camera2CameraInfo.from(cameras.getCameraInfo(selector)).getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty().filter { it.width % 2 == 0 && it.height % 2 == 0 && minOf(it.width, it.height) >= 480 }.map { PhotoDimensions(it.width, it.height) }
            val plan = BurstPlanner.plan(device(), ui.profile, sizes.filter { it.isFourThree }.ifEmpty { sizes })
            if (plan == null) { preview = null; analysis = null; camera = null; ui = ui.copy(phase = BurstPhase.READY, plan = null); return }
            val nextPreview = Preview.Builder().build()
            val nextAnalysis = ImageAnalysis.Builder().setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_BLOCK_PRODUCER).setImageQueueDepth(3)
                .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(plan.size.width, plan.size.height),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()).build()
            nextAnalysis.setAnalyzer(delivery, ::deliver)
            nextPreview.surfaceProvider = view.surfaceProvider
            camera = cameras.bindToLifecycle(owner, selector, nextPreview, nextAnalysis)
            preview = nextPreview; analysis = nextAnalysis
            // The camera may only offer a smaller stream beside the viewfinder: plan again for what was really bound.
            ui = ui.copy(phase = BurstPhase.READY, plan = replan(nextAnalysis), captured = 0)
        } catch (_: Exception) { fail() }
    }
    private fun replan(bound: ImageAnalysis): BurstPlan? = bound.resolutionInfo?.cropRect?.let { crop ->
        BurstPlanner.plan(device(), ui.profile, listOf(PhotoDimensions(crop.width() and 1.inv(), crop.height() and 1.inv())))
    }

    /** False means that nothing was requested. */
    fun capture(): Boolean {
        val bound = analysis ?: return false; val control = camera?.cameraControl ?: return false
        if (ui.phase != BurstPhase.READY) return false
        val plan = replan(bound); if (plan == null) { fail(); return false }
        view.display?.rotation?.let { bound.targetRotation = it }
        val frames = try { List(plan.frames) { YuvFrame.allocate(plan.size.width, plan.size.height) } } catch (_: OutOfMemoryError) { fail(); return false }
        ui = ui.copy(phase = BurstPhase.CAPTURING, plan = plan, captured = 0)
        // One exposure and white balance for the whole burst; frames that still differ are rejected by the engine.
        val locked = Camera2CameraControl.from(control).setCaptureRequestOptions(CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true).setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true).build())
        val request = Collector(plan, frames); var begun = false
        val begin = Runnable { if (!begun && ui.phase == BurstPhase.CAPTURING && !closed) { begun = true; collector = request } }
        locked.addListener(begin, main); handler.postDelayed(begin, 1_000)
        handler.postDelayed({ if (ui.phase == BurstPhase.CAPTURING && (collector === request || !begun)) { collector = null; unlock(); fail() } }, 20_000)
        return true
    }
    private fun unlock() { camera?.cameraControl?.let { runCatching { Camera2CameraControl.from(it).clearCaptureRequestOptions() } } }

    private fun deliver(image: ImageProxy) {
        val request = collector
        if (request == null) { image.close(); return }
        try {
            if (request.skip > 0) { request.skip--; return }
            check((image.cropRect.width() and 1.inv()) == request.plan.size.width && (image.cropRect.height() and 1.inv()) == request.plan.size.height)
            BurstImages.copy(image, request.frames[request.count]); request.rotation = image.imageInfo.rotationDegrees
            val count = ++request.count
            main.execute { if (ui.phase == BurstPhase.CAPTURING) ui = ui.copy(captured = count) }
            if (count == request.frames.size) { collector = null; main.execute { unlock(); if (!closed && ui.phase == BurstPhase.CAPTURING) process(request) } }
        } catch (_: Exception) { collector = null; main.execute { unlock(); fail() } }
        finally { image.close() }
    }
    private fun process(request: Collector) {
        ui = ui.copy(phase = BurstPhase.PROCESSING)
        worker.execute {
            try {
                val outcome = BurstFusion(request.plan.threads).use { it.fuse(request.frames, cancelled = { closed }) }
                val fused = outcome as? BurstOutcome.Fused
                fused?.report?.let { remember(it.millis * 1_000_000.0 / (request.plan.size.pixels * it.frames)) }
                val before = BurstImages.centre(outcome.anchor, request.rotation); val after = fused?.let { BurstImages.centre(it.output, request.rotation) }
                val saved = mutableListOf<Uri>(); var retained = 0
                for ((tag, frame) in listOfNotNull("single" to outcome.anchor, fused?.let { "burst" to it.output })) when (val stored = repository.save(BurstImages.jpeg(frame), request.rotation, tag = tag).outcome) {
                    is CaptureOutcome.Published -> saved += stored.media.uri.value.toUri()
                    is CaptureOutcome.Retained -> retained++
                    is CaptureOutcome.Failed -> error("Picture was not stored")
                }
                val result = BurstResult(before, after, fused?.report, (outcome as? BurstOutcome.UseOriginal)?.reason, request.plan.size, saved, retained)
                main.execute { if (!closed) ui = ui.copy(phase = BurstPhase.DONE, result = result) }
            } catch (_: CancellationException) { main.execute(::fail) }
            catch (_: Exception) { main.execute(::fail) }
            catch (_: OutOfMemoryError) { main.execute(::fail) }
        }
    }
    private fun fail() { if (!closed) ui = ui.copy(phase = BurstPhase.FAILED) }
    private companion object { const val SPEED = "nanos-per-pixel-frame" }
}
