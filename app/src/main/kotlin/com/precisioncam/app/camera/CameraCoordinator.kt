package com.precisioncam.app.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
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
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.google.common.util.concurrent.ListenableFuture
import com.precisioncam.app.media.PhotoRepository
import com.precisioncam.app.media.PhotoWriteResult
import com.precisioncam.app.media.RetainedPhoto
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.performance.WorkloadBudget
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.*
import kotlinx.coroutines.*
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

private const val MIRROR_SELFIES = "mirror_selfies"

/** Process-lifetime photo workers; no Activity, surface or camera is retained in this object. */
private object PhotoWorkers {
    val capture = Executors.newSingleThreadExecutor()
    val media = Executors.newSingleThreadExecutor()
    val memory = Semaphore(1)
}

enum class CameraNotice { STARTING, READY, SAVED, RETAINED, STORAGE_FULL, SAVE_FAILED, EXPORTED, PERMISSION, NO_CAMERA, CAMERA_FAILED, COOLING, CONTROL_FAILED, FOCUSED, FOCUS_NOT_LOCKED, METERED, TIMER_MISSED }
data class CameraChoice(val id: String, val facing: Facing, val logical: Boolean)
enum class BindingIssuePoint { UNSPECIFIED, PROVIDER_TIMEOUT, PROVIDER_ERROR, BIND_EXCEPTION, BIND_TIMEOUT, CONFIGURE_FAILED,
    SESSION_REPLACED, SURFACE_CHANGED, SURFACE_CANCELLED, PREVIEW_IDLE, NATIVE_ERROR, NATIVE_RECOVERABLE_WAIT }
data class BindingIssue(val point: BindingIssuePoint, val mode: CameraMode, val preview: PreviewLifecycle, val nativeErrorCode: Int?)
data class CameraUiState(
    val camera: CameraState = CameraState(), val permission: CameraPermission = CameraPermission.DENIED,
    val choices: List<CameraChoice> = emptyList(), val selected: String? = null,
    val capabilities: CameraCapabilities? = null, val zoom: Float = 1f, val ev: Int = 0,
    val zoomControl: ZoomControlState? = null,
    val torchOn: Boolean = false, val selfTimer: SelfTimer = SelfTimer.OFF, val countdown: Int? = null,
    val flash: FlashSetting = FlashSetting.OFF, val mirrorSelfies: Boolean = false, val controlsBusy: Boolean = false, val ioBusy: Boolean = false,
    val captureInFlight: Boolean = false, val retained: List<RetainedPhoto> = emptyList(),
    val lastPublished: Uri? = null, val thermal: ThermalState = ThermalState.UNKNOWN,
    val notice: CameraNotice = CameraNotice.STARTING,
    val focusFeedback: FocusFeedback = FocusFeedback.IDLE,
    val previewDimensions: PhotoDimensions? = null,
    val photoDimensions: PhotoDimensions? = null,
    val measurements: CaptureMeasurements? = null,
    val resolutionInventory: JpegResolutionInventory? = null,
    val requestedPhotoDimensions: PhotoDimensions? = null,
    val recording: VideoUiState = VideoUiState(),
    val extensions: ExtensionInventory? = null,
    val professional: ProfessionalCameraInventory? = null,
)

/** Camera commands/state/effects are serialized on main; JPEG and provider IO use separate bounded workers. */
@androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
class CameraCoordinator(context: Context) : CaptureSession {
    private val trace = BindingTrace()
    fun bindingTrace(): String = trace.json()
    private fun trace(point: String, token: SessionGeneration? = state.generation, code: Int? = null, width: Int? = null, height: Int? = null, candidate: Int? = null, retry: Boolean? = null, nativeState: String? = null) =
        trace.add(point, token?.number, state.mode.name, code, width, height, candidate, retry, nativeState)
    private fun traceCause(point: String, token: SessionGeneration, error: Throwable?) {
        if (error == null) return
        trace(point, token, when(error) { is android.hardware.camera2.CameraAccessException -> 100 + error.reason
            is IllegalArgumentException -> 1; is IllegalStateException -> 2; is SecurityException -> 3; else -> 0 })
    }
    private val bindingIssues = java.util.ArrayDeque<BindingIssue>()
    fun bindingDiagnostics(): List<BindingIssue> = bindingIssues.toList()
    private fun noteBinding(point: BindingIssuePoint, nativeCode: Int? = null) {
        if (bindingIssues.size == 8) bindingIssues.removeFirst()
        bindingIssues.addLast(BindingIssue(point, state.mode, state.preview, nativeCode))
    }
    private val app = context.applicationContext
    private val main = ContextCompat.getMainExecutor(app)
    private val extensionDiscovery = ExtensionDiscovery(app)
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val captureExecutor = PhotoWorkers.capture
    private val mediaExecutor = PhotoWorkers.media
    private val memoryPermit = PhotoWorkers.memory
    private val captureId = AtomicReference<String?>(null)
    private val probe = AndroidCapabilityProbe(app)
    private val frames = FrameMeasurements()
    private val responsiveness = PreviewResponsivenessMonitor()
    private val repository = PhotoRepository(app)
    private val preferences = app.getSharedPreferences("camera-permission", Context.MODE_PRIVATE)
    private val capturePreferences = app.getSharedPreferences("capture", Context.MODE_PRIVATE)
    private val processNonce = UUID.randomUUID().toString()
    private var owner: LifecycleOwner? = null
    private var view: PreviewView? = null
    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var boundCamera: Camera? = null
    private var observation: BindingObservation? = null
    private var binding: SessionGeneration? = null
    private var configuredSession: CameraCaptureSession? = null
    private var description: CameraDescription? = null
    private var surfaceSize: Size? = null
    private var streamObserver: Observer<PreviewView.StreamState>? = null
    private var cameraObserver: Observer<androidx.camera.core.CameraState>? = null
    private var torchObserver: Observer<Int>? = null
    private var countdownJob: Job? = null
    private var opening = false
    private var openVersion = 0L
    private var controlVersion = 0L
    private var lastRationale = false
    private var foreground = false
    private var disposed = false
    private var terminal: ((CaptureOutcome) -> Unit)? = null
    private var eventSink: ((CameraEvent) -> Unit)? = null
    private val display = app.getSystemService(DisplayManager::class.java)
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) { if (view?.display?.displayId == displayId) updateRotation() }
    }
    var ui by mutableStateOf(CameraUiState(mirrorSelfies = capturePreferences.getBoolean(MIRROR_SELFIES, false)))
        private set
    private val zoomController = CameraZoomController(handler, main,
        { usable(it) && state.preview == PreviewLifecycle.ACTIVE }, ::controlsAllowed,
        { value -> ui = ui.copy(zoomControl = value, zoom = value?.confirmedRatio?.toFloat() ?: ui.zoom) },
        { ui = ui.copy(notice = CameraNotice.CONTROL_FAILED); if (!granted()) send(CameraEvent.PermissionRevoked) })
    fun zoomDiagnostics(): String {
        fun cadence(value: com.precisioncam.core.performance.CadenceSnapshot?) = if (value == null) org.json.JSONObject.NULL else
            org.json.JSONObject().put("intervals", value.intervals).put("median_ms", value.medianNanos?.div(1_000_000.0) ?: org.json.JSONObject.NULL)
                .put("p95_ms", value.p95Nanos?.div(1_000_000.0) ?: org.json.JSONObject.NULL).put("worst_ms", value.maxNanos?.div(1_000_000.0) ?: org.json.JSONObject.NULL)
        val snapshot = previewResponsiveness()
        return zoomController.diagnostics().put("ui_callback_gaps", cadence(snapshot?.uiCallbackGaps))
            .put("preview_result_gaps", cadence(snapshot?.previewResultGaps)).toString()
    }
    fun requestedZoomRatio(): Float? = zoomController.requestedRatio()
    internal val video by lazy { VideoFeatureController(app, main,
        changed = { if (!disposed) ui = ui.copy(recording = it) },
        event = ::videoEvent,
        canStart = { id, token -> state.video.id == id && state.video.phase == RecordingState.STARTING && state.mode == CameraMode.VIDEO && usable(token) },
        interruption = { id -> state.video.takeIf { it.id == id }?.interruption }, thermal = { ui.thermal }, phase = { state.video.phase }) }
    override val state: CameraState get() = ui.camera
    fun previewResponsiveness(): PreviewResponsiveness? =
        if (state.preview == PreviewLifecycle.ACTIVE && state.generation?.let(::usable) == true) responsiveness.snapshot() else null
    private val thermal = ThermalMonitor(app) { current, blocked, recovered ->
        ui = ui.copy(thermal = current)
        if (blocked && !state.thermalBlocked) { send(CameraEvent.CriticalThermal); ui = ui.copy(notice = CameraNotice.COOLING) }
        else video.enforceThermal(current)
        if (recovered && state.thermalBlocked) {
            send(CameraEvent.ThermalRecovered)
            ui = ui.copy(notice = CameraNotice.STARTING)
            maybeOpen()
        }
    }
    private val lifecycle = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) { foreground = true; thermal.foreground(true); permissionChanged(); maybeOpen() }
        override fun onResume(owner: LifecycleOwner) { permissionChanged(); maybeOpen() }
        override fun onStop(owner: LifecycleOwner) {
            foreground = false; thermal.foreground(false); opening = false
            send(CameraEvent.Backgrounded)
        }
    }
    init {
        thermal.start()
        display.registerDisplayListener(displayListener, handler)
        mediaExecutor.execute { runCatching { repository.reconcile() }; refreshInventory() }
        video.refresh()
    }
    fun attach(owner: LifecycleOwner, previewView: PreviewView) {
        if (disposed || (view === previewView && this.owner === owner)) return
        detach()
        this.owner = owner; view = previewView
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FIT_CENTER
        owner.lifecycle.addObserver(lifecycle)
    }
    fun detach(previewView: PreviewView? = view) {
        if (previewView !== view) return
        owner?.lifecycle?.removeObserver(lifecycle)
        if (view != null) send(CameraEvent.SessionInvalidated(InvalidationReason.SURFACE_RECREATED))
        view = null; owner = null; foreground = false; opening = false
        thermal.foreground(false)
    }
    private fun granted() = ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    fun permissionRequested() { preferences.edit { putBoolean("requested", true) } }
    fun permissionChanged(rationale: Boolean? = null) {
        video.checkPermissions()
        if (rationale != null) lastRationale = rationale
        val permission = PermissionPolicy.evaluate(granted(), preferences.getBoolean("requested", false), lastRationale)
        ui = ui.copy(permission = permission)
        if (permission != CameraPermission.GRANTED) {
            if (state.permissionGranted || state.preview != PreviewLifecycle.AWAITING_PERMISSION) send(CameraEvent.PermissionRevoked)
            ui = ui.copy(notice = CameraNotice.PERMISSION)
        } else maybeOpen()
    }
    private fun generation(id: String): SessionGeneration {
        val number = state.generation?.number ?: -1
        check(number < Long.MAX_VALUE)
        return SessionGeneration(id, processNonce, number + 1)
    }
    private fun usable(token: SessionGeneration) = !disposed && foreground && granted() && !state.thermalBlocked && binding == token && state.generation == token
    private fun maybeOpen() {
        if (disposed || !foreground || !granted() || state.thermalBlocked || view == null || opening || binding != null) return
        if (state.preview == PreviewLifecycle.ERROR) return // Only bounded Retry or explicit UserRetry leaves ERROR.
        opening = true
        val requestVersion = ++openVersion
        handler.postDelayed({
            if (!disposed && opening && openVersion == requestVersion && foreground) fail(CameraError.BIND_FAILED, point = BindingIssuePoint.PROVIDER_TIMEOUT)
        }, 12_000)
        ui = ui.copy(notice = CameraNotice.STARTING)
        val future = try { ProcessCameraProvider.getInstance(app) } catch (_: Exception) {
            opening = false; fail(CameraError.BIND_FAILED, point = BindingIssuePoint.PROVIDER_ERROR); return
        }
        future.addListener({
            if (requestVersion != openVersion) return@addListener
            if (disposed || !foreground || view == null || !granted() || state.thermalBlocked || binding != null) return@addListener
            try {
                provider = future.get()
                val tokens = provider!!.availableCameraInfos.map { info ->
                    val id = Camera2CameraInfo.from(info).cameraId
                    if (state.preview == PreviewLifecycle.DISCOVERING && state.generation?.cameraId == id) state.generation!!
                    else generation(id).let { next ->
                        // Switching away from a DISCOVERING placeholder invalidates it once
                        // before Open; the new camera must still have a strictly newer token.
                        if (state.preview == PreviewLifecycle.DISCOVERING) { check(next.number < Long.MAX_VALUE); next.copy(number = next.number + 1) } else next
                    }
                }
                ui = ui.copy(controlsBusy = true)
                scope.launch {
                    val descriptions = withContext(Dispatchers.IO) { tokens.mapNotNull { runCatching { probe.describe(it) }.getOrNull() } }
                    if (requestVersion != openVersion) return@launch
                    opening = false
                    if (disposed || !foreground || view == null || !granted() || state.thermalBlocked || binding != null) return@launch
                    bind(descriptions)
                }
            }
            catch (_: Exception) { fail(if (granted()) CameraError.BIND_FAILED else CameraError.PERMISSION_REVOKED, point = BindingIssuePoint.PROVIDER_ERROR) }
        }, main)
    }
    private fun bind(descriptions: List<CameraDescription>) {
        val provider = provider ?: return
        val view = view ?: return
        val owner = owner ?: return
        if (!foreground || !granted() || state.thermalBlocked) return
        val choices = descriptions.map { CameraChoice(it.capabilities.cameraId, it.capabilities.facing, it.logical) }
        val selected = choices.firstOrNull { it.id == ui.selected } ?: choices.firstOrNull { it.facing == Facing.BACK } ?: choices.firstOrNull()
        val selectedDescription = descriptions.firstOrNull { it.capabilities.cameraId == selected?.id }
        ui = ui.copy(choices = choices, selected = selected?.id, controlsBusy = true, zoom = 1f, ev = 0, flash = FlashSetting.OFF, torchOn = false, focusFeedback = FocusFeedback.IDLE)
        val id = selected?.id ?: "unselected"
        if (state.preview != PreviewLifecycle.DISCOVERING || state.generation?.cameraId != id) {
            if (state.preview !in setOf(PreviewLifecycle.CLOSED, PreviewLifecycle.SUSPENDED, PreviewLifecycle.AWAITING_PERMISSION)) send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))
            if (!send(CameraEvent.Open(true, selectedDescription?.capabilities?.generation ?: generation(id)))) return
        }
        if (selected == null) { fail(CameraError.NO_CAMERA, autoRetry = false); return }
        val token = state.generation ?: return
        trace.begin(token.number, choices.indexOf(selected), state.mode.name); trace("BIND_BEGIN", token)
        try {
            check(selectedDescription?.capabilities?.generation == token)
            description = selectedDescription
            binding = token; observation = BindingObservation(token)
            frames.reset(token)
            fun measurementCallback(previewSource: Boolean) = object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                    val timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP) ?: return
                    frames.add(token, FrameMeasurement(timestamp, result.get(CaptureResult.SENSOR_EXPOSURE_TIME), result.get(CaptureResult.SENSOR_SENSITIVITY),
                        result.get(CaptureResult.CONTROL_AF_STATE), result.get(CaptureResult.CONTROL_AE_STATE), result.get(CaptureResult.CONTROL_AF_MODE), result.get(CaptureResult.LENS_FOCUS_DISTANCE)))
                    val intent = request.get(CaptureRequest.CONTROL_CAPTURE_INTENT)
                    if (previewSource && (intent == CaptureRequest.CONTROL_CAPTURE_INTENT_PREVIEW || intent == CaptureRequest.CONTROL_CAPTURE_INTENT_VIDEO_RECORD)) responsiveness.previewResult(token, timestamp)
                }
            }
            send(CameraEvent.ProbeCompleted(token))
            trace("REQUEST_PREVIEW", token, code = 34, width = 1280, height = if (state.mode == CameraMode.VIDEO) 720 else 960)
            val previewBuilder = Preview.Builder().setDynamicRange(DynamicRange.SDR).setTargetRotation(rotation())
                .setResolutionSelector(selector(if (state.mode == CameraMode.VIDEO) Size(1280, 720) else Size(1280, 960), state.mode == CameraMode.VIDEO))
            Camera2Interop.Extender(previewBuilder).setSessionCaptureCallback(measurementCallback(true))
            Camera2Interop.Extender(previewBuilder).setDeviceStateCallback(object : android.hardware.camera2.CameraDevice.StateCallback() {
                override fun onOpened(camera: android.hardware.camera2.CameraDevice) { main.execute { trace("DEVICE_OPENED", token) } }
                override fun onDisconnected(camera: android.hardware.camera2.CameraDevice) { main.execute { trace("DEVICE_DISCONNECTED", token) } }
                override fun onError(camera: android.hardware.camera2.CameraDevice, error: Int) { main.execute { trace("DEVICE_ERROR", token, error) } }
                override fun onClosed(camera: android.hardware.camera2.CameraDevice) { main.execute { trace("DEVICE_CLOSED", token) } }
            })
            Camera2Interop.Extender(previewBuilder).setSessionStateCallback(object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) { main.execute {
                    if (!usable(token)) return@execute
                    // Recorder can reactivate its encoder surface within the same CameraX binding.
                    // A mode/quality/surface rebind still creates a fresh generation.
                    if (configuredSession != null && configuredSession !== session && state.mode == CameraMode.PHOTO) { fail(CameraError.BIND_FAILED, point = BindingIssuePoint.SESSION_REPLACED); return@execute }
                    trace("CONFIGURED", token)
                    configuredSession = session; observation?.configured(token); ready(token)
                } }
                override fun onConfigureFailed(session: CameraCaptureSession) { main.execute { trace("CONFIGURE_FAILED", token); if (usable(token)) fail(CameraError.BIND_FAILED, point = BindingIssuePoint.CONFIGURE_FAILED) } }
                override fun onClosed(session: CameraCaptureSession) { main.execute { trace("SESSION_CLOSED", token) } }
            })
            val preview = previewBuilder.build()
            val useCases = mutableListOf<androidx.camera.core.UseCase>(preview)
            if (state.mode == CameraMode.PHOTO) {
            val preferred = description!!.resolutions.ordinaryRequest(token)
                ?: throw IllegalStateException("No bounded standard JPEG size")
            trace("REQUEST_STILL", token, width = preferred.width, height = preferred.height)
            ui = ui.copy(resolutionInventory = description!!.resolutions, requestedPhotoDimensions = preferred)
            val captureBuilder = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setOutputFormat(ImageCapture.OUTPUT_FORMAT_JPEG).setJpegQuality(JpegCapturePolicy.JPEG_QUALITY)
                .setTargetRotation(rotation()).setResolutionSelector(ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy(Size(preferred.width, preferred.height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .setAllowedResolutionMode(ResolutionSelector.PREFER_CAPTURE_RATE_OVER_HIGHER_RESOLUTION)
                    .setResolutionFilter { sizes, _ -> sizes.filter { it.width.toLong() * it.height <= JpegCapturePolicy.MAX_PIXELS } }.build())
            Camera2Interop.Extender(captureBuilder).setSessionCaptureCallback(measurementCallback(false))
            val capture = captureBuilder.build()
            imageCapture = capture; useCases += capture
            } else {
                val info = provider.availableCameraInfos.first { Camera2CameraInfo.from(it).cameraId == selected.id }
                useCases += video.build(info, rotation(), selected.id)
                trace("REQUEST_VIDEO", token, candidate = video.ui.eligibleQualities.indexOf(video.ui.selectedQuality).takeIf { it >= 0 })
                ui = ui.copy(resolutionInventory = description!!.resolutions, requestedPhotoDimensions = null)
            }
            this.preview = preview
            preview.setSurfaceProvider(main) { request ->
                if (!usable(token)) { trace("STALE_SURFACE", token); request.willNotProvideSurface(); return@setSurfaceProvider }
                trace("SURFACE_REQUEST", token, width = request.resolution.width, height = request.resolution.height)
                if (surfaceSize != null && surfaceSize != request.resolution) { request.willNotProvideSurface(); fail(CameraError.BIND_FAILED, point = BindingIssuePoint.SURFACE_CHANGED); return@setSurfaceProvider }
                surfaceSize = request.resolution
                request.addRequestCancellationListener(main) { trace("SURFACE_CANCELLED", token); if (usable(token)) fail(CameraError.CAMERA_DISCONNECTED, point = BindingIssuePoint.SURFACE_CANCELLED) }
                view.surfaceProvider.onSurfaceRequested(request)
                ready(token)
            }
            var sawIdle = view.previewStreamState.value != PreviewView.StreamState.STREAMING
            val observer = Observer<PreviewView.StreamState> { stream ->
                if (!usable(token)) return@Observer
                if (stream == PreviewView.StreamState.IDLE) {
                    sawIdle = true
                    if (state.preview == PreviewLifecycle.ACTIVE) fail(CameraError.CAMERA_DISCONNECTED, point = BindingIssuePoint.PREVIEW_IDLE)
                } else if (stream == PreviewView.StreamState.STREAMING && sawIdle) { observation?.streaming(token); ready(token) }
            }
            streamObserver = observer; view.previewStreamState.observe(owner, observer)
            val camera = provider.bindToLifecycle(owner, CameraSelector.Builder().addCameraFilter { infos -> infos.filter { Camera2CameraInfo.from(it).cameraId == selected.id } }.build(), *useCases.toTypedArray())
            trace("BIND_RETURN", token)
            preview.resolutionInfo?.resolution?.let { trace("SELECTED_PREVIEW", token, code = 34, width = it.width, height = it.height) }
            (imageCapture?.resolutionInfo?.resolution ?: video.useCase?.resolutionInfo?.resolution)?.let {
                trace("SELECTED_OUTPUT", token, code = if (state.mode == CameraMode.PHOTO) 256 else 34, width = it.width, height = it.height)
            }
            if (!usable(token)) return
            boundCamera = camera
            val cameraStateObserver = Observer<androidx.camera.core.CameraState> { cameraState ->
                trace("NATIVE_STATE", token, cameraState.error?.code, nativeState = cameraState.type.name)
                if (!usable(token)) return@Observer
                cameraState.error?.let { error ->
                    traceCause("NATIVE_CAUSE", token, error.cause)
                    if (BindingErrorPolicy.awaitExistingDeadline(state.preview, error.type == androidx.camera.core.CameraState.ErrorType.RECOVERABLE))
                        noteBinding(BindingIssuePoint.NATIVE_RECOVERABLE_WAIT, error.code)
                    else fail(if (granted()) BindingErrorPolicy.failure(error.code == androidx.camera.core.CameraState.ERROR_STREAM_CONFIG) else CameraError.PERMISSION_REVOKED,
                        autoRetry = BindingErrorPolicy.automaticRetry(error.type == androidx.camera.core.CameraState.ErrorType.CRITICAL,
                            error.code == androidx.camera.core.CameraState.ERROR_STREAM_CONFIG, state.mode == CameraMode.VIDEO && video.alternativeBindingCandidate()),
                        point = BindingIssuePoint.NATIVE_ERROR, nativeCode = error.code)
                }
            }
            cameraObserver = cameraStateObserver; camera.cameraInfo.cameraState.observe(owner, cameraStateObserver)
            // Only an acknowledged command turns the indicator on; the system may turn the light off by itself.
            val lightObserver = Observer<Int> { value -> if (usable(token) && value == TorchState.OFF && ui.torchOn) ui = ui.copy(torchOn = false) }
            torchObserver = lightObserver; camera.cameraInfo.torchState.observe(owner, lightObserver)
            handler.postDelayed({ if (usable(token) && state.preview == PreviewLifecycle.BINDING) fail(CameraError.BIND_FAILED, point = BindingIssuePoint.BIND_TIMEOUT) }, 12_000)
        } catch (error: Exception) {
            traceCause("BIND_CAUSE", token, error)
            // A synchronous observer may have already failed/released this generation.
            // Its enclosing bind exception must not fail or consume a retry of a newer one.
            if (usable(token)) fail(if (granted()) CameraError.BIND_FAILED else CameraError.PERMISSION_REVOKED, point = BindingIssuePoint.BIND_EXCEPTION)
            else trace("STALE_BIND_EXCEPTION", token)
        }
    }
    private fun selector(size: Size, video: Boolean = false) = ResolutionSelector.Builder()
        .setAspectRatioStrategy(if (video) AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY else AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        .setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()
    private fun ready(token: SessionGeneration) {
        if (!usable(token) || state.preview != PreviewLifecycle.BINDING) return
        val previewSize = surfaceSize ?: return
        val output = if (state.mode == CameraMode.PHOTO) imageCapture?.resolutionInfo?.resolution else video.useCase?.resolutionInfo?.resolution
        output ?: return
        trace("NEGOTIATED_OUTPUT", token, width = output.width, height = output.height)
        val configuration = SessionConfiguration(setOf(
            StreamSpec(OutputFormat.PRIVATE_PREVIEW, previewSize.width, previewSize.height, StreamRole.PREVIEW),
            if (state.mode == CameraMode.PHOTO) StreamSpec(OutputFormat.JPEG, output.width, output.height, StreamRole.STILL)
            else StreamSpec(OutputFormat.PRIVATE_ENCODER, output.width, output.height, StreamRole.VIDEO),
        ))
        val verified = (if (state.mode == CameraMode.PHOTO) observation?.verified(configuration, token) else observation?.verifiedVideo(configuration, token)) ?: return
        val capabilities = description?.capabilities ?: return
        ui = ui.copy(capabilities = capabilities.copy(sessions = listOf(verified)), notice = CameraNotice.READY,
            previewDimensions = PhotoDimensions(previewSize.width, previewSize.height),
            photoDimensions = if (state.mode == CameraMode.PHOTO) PhotoDimensions(output.width, output.height) else null)
        if (send(CameraEvent.PreviewStarted(token))) {
            ui = ui.copy(professional = description?.professional)
            provider?.let { currentProvider -> extensionDiscovery.discover(currentProvider, token) { inventory ->
                if (!disposed && usable(token)) ui = ui.copy(extensions = inventory)
            } }
            responsiveness.start(token)
            runCatching { qualifyControls(token) }.onFailure { ui = ui.copy(controlsBusy = false, notice = CameraNotice.CONTROL_FAILED) }
        }
    }
    private fun evidence(token: SessionGeneration, source: String) = CapabilityEvidence(Support.VERIFIED, source, EvidenceOrigin.DEVICE_OBSERVATION, token)
    private fun controls(update: (ControlCapabilities) -> ControlCapabilities) {
        val capabilities = ui.capabilities ?: return
        ui = ui.copy(capabilities = capabilities.copy(controls = update(capabilities.controls)))
    }
    private fun qualifyControls(token: SessionGeneration) {
        val camera = boundCamera ?: return
        var remaining = 0
        var accepting = true
        fun <T> qualify(future: ListenableFuture<T>, success: (T) -> Unit) {
            remaining++
            future.addListener({
                if (!usable(token) || !accepting) return@addListener
                runCatching { success(future.get()) }
                remaining--; if (remaining == 0) ui = ui.copy(controlsBusy = false)
            }, main)
        }
        val zoom = camera.cameraInfo.zoomState.value
        if (zoom != null) qualify(camera.cameraControl.setZoomRatio(zoom.zoomRatio)) {
            val observed = camera.cameraInfo.zoomState.value ?: return@qualify
            val descriptor = ZoomCapability(observed.minZoomRatio.toDouble(), observed.maxZoomRatio.toDouble())
            controls { it.copy(zoom = VerifiedControl(descriptor, evidence(token, "Bound CameraX zoom range and successful neutral zoom command"))) }
            ui = ui.copy(zoom = observed.zoomRatio)
            zoomController.start(camera, token, ZoomRange(descriptor.minRatio, descriptor.maxRatio), observed.zoomRatio.toDouble())
        }
        val exposure = camera.cameraInfo.exposureState
        if (exposure.isExposureCompensationSupported && exposure.exposureCompensationStep.numerator > 0) {
            val descriptor = ExposureCompensation(exposure.exposureCompensationRange.lower, exposure.exposureCompensationRange.upper,
                EvStep(exposure.exposureCompensationStep.numerator, exposure.exposureCompensationStep.denominator))
            qualify(camera.cameraControl.setExposureCompensationIndex(exposure.exposureCompensationIndex)) { actual ->
                controls { it.copy(exposureCompensation = VerifiedControl(descriptor, evidence(token, "Bound CameraX exposure range and acknowledged neutral index"))) }
                ui = ui.copy(ev = actual)
            }
        }
        if (camera.cameraInfo.hasFlashUnit()) qualify(camera.cameraControl.enableTorch(false)) {
            if (camera.cameraInfo.torchState.value == TorchState.OFF) {
                val capabilities = ui.capabilities ?: return@qualify
                ui = ui.copy(capabilities = capabilities.copy(features = capabilities.features + (Feature.FLASH to evidence(token, "CameraX flash unit and acknowledged torch OFF command; pulse execution remains per capture"))))
            }
        }
        val focus = description?.capabilities?.controls?.focus?.descriptor
        val point = view?.meteringPointFactory?.createPoint((view?.width ?: 0) / 2f, (view?.height ?: 0) / 2f)
        if (focus != null && point != null) {
            val flags = (if (focus.supportsTapAf) FocusMeteringAction.FLAG_AF else 0) or (if (focus.supportsTapAe) FocusMeteringAction.FLAG_AE else 0)
            if (flags != 0) {
                val action = FocusMeteringAction.Builder(point, flags).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                if (camera.cameraInfo.isFocusMeteringSupported(action)) qualify(camera.cameraControl.startFocusAndMetering(action)) {
                    controls { it.copy(focus = VerifiedControl(focus, evidence(token, "Bound supported CameraX metering action completed; focus success remains scene dependent"))) }
                }
            }
        }
        if (remaining == 0) ui = ui.copy(controlsBusy = false)
        handler.postDelayed({ accepting = false; if (usable(token)) ui = ui.copy(controlsBusy = false) }, 4_000)
    }
    fun switchCamera() {
        if (state.photo.busy || state.video.busy || ui.controlsBusy || ui.ioBusy || ui.captureInFlight || ui.choices.size < 2) return
        val old = ui.choices.firstOrNull { it.id == ui.selected }
        val next = ui.choices.firstOrNull { it.id != old?.id && it.facing != old?.facing } ?: ui.choices.firstOrNull { it.id != old?.id } ?: return
        if (!send(CameraEvent.SessionInvalidated(InvalidationReason.CAMERA_SWITCH))) return
        ui = ui.copy(selected = next.id); maybeOpen()
    }
    fun retry() {
        if (state.thermalBlocked || !granted() || !foreground) return
        if (state.preview == PreviewLifecycle.ERROR) { if (send(CameraEvent.UserRetry)) maybeOpen() }
        else maybeOpen()
    }
    private fun fail(error: CameraError, autoRetry: Boolean = true, point: BindingIssuePoint = BindingIssuePoint.UNSPECIFIED, nativeCode: Int? = null) {
        if (disposed) return
        noteBinding(point, nativeCode)
        trace("FAILURE", code = nativeCode, retry = autoRetry && error != CameraError.PERMISSION_REVOKED && foreground && state.retriesRemaining > 0 && !state.thermalBlocked)
        if (error == CameraError.BIND_FAILED && state.mode == CameraMode.VIDEO && !state.video.busy)
            ui.selected?.let(video::bindingFailed)
        if (state.generation == null) send(CameraEvent.Open(granted(), generation("unselected")))
        send(CameraEvent.CameraFailed(error))
        ui = ui.copy(notice = when (error) { CameraError.NO_CAMERA -> CameraNotice.NO_CAMERA; CameraError.PERMISSION_REVOKED -> CameraNotice.PERMISSION; else -> CameraNotice.CAMERA_FAILED })
        if (autoRetry && error != CameraError.PERMISSION_REVOKED && foreground && state.retriesRemaining > 0 && !state.thermalBlocked) {
            val expected = state.generation
            handler.postDelayed({ if (!disposed && foreground && granted() && state.generation == expected && send(CameraEvent.Retry)) maybeOpen() }, 400)
        }
    }
    private fun release() {
        val releasedGeneration = binding ?: state.generation
        trace("RELEASE_BEGIN", releasedGeneration)
        extensionDiscovery.invalidate()
        cancelCountdown()
        openVersion++; opening = false
        controlVersion++
        zoomController.clear()
        binding = null; observation?.invalidate(); observation = null; configuredSession = null; surfaceSize = null
        streamObserver?.let { view?.previewStreamState?.removeObserver(it) }; streamObserver = null
        cameraObserver?.let { boundCamera?.cameraInfo?.cameraState?.removeObserver(it) }; cameraObserver = null
        torchObserver?.let { boundCamera?.cameraInfo?.torchState?.removeObserver(it) }; torchObserver = null
        val oldPreview = preview; val oldCapture = imageCapture; val oldVideo = video.useCase
        preview = null; imageCapture = null; boundCamera = null
        val unbound = runCatching { provider?.unbind(*listOfNotNull(oldPreview, oldCapture, oldVideo).toTypedArray()) }.isSuccess
        trace(if (unbound) "UNBIND_RETURN" else "UNBIND_FAILED", releasedGeneration)
        video.unbound()
        frames.reset(null); responsiveness.stop()
        ui = ui.copy(capabilities = null, controlsBusy = false, flash = FlashSetting.OFF, torchOn = false, previewDimensions = null, photoDimensions = null, focusFeedback = FocusFeedback.IDLE, resolutionInventory = null, requestedPhotoDimensions = null, extensions = null, professional = null)
    }
    private fun send(event: CameraEvent): Boolean {
        val transition = CameraReducer.reduce(state, event) as? CameraTransition.Accepted ?: return false
        ui = ui.copy(camera = transition.state)
        runCatching { eventSink?.invoke(event) }
        if (CameraEffect.INVALIDATE_CAPABILITIES in transition.effects) ui = ui.copy(capabilities = null)
        if (CameraEffect.CANCEL_EXPOSURE in transition.effects) {
            captureId.set(null); complete(CaptureOutcome.Failed(CameraError.CANCELLED))
            handler.postDelayed({ if (!ui.ioBusy) ui = ui.copy(captureInFlight = false) }, 15_000)
        }
        if (CameraEffect.FINALIZE_VIDEO in transition.effects) video.stop()
        if (CameraEffect.RELEASE_CAMERA in transition.effects) release()
        return true
    }
    fun setSelfTimer(value: SelfTimer) { if (ui.countdown == null) ui = ui.copy(selfTimer = value) }
    /** Matches the mirrored front preview. Applies to later exposures from a front camera only. */
    fun setMirrorSelfies(value: Boolean) {
        capturePreferences.edit { putBoolean(MIRROR_SELFIES, value) }
        ui = ui.copy(mirrorSelfies = value)
    }
    /** Shutter action: exposes now, starts the countdown, or cancels a running one. */
    fun pressShutter() {
        if (ui.countdown != null) { cancelCountdown(); return }
        if (ui.selfTimer == SelfTimer.OFF) { takePhoto(); return }
        val token = state.generation ?: return
        if (state.mode != CameraMode.PHOTO || !controlsAllowed() || zoomController.hasWork()) return
        val seconds = ui.selfTimer.seconds
        ui = ui.copy(countdown = seconds)
        countdownJob = scope.launch {
            for (left in seconds downTo 1) { ui = ui.copy(countdown = left); delay(1_000) }
            countdownJob = null; ui = ui.copy(countdown = null)
            if (state.generation != token || !takePhoto()) ui = ui.copy(notice = CameraNotice.TIMER_MISSED)
        }
    }
    fun cancelCountdown() {
        countdownJob?.cancel(); countdownJob = null
        if (ui.countdown != null) ui = ui.copy(countdown = null)
    }
    /** False means that no exposure was requested. */
    fun takePhoto(): Boolean {
        if (state.mode != CameraMode.PHOTO || state.video.busy || ui.recording.storageBusy || ui.countdown != null) return false
        val camera = ui.capabilities ?: return false
        val current = state.generation ?: return false
        if (ui.controlsBusy || zoomController.hasWork() || ui.ioBusy || ui.captureInFlight || memoryPermit.availablePermits() == 0) return false
        val decision = PhotoPolicy.select(camera, current, granted(), StillOutput.JPEG, PhotoProfile.NATURAL,
            WorkloadBudget(0, 1, 0, ui.thermal, false)) as? PhotoDecision.Available ?: return false
        scope.launch { capture(decision) {} }
        return true
    }
    override suspend fun capture(decision: PhotoDecision.Available, onEvent: (CameraEvent) -> Unit): CaptureOutcome = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { continuation ->
            val current = state.generation
            val capture = imageCapture
            if (current == null || !usable(current) || capture == null || ui.ioBusy || ui.captureInFlight || ui.controlsBusy || zoomController.hasWork() ||
                decision.pipeline != PhotoPipeline.BASELINE_JPEG || decision.requestedProfile != PhotoProfile.NATURAL ||
                decision.plannedProfile != PhotoProfile.NATURAL || decision.recipe != null || ui.capabilities?.sessionFor(decision.session.configuration, current) == null) {
                continuation.resume(CaptureOutcome.Failed(if (granted()) CameraError.BIND_FAILED else CameraError.PERMISSION_REVOKED)); return@suspendCancellableCoroutine
            }
            val id = UUID.randomUUID().toString()
            if (!send(CameraEvent.Shutter(id))) { continuation.resume(CaptureOutcome.Failed(CameraError.CANCELLED)); return@suspendCancellableCoroutine }
            eventSink = onEvent; terminal = { if (continuation.isActive) continuation.resume(it) }
            captureId.set(id); ui = ui.copy(captureInFlight = true)
            val shutterNanos = SystemClock.elapsedRealtimeNanos()
            val realtimeTimestamps = description?.realtimeTimestamps == true
            val negotiated = capture.resolutionInfo?.resolution?.let { PhotoDimensions(it.width, it.height) }
            val facing = ui.capabilities?.facing ?: Facing.UNKNOWN
            val mirrored = facing == Facing.FRONT && ui.mirrorSelfies
            val requested = ui.requestedPhotoDimensions
            val inventory = ui.resolutionInventory
            continuation.invokeOnCancellation { main.execute {
                if (captureId.get() == id && state.photo.exposure == ExposureState.EXPOSING) {
                    send(CameraEvent.PhotoFailed(id, CameraError.CANCELLED)); captureId.set(null)
                    terminal = null; eventSink = null; ui = ui.copy(captureInFlight = false)
                    send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED)); maybeOpen()
                }
            } }
            handler.postDelayed({
                if (captureId.get() == id && state.photo.exposure == ExposureState.EXPOSING) {
                    send(CameraEvent.PhotoFailed(id, CameraError.CAPTURE_FAILED)); captureId.set(null)
                    ui = ui.copy(captureInFlight = false); complete(CaptureOutcome.Failed(CameraError.CAPTURE_FAILED)); fail(CameraError.CAPTURE_FAILED)
                }
            }, 15_000)
            try { capture.takePicture(captureExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val callbackNanos = SystemClock.elapsedRealtimeNanos()
                    if (captureId.get() != id) { image.close(); main.execute { if (captureId.get() == null) ui = ui.copy(captureInFlight = false) }; return }
                    var permit = false
                    try {
                        check(image.format == ImageFormat.JPEG && memoryPermit.tryAcquire().also { permit = it })
                        val buffer = image.planes[0].buffer.duplicate()
                        val length = buffer.remaining()
                        val runtime = Runtime.getRuntime()
                        val available = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
                        check(JpegAdmission.assess(length.toLong(), available) == null)
                        val copyStarted = SystemClock.elapsedRealtimeNanos()
                        val bytes = ByteArray(length); buffer.get(bytes)
                        val copyMillis = (SystemClock.elapsedRealtimeNanos() - copyStarted) / 1_000_000.0
                        val rotation = image.imageInfo.rotationDegrees
                        val sensorTimestamp = image.imageInfo.timestamp
                        val frame = frames.exact(current, sensorTimestamp)
                        val measurements = CaptureMeasurements(negotiated, PhotoDimensions(image.width, image.height), rotation,
                            capture.jpegQuality, (callbackNanos - shutterNanos) / 1_000_000.0,
                            CaptureTiming.shutterToExposureMillis(shutterNanos, frame?.timestampNanos, realtimeTimestamps), frame, facing = facing,
                            requested = requested, advertised = inventory, jpegCopyMillis = copyMillis,
                            responsiveness = responsiveness.snapshot(),
                            managedUsedBytesAfterCopy = runtime.totalMemory() - runtime.freeMemory(),
                            nativeAllocatedBytesAfterCopy = android.os.Debug.getNativeHeapAllocatedSize())
                        image.close()
                        main.execute {
                            if (disposed) {
                                mediaExecutor.execute { try { repository.save(bytes, rotation, publish = false, mirrored = mirrored) } finally { memoryPermit.release() } }
                                return@execute
                            }
                            val accepted = captureId.get() == id && state.photo.id == id && state.photo.exposure == ExposureState.EXPOSING
                            if (accepted) { send(CameraEvent.ExposureCompleted(id, false)); send(CameraEvent.SaveStarted(id)) }
                            ui = ui.copy(ioBusy = true)
                            if (accepted) ui = ui.copy(measurements = measurements)
                            mediaExecutor.execute {
                                val result = try { repository.save(bytes, rotation, publish = accepted, mirrored = mirrored) }
                                    catch (_: Exception) { PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)) }
                                    catch (_: OutOfMemoryError) { PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)) }
                                    finally { memoryPermit.release() }
                                main.execute {
                                    if (!disposed) {
                                        ui = ui.copy(ioBusy = false, captureInFlight = false)
                                        if (accepted) {
                                            val exact = measurements.exactFrame ?: frames.exact(current, sensorTimestamp)
                                            ui = ui.copy(measurements = measurements.copy(saved = result.measurement, exactFrame = exact, storageTimings = result.timings,
                                                shutterToExposureMillis = CaptureTiming.shutterToExposureMillis(shutterNanos, exact?.timestampNanos, realtimeTimestamps),
                                                shutterToStorageResultMillis = (SystemClock.elapsedRealtimeNanos() - shutterNanos) / 1_000_000.0))
                                        }
                                        if (accepted) applyOutcome(id, result, false)
                                    }
                                }
                                refreshInventory()
                            }
                        }
                    } catch (_: OutOfMemoryError) {
                        // Heap estimates cannot guarantee an allocation. Always release the sensor buffer/permit.
                        runCatching { image.close() }; if (permit) memoryPermit.release()
                        main.execute { captureFailed(id) }
                    } catch (_: Exception) {
                        runCatching { image.close() }; if (permit) memoryPermit.release()
                        main.execute { captureFailed(id) }
                    }
                }
                override fun onError(exception: ImageCaptureException) { main.execute { captureFailed(id) } }
            }) } catch (_: Exception) { captureFailed(id) }
        }
    }
    private fun captureFailed(id: String) {
        if (disposed || captureId.get() != id) {
            if (!disposed && captureId.get() == null && state.photo.id == id && !ui.ioBusy) ui = ui.copy(captureInFlight = false)
            return
        }
        val error = if (granted()) CameraError.CAPTURE_FAILED else CameraError.PERMISSION_REVOKED
        send(CameraEvent.PhotoFailed(id, error)); captureId.set(null)
        ui = ui.copy(captureInFlight = false, notice = CameraNotice.CAMERA_FAILED)
        complete(CaptureOutcome.Failed(error))
        if (!granted()) send(CameraEvent.PermissionRevoked)
    }
    private fun complete(outcome: CaptureOutcome) { val callback = terminal; terminal = null; eventSink = null; callback?.invoke(outcome) }
    private fun applyOutcome(id: String?, result: PhotoWriteResult, exported: Boolean) {
        when (val outcome = result.outcome) {
            is CaptureOutcome.Published -> { if (id != null) send(CameraEvent.MediaPublished(id, outcome.media)); ui = ui.copy(lastPublished = outcome.media.uri.value.toUri(), notice = if (exported) CameraNotice.EXPORTED else CameraNotice.SAVED) }
            is CaptureOutcome.Retained -> { if (id != null) send(CameraEvent.MediaRetained(id, outcome.media)); ui = ui.copy(notice = if (result.failure == CameraError.STORAGE_FULL) CameraNotice.STORAGE_FULL else CameraNotice.RETAINED) }
            is CaptureOutcome.Failed -> { if (id != null) send(CameraEvent.PhotoFailed(id, outcome.error)); ui = ui.copy(notice = if (outcome.error == CameraError.STORAGE_FULL) CameraNotice.STORAGE_FULL else CameraNotice.SAVE_FAILED) }
        }
        if (id != null && captureId.get() == id) { captureId.set(null); complete(result.outcome) }
    }
    private fun refreshInventory() {
        val items = runCatching { repository.retained() }.getOrDefault(emptyList())
        val last = runCatching { repository.lastPublished() }.getOrNull()
        main.execute { if (!disposed) ui = ui.copy(retained = items, lastPublished = last ?: ui.lastPublished) }
    }
    fun retrySave(token: String) = io(false) { repository.retry(token) }
    fun export(token: String, uri: Uri) = io(true) { repository.export(token, uri) }
    private fun io(exported: Boolean, action: () -> PhotoWriteResult) {
        if (ui.ioBusy || ui.captureInFlight || ui.countdown != null || state.video.busy || ui.recording.storageBusy) return
        ui = ui.copy(ioBusy = true)
        mediaExecutor.execute {
            val result = runCatching(action).getOrElse { PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)) }
            main.execute { if (!disposed) { ui = ui.copy(ioBusy = false); applyOutcome(null, result, exported) } }
            refreshInventory()
        }
    }
    fun privateViewUri(token: String): Uri = repository.privateViewUri(token)
    fun selectMode(mode: CameraMode) {
        if (ui.ioBusy || ui.captureInFlight || ui.recording.storageBusy) return
        if (send(CameraEvent.ModeRequested(mode))) maybeOpen()
    }
    fun selectVideoQuality(quality: String) {
        if (state.mode != CameraMode.VIDEO || state.photo.busy || state.video.busy || ui.ioBusy || ui.captureInFlight) return
        if (video.selectQuality(quality) && send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))) maybeOpen()
    }
    fun setVideoAudio(enabled: Boolean) { if (!state.video.busy) video.setAudio(enabled) }
    fun startVideo() {
        val generation = state.generation ?: return
        if (state.mode != CameraMode.VIDEO || state.video.busy || ui.controlsBusy || ui.ioBusy || ui.captureInFlight || ui.recording.storageBusy) return
        val id = UUID.randomUUID().toString()
        if (!send(CameraEvent.VideoStartRequested(id))) return
        video.reserve(id)
        video.diskAndStart { free ->
            if (state.generation != generation || disposed || state.video.id != id || state.video.phase != RecordingState.STARTING) {
                video.decline(id, RecordingError.CANCELLED); return@diskAndStart
            }
            val runtime = Runtime.getRuntime()
            val admission = VideoAdmissionPolicy.assess(ModePolicy.blockers(CameraMode.VIDEO, state, ui.capabilities, ui.thermal).minus(ModeBlock.BUSY).isEmpty(), granted(),
                video.ui.audioRequested, ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
                state.photo.busy || ui.ioBusy || ui.captureInFlight, free,
                runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()), ui.thermal)
            video.blocked(admission.blockers)
            val limits = admission.limits
            if (limits == null) { video.decline(id, RecordingError.RESOURCE_LIMIT); return@diskAndStart }
            if (!video.qualityAdmitted()) { video.blocked(setOf(VideoAdmissionBlock.QUALITY)); video.decline(id, RecordingError.RESOURCE_LIMIT); return@diskAndStart }
            video.start(id, generation, limits)
        }
    }
    fun stopVideo() { send(CameraEvent.VideoStopRequested) }
    fun pauseVideo() { if (state.video.phase == RecordingState.RECORDING) video.pause() }
    fun resumeVideo() { if (state.video.phase == RecordingState.PAUSED) video.resume() }
    private fun videoEvent(event: CameraEvent) {
        if (send(event) && event is CameraEvent.VideoFinalized) {
            if (!disposed) ui = ui.copy(notice = when (val result = event.result) {
                is RecordingResult.Published -> CameraNotice.SAVED
                is RecordingResult.Failed -> if (result.output is com.precisioncam.core.media.MediaOutput.Recoverable) CameraNotice.RETAINED else CameraNotice.SAVE_FAILED
            })
            maybeOpen()
        }
    }
    fun retryVideo(token: String) { if (!state.video.busy && !state.photo.busy && !ui.ioBusy) video.retry(token) }
    fun exportVideo(token: String, destination: Uri) { if (!state.video.busy && !state.photo.busy && !ui.ioBusy) video.retry(token, destination) }
    fun privateVideoUri(token: String): Uri = video.privateUri(token)
    fun videoSavedComposition(requestNanos: Long) = video.savedComposition(requestNanos)
    fun setZoom(ratio: Float) {
        zoomController.request(ratio.toDouble(), ZoomInput.PINCH)
    }
    fun setLinearZoom(linear: Float, accessibility: Boolean = false) =
        zoomController.request(linear.toDouble(), if (accessibility) ZoomInput.ACCESSIBILITY else ZoomInput.LINEAR_SLIDER)
    fun stepZoom(delta: Float) = zoomController.request(((zoomController.requestedRatio() ?: ui.zoom) + delta).toDouble(), ZoomInput.RATIO_ACTION)
    fun setExposure(index: Int) {
        val token = state.generation ?: return
        val descriptor = ui.capabilities?.controls?.exposureCompensation?.availableFor(token) ?: return
        if (!controlsAllowed()) return
        control(boundCamera?.cameraControl?.setExposureCompensationIndex(index.coerceIn(descriptor.minIndex, descriptor.maxIndex)), token) { actual -> ui = ui.copy(ev = actual) }
    }
    fun cycleFlash() = selectFlash(ui.flash.next())
    fun selectFlash(value: FlashSetting) {
        if (state.mode != CameraMode.PHOTO) return
        val token = state.generation ?: return
        if (ui.torchOn || !controlsAllowed() || ui.capabilities?.supports(Feature.FLASH, token) != true) return
        imageCapture?.flashMode = when (value) {
            FlashSetting.OFF -> ImageCapture.FLASH_MODE_OFF
            FlashSetting.AUTO -> ImageCapture.FLASH_MODE_AUTO
            FlashSetting.ON -> ImageCapture.FLASH_MODE_ON
        }
        ui = ui.copy(flash = value)
    }
    fun toggleTorch() {
        val token = state.generation ?: return
        val camera = boundCamera ?: return
        if (!controlsAllowed() || ui.capabilities?.supports(Feature.FLASH, token) != true) return
        val enabled = !ui.torchOn
        if (enabled) { imageCapture?.flashMode = ImageCapture.FLASH_MODE_OFF; ui = ui.copy(flash = FlashSetting.OFF) }
        control(camera.cameraControl.enableTorch(enabled), token) { ui = ui.copy(torchOn = camera.cameraInfo.torchState.value == TorchState.ON) }
    }
    fun focus(x: Float, y: Float): Boolean {
        val token = state.generation ?: return false
        val descriptor = ui.capabilities?.controls?.focus?.availableFor(token) ?: return false
        val view = view ?: return false
        if (!controlsAllowed()) return false
        val flags = (if (descriptor.supportsTapAf) FocusMeteringAction.FLAG_AF else 0) or (if (descriptor.supportsTapAe) FocusMeteringAction.FLAG_AE else 0)
        if (flags == 0) return false
        val point = view.meteringPointFactory.createPoint(x.coerceIn(0f, view.width.toFloat()), y.coerceIn(0f, view.height.toFloat()))
        val action = FocusMeteringAction.Builder(point, flags).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        if (boundCamera?.cameraInfo?.isFocusMeteringSupported(action) != true) return false
        ui = ui.copy(focusFeedback = FocusFeedback.WORKING)
        control(boundCamera?.cameraControl?.startFocusAndMetering(action), token) { result ->
            ui = ui.copy(focusFeedback = FocusFeedbackPolicy.completed(descriptor.type, descriptor.supportsTapAf, result.isFocusSuccessful),
                notice = if (!descriptor.supportsTapAf) CameraNotice.METERED else if (result.isFocusSuccessful) CameraNotice.FOCUSED else CameraNotice.FOCUS_NOT_LOCKED)
        }
        return true
    }
    fun centerFocus() { view?.let { focus(it.width / 2f, it.height / 2f) } }
    /** A running countdown freezes the composition, so the exposure cannot meet a pending command. */
    private fun controlsAllowed() = ui.countdown == null && foreground && granted() && !state.thermalBlocked && state.preview == PreviewLifecycle.ACTIVE && !state.photo.busy && !ui.controlsBusy && !ui.ioBusy && !ui.captureInFlight &&
        !ui.recording.storageBusy && state.video.phase !in setOf(RecordingState.STARTING, RecordingState.FINALIZING)
    private fun <T> control(future: ListenableFuture<T>?, token: SessionGeneration, success: (T) -> Unit) {
        if (future == null) return
        val operation = ++controlVersion
        ui = ui.copy(controlsBusy = true)
        future.addListener({
            if (!usable(token) || operation != controlVersion) return@addListener
            runCatching { success(future.get()) }.onFailure { ui = ui.copy(notice = CameraNotice.CONTROL_FAILED, focusFeedback = if (ui.focusFeedback == FocusFeedback.WORKING) FocusFeedback.FAILED else ui.focusFeedback); if (!granted()) send(CameraEvent.PermissionRevoked) }
            ui = ui.copy(controlsBusy = false)
        }, main)
        handler.postDelayed({ if (usable(token) && operation == controlVersion && ui.controlsBusy) {
            controlVersion++; future.cancel(true); ui = ui.copy(controlsBusy = false, notice = CameraNotice.CONTROL_FAILED, focusFeedback = if (ui.focusFeedback == FocusFeedback.WORKING) FocusFeedback.FAILED else ui.focusFeedback)
        } }, 4_000)
    }
    private fun rotation() = view?.display?.rotation ?: Surface.ROTATION_0
    fun updateRotation() { imageCapture?.targetRotation = rotation(); preview?.targetRotation = rotation(); if (!state.video.busy) video.useCase?.targetRotation = rotation() }
    override suspend fun close() { withContext(Dispatchers.Main.immediate) { dispose() } }
    fun dispose() {
        if (disposed) return
        detach(); disposed = true; thermal.close(); display.unregisterDisplayListener(displayListener)
        complete(CaptureOutcome.Failed(CameraError.CANCELLED)); scope.cancel()
        handler.removeCallbacksAndMessages(null)
        // Process-lifetime workers finish already acquired media; they retain no camera/surface.
    }
}
