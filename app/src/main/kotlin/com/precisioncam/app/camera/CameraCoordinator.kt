package com.precisioncam.app.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.google.common.util.concurrent.ListenableFuture
import com.precisioncam.app.feedback.Trail
import com.precisioncam.app.media.Chosen
import com.precisioncam.app.media.FinishJob
import com.precisioncam.app.media.FinishingState
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.PhotoEnded
import com.precisioncam.app.media.PhotoEdit
import com.precisioncam.app.media.PhotoFinishQueue
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.app.media.PhotoQueueState
import com.precisioncam.app.media.PhotoRepository
import com.precisioncam.app.media.PhotoWorkers
import com.precisioncam.app.media.PhotoWriteResult
import com.precisioncam.app.media.Processing
import com.precisioncam.app.media.VideoCut
import com.precisioncam.app.media.VideoFinishQueue
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.performance.WorkloadBudget
import com.precisioncam.core.processing.*
import com.precisioncam.core.video.*
import kotlinx.coroutines.*
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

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
    internal val app = context.applicationContext
    internal val main = ContextCompat.getMainExecutor(app)
    internal val extensionDiscovery = ExtensionDiscovery(app)
    internal val handler = Handler(Looper.getMainLooper())
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val captureExecutor = PhotoWorkers.capture
    internal val mediaExecutor = PhotoWorkers.media
    internal val memoryPermit = PhotoWorkers.memory
    private val captureId = AtomicReference<String?>(null)
    private val probe = AndroidCapabilityProbe(app)
    internal val frames = FrameMeasurements()
    internal val responsiveness = PreviewResponsivenessMonitor()
    internal val repository = PhotoRepository(app)
    private val preferences = app.getSharedPreferences("camera-permission", Context.MODE_PRIVATE)
    internal val capturePreferences = app.getSharedPreferences("capture", Context.MODE_PRIVATE)
    private val processNonce = UUID.randomUUID().toString()
    private var owner: LifecycleOwner? = null
    internal var view: PreviewView? = null
    internal var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    internal var imageCapture: ImageCapture? = null
    internal var boundCamera: Camera? = null
    private var observation: BindingObservation? = null
    private var binding: SessionGeneration? = null
    private var configuredSession: CameraCaptureSession? = null
    internal var description: CameraDescription? = null
    internal var surfaceSize: Size? = null
    private var streamObserver: Observer<PreviewView.StreamState>? = null
    private var cameraObserver: Observer<androidx.camera.core.CameraState>? = null
    private var torchObserver: Observer<Int>? = null
    private var countdownJob: Job? = null
    internal val follower = FaceFollower()
    internal var followed: SubjectBox? = null
    /** Until when a touched point has priority over faces. */
    internal var touchedUntil = 0L
    /** Exposure that the app adds by itself so that a person stays visible. The photographer's own setting always wins. */
    internal val governor = LightGovernor()
    internal val focusWatch = FocusWatch()
    internal val lamps = LampLight(LampLight.mains(runCatching { app.getSystemService(android.telephony.TelephonyManager::class.java)?.networkCountryIso?.ifBlank { null } }.getOrNull() ?: java.util.Locale.getDefault().country))
    internal val guide = ShutterGuide(lamps)
    internal val pace = ViewfinderPace()
    /** The first seconds of a session, or those after a photo, are no measure of its speed. */ internal var paceFrom = 0L
    internal val paceTick = Runnable { keepPace() }
    internal val distant = DistantFocus()
    internal val wideScene = WideScene()
    /** Where this lens is sharp from close by to the horizon, in dioptres, when the phone knows its distances. */ internal var hyperfocal: Float? = null
    /** Part of the last viewfinder picture that was burnt out. */ internal var burnt = 0.0
    /** Exposure of the one photo that saves what is too bright for the others. */ internal var shaded: ShutterGuide.Exposure? = null
    private val watch = ViewfinderWatch(handler, { view }, ::watching, { ui.thermal != ThermalState.NOMINAL || state.photo.busy || ui.processing != null },
        { state.mode == CameraMode.PHOTO && ui.shownMode in FROZEN }, { state.mode == CameraMode.PHOTO && ui.shownMode in EVENED && PaceRelief.PLAIN_SCREEN !in pace.given && ui.profile != PhotoProfile.NATURAL && ui.thermal == ThermalState.NOMINAL }, ::moved, ::scene)
    /** The second around each photo, where the owner wants it. */ private val ring = MomentRing(app, handler, { view }, { ui }) { MomentRing.turn(turned()) }
    /** The one that belongs to the photo that is being taken, and to the one that CameraX has in hand. */ internal var moment: String? = null; private var momentOf: Pair<String, String>? = null
    internal fun link(moment: String?, photo: Uri?) { if (moment != null && photo != null) MediaNotes.of(app).moment(photo, moment) }
    /** Instruments and codes over the viewfinder. */ internal val extras = ViewfinderExtras(handler, { view }) { ui }
    private val whereabouts = com.precisioncam.app.media.Whereabouts(app).also { from -> repository.here = { if (ui.wishes.place) from.now() else null } }
    private var clicks: android.media.MediaActionSound? = null
    private var opening = false
    private var openVersion = 0L
    private var controlVersion = 0L
    private var lastRationale = false
    internal var foreground = false
    internal var disposed = false
    /** A Camera2 session of [SensorCapture] owns the camera; the viewfinder must not reopen it yet. */
    internal var sensorActive = false
    @Volatile internal var sensorCancelled = false
    internal val refused = mutableSetOf<Pair<String, ResolutionOption>>()
    internal val improver = PhotoImprover(app, repository)
    @Volatile private var closed = false
    private var terminal: ((CaptureOutcome) -> Unit)? = null
    private var eventSink: ((CameraEvent) -> Unit)? = null
    private val finishing = VideoFinishQueue.of(app)
    internal val photos = PhotoFinishQueue.of(app)
    /** Every camera as it was last described, so that a mode can ask for the lens it needs. */ private var known: List<CameraDescription> = emptyList()
    /** The camera to return to after macro. */ private var beforeMacro: String? = null
    /** Zoom that was asked for together with another lens. */ private var zoomAfter: Float? = null
    /** Extra lenses that this phone lists but would not open. */ private val brokenLenses = mutableSetOf<String>()
    private var fastSession: androidx.camera.core.SessionConfig? = null
    /** Light and colour stand still while the camera sweeps, or the parts of a panorama would not match. */ internal var sweeping = false
    /** One exposure and one white balance for the photos of one picture. */ internal var holding = false
    private val display = app.getSystemService(DisplayManager::class.java)
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) { if (view?.display?.displayId == displayId) updateRotation() }
    }
    var ui by mutableStateOf(CameraUiState(wishes = CameraWishes.of(capturePreferences), mirrorSelfies = capturePreferences.getBoolean(MIRROR_SELFIES, false),
        workMillis = capturePreferences.getInt(MEASURED_ENGINE, 0).takeIf { it > 0 }, profile = (capturePreferences.getString(PROFILE, null) ?: capturePreferences.getString(START_PROFILE, null))?.let { saved -> PhotoProfile.entries.firstOrNull { it.name == saved } } ?: PhotoProfile.PRECISION_ADAPTIVE,
        keepOriginals = capturePreferences.getBoolean(KEEP_ORIGINALS, true), aperture = capturePreferences.getFloat(APERTURE, 2.8f),
        format = capturePreferences.getString(FORMAT, null)?.let { saved -> PhotoFormat.entries.firstOrNull { it.name == saved } } ?: PhotoFormat.CLASSIC,
        makers = capturePreferences.getStringSet(MAKER_MODES, null).orEmpty().mapNotNull { name -> CameraMode.entries.firstOrNull { it.name == name } }.toSet(),
        volumeKeys = capturePreferences.getString(VOLUME_KEYS, null)?.let { saved -> VolumeKeys.entries.firstOrNull { it.name == saved } } ?: VolumeKeys.SHUTTER, keepSetup = capturePreferences.getBoolean(KEEP_SETUP, false),
        selfTimer = SelfTimer.entries.takeIf { capturePreferences.getBoolean(KEEP_SETUP, false) }?.getOrNull(capturePreferences.getInt(KEPT_TIMER, 0)) ?: SelfTimer.OFF))
        internal set
    /** The flash that was chosen, which every newly opened camera gets again as soon as it says that it has one. */
    private var flashWish = FlashSetting.entries.takeIf { ui.keepSetup }?.getOrNull(capturePreferences.getInt(KEPT_FLASH, 0)) ?: FlashSetting.OFF
    /** The way the first camera should face, when somebody asked for it from outside. */ private var facingWish: Facing? = null
    /** How the phone is held, also while its screen does not turn with it. */
    private var held = Surface.ROTATION_0
    private val turning = object : android.view.OrientationEventListener(app) { override fun onOrientationChanged(degrees: Int) {
        // Lying flat says nothing, and a hand is never quite straight: only a clear turn counts.
        val next = HeldTurn.next(degrees, HeldTurn.of(held)); if (next == HeldTurn.of(held)) return
        held = HeldTurn.surface(next); updateRotation()
    } }
    internal val rest = RestWatch(app) { still -> ui = ui.copy(resting = still) }
    private fun watchRest() = rest.run(!disposed && foreground && ui.shownMode == CameraMode.NIGHT && state.preview == PreviewLifecycle.ACTIVE)
    private var reopenings = 0
    /** Somebody else had the camera when this app could not open it. */ private var taken = false
    private val reopen = Runnable {
        if (disposed || !foreground || state.preview != PreviewLifecycle.ERROR) { reopened(); return@Runnable }
        // A recording is stored first; until then the state admits no new session.
        if (state.video.busy || state.photo.busy) { waitToReopen(300); return@Runnable }
        reopenings++; if (send(CameraEvent.UserRetry)) maybeOpen()
    }
    private fun waitToReopen(millis: Long) { handler.removeCallbacks(reopen); handler.postDelayed(reopen, millis) }
    private fun reopened() { handler.removeCallbacks(reopen); if (ui.reopening) ui = ui.copy(reopening = false); finishing.busy = state.video.busy; photos.busy = state.video.busy }
    /** The finishing of a recording lets go of the encoder meanwhile, because a small phone may lack the memory for both. */
    private fun reopenLater() {
        val wait = if (foreground && granted() && !state.thermalBlocked) Reopening.wait(reopenings) else null
        if (wait == null) { reopened(); return }
        ui = ui.copy(reopening = true); finishing.busy = true; waitToReopen(wait)
    }
    private val availability = object : android.hardware.camera2.CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) { if (cameraId == ui.selected && state.preview == PreviewLifecycle.ERROR) taken = true }
        override fun onCameraAvailable(cameraId: String) {
            if (cameraId != ui.selected || !taken || state.preview != PreviewLifecycle.ERROR) return
            taken = false; reopenings = 0; if (!ui.reopening) reopenLater()
        }
    }
    /** The zoom at this moment, also on the way to another one. Apart from [ui], so that only what shows it is drawn again. */
    var zoomShown by mutableFloatStateOf(1f); private set
    internal val zoomController = CameraZoomController(handler, main,
        { usable(it) && state.preview == PreviewLifecycle.ACTIVE }, ::controlsAllowed,
        { value -> ui = ui.copy(zoomControl = value, zoom = value?.confirmedRatio?.toFloat() ?: ui.zoom) }, { zoomShown = it },
        { ((previewResponsiveness()?.previewResultGaps?.medianNanos ?: 0) / 33e6).coerceIn(1.0, 1.5) * if (state.video.busy) 1.4 else 1.0 },
        { ui = ui.copy(notice = CameraNotice.CONTROL_FAILED); if (!granted()) send(CameraEvent.PermissionRevoked) })
    fun zoomDiagnostics(): String {
        fun cadence(value: com.precisioncam.core.performance.CadenceSnapshot?) = if (value == null) org.json.JSONObject.NULL else
            org.json.JSONObject().put("intervals", value.intervals).put("median_ms", value.medianNanos?.div(1_000_000.0) ?: org.json.JSONObject.NULL)
                .put("p95_ms", value.p95Nanos?.div(1_000_000.0) ?: org.json.JSONObject.NULL).put("worst_ms", value.maxNanos?.div(1_000_000.0) ?: org.json.JSONObject.NULL)
        val snapshot = previewResponsiveness()
        return zoomController.diagnostics().put("ui_callback_gaps", cadence(snapshot?.uiCallbackGaps))
            .put("preview_result_gaps", cadence(snapshot?.previewResultGaps)).toString()
    }
    /** Where the zoom stands, which is where a pinch takes hold of it. */
    fun zoomPosition(): Float? = zoomController.position()
    internal val video by lazy { VideoFeatureController(app, main,
        changed = { if (!disposed) ui = ui.copy(recording = it) },
        event = ::videoEvent,
        canStart = { id, token -> state.video.id == id && state.video.phase == RecordingState.STARTING && state.mode == CameraMode.VIDEO && usable(token) },
        interruption = { id -> state.video.takeIf { it.id == id }?.interruption }, thermal = { ui.thermal }, phase = { state.video.phase }, here = { if (ui.wishes.place) whereabouts.location() else null }, stored = ::finishRecording) }
    private val microphones = Microphones(app, handler) { name -> if (video.plugged(name)) reopenVideo { true } }
    /** The present moment of a running recording also becomes a photo. */ fun stillWhileFilming() = video.still()
    fun setVideoRadiant(wanted: Boolean) = reopenVideo { video.selectRadiant(wanted) }
    fun setMicrophone(outside: Boolean) = reopenVideo { video.selectMicrophone(outside) }
    override val state: CameraState get() = ui.camera
    fun previewResponsiveness(): PreviewResponsiveness? =
        if (state.preview == PreviewLifecycle.ACTIVE && state.generation?.let(::usable) == true) responsiveness.snapshot().copy(reliefs = pace.given) else null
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
        override fun onStart(owner: LifecycleOwner) { foreground = true; runCatching { if (turning.canDetectOrientation()) turning.enable() }; thermal.foreground(true); reopenings = 0; permissionChanged(); maybeOpen(); placed() }
        override fun onResume(owner: LifecycleOwner) { permissionChanged(); maybeOpen() }
        override fun onStop(owner: LifecycleOwner) {
            foreground = false; whereabouts.follow(false); microphones.follow(false); turning.disable(); thermal.foreground(false); opening = false; sensorCancelled = true
            send(CameraEvent.Backgrounded)
        }
    }
    init {
        thermal.start()
        display.registerDisplayListener(displayListener, handler)
        runCatching { app.getSystemService(android.hardware.camera2.CameraManager::class.java).registerAvailabilityCallback(availability, handler) }
        Trail.start(app); com.precisioncam.app.media.WorkKept.start(app)
        mediaExecutor.execute { runCatching { repository.reconcile() }; refreshInventory(); runCatching { com.precisioncam.app.media.Leftovers.clear(app) } }
        video.refresh()
        // Unfinished work of an earlier start goes on, but the viewfinder comes first.
        handler.postDelayed({ if (!disposed) { finishing.listen(::finished); photos.listen(::improved) } }, 3_000)
    }
    private fun improved(next: PhotoQueueState, ended: PhotoEnded?) {
        val state = ui.improvement.copy(active = next.active, progress = next.progress, waiting = next.waiting)
        if (ended == null) { ui = ui.copy(improvement = state); return }
        val made = ended.improved
        ui = ui.copy(notice = if (made == null) CameraNotice.IMPROVE_FAILED else if (ended.finish.portrait && ended.person == false) CameraNotice.NO_PERSON else CameraNotice.IMPROVED,
            improvement = state.copy(failed = if (made == null) ended.source else null, pairs = if (made == null) state.pairs else if (ended.kept) state.pairs + (made to ended.source) else state.pairs[ended.source]?.let { state.pairs + (made to it) } ?: state.pairs))
        mediaExecutor.execute { refreshInventory() }
    }
    private fun finished(next: FinishingState) {
        val ended = next.done != ui.finishing.done; ui = ui.copy(finishing = next)
        if (!ended) return
        if (next.failed != null || next.resultKind != null) ui = ui.copy(notice = if (next.failed != null) CameraNotice.VIDEO_UNFINISHED else CameraNotice.VIDEO_FINISHED)
        if (!state.video.busy && !ui.recording.storageBusy) video.refresh()
        mediaExecutor.execute { refreshInventory() }
    }
    fun attach(owner: LifecycleOwner, previewView: PreviewView) {
        if (disposed || (view === previewView && this.owner === owner)) return
        detach()
        this.owner = owner; view = previewView
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER // The stage has the shape of the photo, so what it hides is what the format leaves out.
        owner.lifecycle.addObserver(lifecycle)
    }
    fun detach(previewView: PreviewView? = view) {
        if (previewView !== view) return
        owner?.lifecycle?.removeObserver(lifecycle)
        if (view != null) send(CameraEvent.SessionInvalidated(InvalidationReason.SURFACE_RECREATED))
        view = null; owner = null; foreground = false; opening = false; turning.disable()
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
    internal fun usable(token: SessionGeneration) = !disposed && foreground && granted() && !state.thermalBlocked && binding == token && state.generation == token
    internal fun maybeOpen() {
        if (disposed || sensorActive || !foreground || !granted() || state.thermalBlocked || view == null || opening || binding != null) return
        if (state.preview == PreviewLifecycle.ERROR) return // Only bounded Retry or explicit UserRetry leaves ERROR.
        followWish(); opening = true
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
        // Main cameras first: some phones list a small auxiliary sensor before them.
        fun best(of: CameraDescription) = of.resolutions.run { (live + frames + maximumSensorMode.orEmpty()).maxOfOrNull { it.pixels } ?: 0 }
        val primary = descriptions.groupBy { it.capabilities.facing }.values.mapNotNull { group -> ResolutionCatalog.mainCamera(group.map { it.capabilities.cameraId to best(it) }) }
        val choices = descriptions.sortedBy { it.capabilities.cameraId !in primary }.map { CameraChoice(it.capabilities.cameraId, it.capabilities.facing, it.logical) }
        val selected = choices.firstOrNull { it.id == ui.selected } ?: facingWish?.let { way -> choices.firstOrNull { it.facing == way } } ?: choices.firstOrNull { it.facing == Facing.BACK } ?: choices.firstOrNull()
        val selectedDescription = descriptions.firstOrNull { it.capabilities.cameraId == selected?.id }
        known = descriptions
        val ordinary = descriptions.firstOrNull { it.capabilities.cameraId == choices.firstOrNull { choice -> choice.facing == selected?.facing }?.id }
        fun view(of: CameraDescription) = LensView(of.capabilities.cameraId, of.viewAngle, best(of))
        ui = ui.copy(mainLens = ordinary?.capabilities?.cameraId, ultrawide = ordinary?.takeIf { it.leastZoom >= 0.95f }?.let { lens -> LensChoice.wide(view(lens), descriptions.filter { it.capabilities.facing == lens.capabilities.facing && it.capabilities.cameraId !in brokenLenses }.map(::view)) }, screenRatio = screenRatio())
        ui = ui.copy(rawOffered = descriptions.any(::raw), nearestMetres = selectedDescription?.professional?.maximumFocusDiopters?.takeIf { it > 0 && selectedDescription.professional.focusCalibration != FocusCalibration.UNKNOWN }?.let { (1 / it).toFloat() })
        offerResolutions(selected?.id, selectedDescription?.resolutions, null)
        ui = ui.copy(withheldMegapixels = ResolutionCatalog.withheldMegapixels(selectedDescription?.resolutions))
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
                private var sawFaces = false
                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                    val timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP) ?: return
                    if (previewSource) result.get(CaptureResult.STATISTICS_FACES)?.let { faces ->
                        val boxes = faces.filter { it.score >= 50 && !it.bounds.isEmpty }.map { SubjectBox(it.bounds.left, it.bounds.top, it.bounds.right, it.bounds.bottom) }
                        if (boxes.isNotEmpty() || sawFaces) main.execute { faces(token, boxes) }
                        sawFaces = boxes.isNotEmpty()
                    }
                    val subject = result.get(CaptureResult.CONTROL_AF_REGIONS)?.firstOrNull { it.meteringWeight > 0 && it.width > 0 && it.height > 0 }?.rect?.let { SubjectBox(it.left, it.top, it.right, it.bottom) }
                    frames.add(token, FrameMeasurement(timestamp, result.get(CaptureResult.SENSOR_EXPOSURE_TIME), result.get(CaptureResult.SENSOR_SENSITIVITY),
                        result.get(CaptureResult.CONTROL_AF_STATE), result.get(CaptureResult.CONTROL_AE_STATE), result.get(CaptureResult.CONTROL_AF_MODE), result.get(CaptureResult.LENS_FOCUS_DISTANCE), subject, if (android.os.Build.VERSION.SDK_INT >= 24) result.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) else null,
                        when (result.get(CaptureResult.STATISTICS_SCENE_FLICKER)) { CaptureResult.STATISTICS_SCENE_FLICKER_NONE -> 0; CaptureResult.STATISTICS_SCENE_FLICKER_50HZ -> 50; CaptureResult.STATISTICS_SCENE_FLICKER_60HZ -> 60; else -> null }))
                    val intent = request.get(CaptureRequest.CONTROL_CAPTURE_INTENT)
                    if (previewSource && (intent == CaptureRequest.CONTROL_CAPTURE_INTENT_PREVIEW || intent == CaptureRequest.CONTROL_CAPTURE_INTENT_VIDEO_RECORD)) responsiveness.previewResult(token, timestamp)
                }
            }
            send(CameraEvent.ProbeCompleted(token))
            val filming = state.mode == CameraMode.VIDEO; val eased = capturePreferences.getInt(paceKey(selected.id), 0)
            pace.reset(buildSet { if (eased > 0) add(PaceRelief.LIGHT_SESSION); if (eased > 1) add(PaceRelief.SMALL_SESSION) }); video.lighter = eased
            val previewRequest = if (filming) { if (eased > 1) Size(960, 540) else Size(1280, 720) } else photoPreview(selectedDescription.previewSizes, liveLimit(selected.id) == LiveLimit.SMALL_PREVIEW || eased > 1)
            trace("REQUEST_PREVIEW", token, code = 34, width = previewRequest.width, height = previewRequest.height)
            val previewBuilder = Preview.Builder().setDynamicRange(DynamicRange.SDR).setTargetRotation(rotation())
                .setResolutionSelector(selector(previewRequest, state.mode == CameraMode.VIDEO))
            val cameraInfo = provider.availableCameraInfos.first { Camera2CameraInfo.from(it).cameraId == selected.id }
            video.scene = ui.videoScene
            val stream = if (state.mode == CameraMode.VIDEO) video.apply { plugged(microphones.now()) }.plan(cameraInfo, selected.id) else null
            // A high-speed session gives viewfinder and recording one common size, which it chooses itself.
            if (stream != null && video.ui.fast != null) previewBuilder.setResolutionSelector(ResolutionSelector.Builder().build())
            if (stream?.steadiness == Steadiness.VIEWFINDER) previewBuilder.setPreviewStabilizationEnabled(true)
            val facts = Camera2CameraInfo.from(cameraInfo)
            hyperfocal = facts.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE)?.takeIf { it > 0 && selectedDescription.professional.afOff && selectedDescription.professional.focusCalibration != FocusCalibration.UNKNOWN }
            // The app finds a person in the viewfinder by itself where this would slow the camera down.
            if (eased == 0 && (facts.getCameraCharacteristic(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES) ?: intArrayOf()).contains(CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE) &&
                // A front camera often has a fixed lens, but its light can follow a face all the same.
                maxOf(facts.getCameraCharacteristic(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0, facts.getCameraCharacteristic(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0) > 0)
                Camera2Interop.Extender(previewBuilder).setCaptureRequestOption(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE)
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
            val preferred = description!!.resolutions.ordinaryRequest(token, includeSlow = liveLimit(selected.id) != LiveLimit.FAST_SIZES)
                ?: throw IllegalStateException("No bounded standard JPEG size")
            trace("REQUEST_STILL", token, width = preferred.width, height = preferred.height)
            ui = ui.copy(resolutionInventory = description!!.resolutions, requestedPhotoDimensions = preferred)
            val shines = android.os.Build.VERSION.SDK_INT >= 34 && runCatching { ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR in ImageCapture.getImageCaptureCapabilities(cameraInfo).supportedOutputFormats }.getOrDefault(false)
            radiantOpen = shines && ui.wishes.radiant && selected.id !in radiantRefused; ui = ui.copy(radiantOffered = shines, radiantOn = radiantOpen)
            val captureBuilder = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setOutputFormat(if (radiantOpen) ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR else ImageCapture.OUTPUT_FORMAT_JPEG).setJpegQuality(JpegCapturePolicy.JPEG_QUALITY)
                .setTargetRotation(turned()).setResolutionSelector(ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy(Size(preferred.width, preferred.height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .setAllowedResolutionMode(if (liveLimit(selected.id) == LiveLimit.FAST_SIZES) ResolutionSelector.PREFER_CAPTURE_RATE_OVER_HIGHER_RESOLUTION else ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
                    .setResolutionFilter { sizes, _ -> sizes.filter { it.width.toLong() * it.height <= JpegCapturePolicy.MAX_PIXELS } }.build())
            Camera2Interop.Extender(captureBuilder).setSessionCaptureCallback(measurementCallback(false))
            val capture = captureBuilder.build()
            imageCapture = capture; useCases += capture
            } else {
                useCases += video.build(checkNotNull(stream), turned())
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
            val chosen = CameraSelector.Builder().addCameraFilter { infos -> infos.filter { Camera2CameraInfo.from(it).cameraId == selected.id } }.build()
            fastSession = if (state.mode == CameraMode.VIDEO) video.fastSession(preview) else null
            val camera = fastSession?.let { provider.bindToLifecycle(owner, chosen, it) } ?: provider.bindToLifecycle(owner, chosen, *useCases.toTypedArray())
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
    /** The open session delivers Ultra HDR, which is a JPEG with a second small picture behind it that says where it shines. */ private var radiantOpen = false
    private val radiantRefused = mutableSetOf<String>()
    internal fun jpeg(format: Int) = format == ImageFormat.JPEG || android.os.Build.VERSION.SDK_INT >= 34 && format == ImageFormat.JPEG_R
    fun setRadiant(wanted: Boolean) { radiantRefused.clear(); wish { it.copy(radiant = wanted) }
        if (state.mode == CameraMode.PHOTO && !state.photo.busy && !ui.ioBusy && !ui.captureInFlight && send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))) maybeOpen() }
    /** What had to be given up on this camera to open its live session at the best size. Learned from the phone itself. */
    private enum class LiveLimit { NONE, SMALL_PREVIEW, FAST_SIZES }
    /** Cameras that get smaller photos until the app closes, and how many sessions in a row never answered. */
    private val limitedForNow = mutableSetOf<String>()
    private var silences = 0
    private fun liveLimit(id: String) = if (id in limitedForNow || state.mode == CameraMode.PHOTO && capturePreferences.getInt(paceKey(id), 0) > 0) LiveLimit.FAST_SIZES else LiveLimit.entries.getOrNull(capturePreferences.getInt(LIVE_LIMIT + id, 0)) ?: LiveLimit.NONE
    /**
     * Phones promise a viewfinder together with their largest photo only while the viewfinder is no larger than the display.
     * A larger one can silently cost most of the photo's pixels.
     */
    private fun photoPreview(available: List<Size>, small: Boolean): Size {
        val screen = screenSize()
        val limit = if (small) 640L * 480 else minOf(1280L * 960, (screen.x.toLong() * screen.y).coerceAtLeast(640L * 480))
        return available.filter { it.width * 3 == it.height * 4 && it.width.toLong() * it.height <= limit }.maxByOrNull { it.width } ?: Size(640, 480)
    }
    @Suppress("DEPRECATION") private fun screenSize() = android.graphics.Point().also { point -> display.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.getRealSize(point) }
    private fun screenRatio(): Double = screenSize().let { if (it.x <= 0 || it.y <= 0) 16.0 / 9 else maxOf(it.x, it.y).toDouble() / minOf(it.x, it.y) }
    private fun offerResolutions(id: String?, inventory: JpegResolutionInventory?, delivered: PhotoDimensions?) {
        val options = ResolutionCatalog.larger(inventory, delivered).filterNot { (id.orEmpty() to it) in refused || it.unproven && name(it) in withdrawn(id) }
        val chosen = id?.let { capturePreferences.getInt(RESOLUTION + it, 0) }
        ui = ui.copy(resolutionOptions = options, resolution = options.firstOrNull { it.megapixels == chosen }, largest = ui.largest?.takeIf { it in options })
    }
    internal fun name(option: ResolutionOption) = "${option.size.width}x${option.size.height}/${option.route}/${option.camera.orEmpty()}"
    /** Sizes that this phone mentions but refused once. They stay out until the next version of the app, because each attempt costs seconds. */
    internal fun withdrawn(id: String?): Set<String> = capturePreferences.getStringSet(WITHDRAWN + com.precisioncam.app.BuildConfig.VERSION_CODE + "_" + id, null).orEmpty()
    private fun ready(token: SessionGeneration) {
        if (!usable(token) || state.preview != PreviewLifecycle.BINDING) return
        val previewSize = surfaceSize ?: return
        val output = if (state.mode == CameraMode.PHOTO) imageCapture?.resolutionInfo?.resolution else video.useCase?.resolutionInfo?.resolution
        output ?: return
        trace("NEGOTIATED_OUTPUT", token, width = output.width, height = output.height)
        val wanted = ui.requestedPhotoDimensions
        if (radiantOpen && wanted != null && output.width.toLong() * output.height < wanted.pixels * 4 / 5) {
            // Brighter lights are not worth half of the picture.
            radiantRefused += token.cameraId; if (send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))) maybeOpen(); return
        }
        if (state.mode == CameraMode.PHOTO && wanted != null && output.width.toLong() * output.height < wanted.pixels * 4 / 5 && liveLimit(token.cameraId) == LiveLimit.NONE) {
            // The phone gave the photo up for the viewfinder. A smaller viewfinder leaves room for the whole picture.
            capturePreferences.edit { putInt(LIVE_LIMIT + token.cameraId, LiveLimit.SMALL_PREVIEW.ordinal) }
            if (send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))) { maybeOpen(); return }
        }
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
        if (state.mode == CameraMode.PHOTO) offerResolutions(token.cameraId, description?.resolutions, PhotoDimensions(output.width, output.height))
        if (send(CameraEvent.PreviewStarted(token))) {
            watch.start(); extras.start(); ring.start(); microphones.follow(state.mode == CameraMode.VIDEO); reopened(); silences = 0; ui = ui.copy(crossing = null)
            if (state.mode == CameraMode.PHOTO && liveLimit(token.cameraId) != LiveLimit.FAST_SIZES && capturePreferences.contains(SILENT_RUNS + token.cameraId))
                capturePreferences.edit { remove(SILENT_RUNS + token.cameraId) }
            handler.postDelayed({ if (usable(token) && state.preview == PreviewLifecycle.ACTIVE) reopenings = 0 }, Reopening.HEALTHY_MILLIS)
            if (!sensorActive) ui = ui.copy(sensor = null)
            ui = ui.copy(professional = description?.professional)
            if (ui.screenFlash) ui = ui.copy(flash = flashWish)
            provider?.let { currentProvider -> extensionDiscovery.discover(currentProvider, token) { inventory ->
                if (!disposed && usable(token)) ui = ui.copy(extensions = inventory)
            } }
            watchRest(); responsiveness.start(token); paceFrom = SystemClock.elapsedRealtime() + PACE_SETTLES; handler.removeCallbacks(paceTick); handler.postDelayed(paceTick, PACE_SETTLES)
            runCatching { qualifyControls(token) }.onFailure { ui = ui.copy(controlsBusy = false, settling = false, notice = CameraNotice.CONTROL_FAILED) }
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
        ui = ui.copy(settling = true)
        fun <T> qualify(future: ListenableFuture<T>, success: (T) -> Unit) {
            remaining++
            future.addListener({
                if (!usable(token) || !accepting) return@addListener
                runCatching { success(future.get()) }
                remaining--; if (remaining == 0) { ui = ui.copy(controlsBusy = false, settling = false); approach() }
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
            qualify(camera.cameraControl.setExposureCompensationIndex(0)) { actual ->
                controls { it.copy(exposureCompensation = VerifiedControl(descriptor, evidence(token, "Bound CameraX exposure range and acknowledged neutral index"))) }
                ui = ui.copy(ev = actual)
            }
        }
        if (camera.cameraInfo.hasFlashUnit()) qualify(camera.cameraControl.enableTorch(false)) {
            if (camera.cameraInfo.torchState.value == TorchState.OFF) {
                val capabilities = ui.capabilities ?: return@qualify
                ui = ui.copy(capabilities = capabilities.copy(features = capabilities.features + (Feature.FLASH to evidence(token, "CameraX flash unit and acknowledged torch OFF command; pulse execution remains per capture"))))
                if (state.mode == CameraMode.PHOTO && !ui.screenFlash && !ui.torchOn) pulse(flashWish)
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
        if (ui.shownMode == CameraMode.PRO_PHOTO || ui.shownMode == CameraMode.PRO_VIDEO) applyRequest(camera)?.let { qualify(it) {} }
        if (remaining == 0) ui = ui.copy(controlsBusy = false, settling = false)
        handler.postDelayed({ accepting = false; if (usable(token)) ui = ui.copy(controlsBusy = false, settling = false) }, 4_000)
    }
    /** Close subjects are photographed from a little further away, so that the phone does not stand in its own light. The engine makes up for it. */
    private fun approach() { val wanted = zoomAfter; zoomAfter = null; if (wanted != null) glideZoom(wanted) else if (ui.shownMode == CameraMode.MACRO && ui.zoom in 0.95f..1.05f) glideZoom(2f) }
    /** Goes to [ratio] as it is written on the screen, where 1 is always the main camera. What lies below it belongs to the ultrawide lens, which is another camera on many phones. */
    fun zoomTo(ratio: Float) {
        val wide = ui.wideLens; val main = ui.mainLens; val onWide = wide != null && ui.selected == wide.id
        when {
            wide == null || main == null || !onWide && ratio >= 0.95f -> glideZoom(ratio)
            // A recording stays with its lens, which then comes closer by itself.
            onWide && (ratio < 0.95f || state.video.busy) -> glideZoom(ratio / wide.ratio)
            else -> changeLens(if (onWide) main else wide.id, if (onWide) ratio else 1f)
        }
    }
    private fun changeLens(id: String, zoom: Float) {
        if (state.photo.busy || state.video.busy || ui.controlsBusy || ui.ioBusy || ui.captureInFlight || ui.countdown != null || ui.choices.none { it.id == id }) return
        val last = runCatching { view?.bitmap }.getOrNull()
        if (!send(CameraEvent.SessionInvalidated(InvalidationReason.CAMERA_SWITCH))) return
        zoomAfter = zoom.takeIf { it > 1.05f }; ui = ui.copy(selected = id, crossing = last); maybeOpen()
    }
    fun switchCamera() {
        if (ui.shownMode == CameraMode.MACRO || state.photo.busy || state.video.busy || ui.controlsBusy || ui.ioBusy || ui.captureInFlight || ui.choices.size < 2) return
        val old = ui.choices.firstOrNull { it.id == ui.selected }
        val next = ui.choices.firstOrNull { it.id != old?.id && it.facing != old?.facing } ?: ui.choices.firstOrNull { it.id != old?.id } ?: return
        if (!send(CameraEvent.SessionInvalidated(InvalidationReason.CAMERA_SWITCH))) return
        zoomAfter = null; ui = ui.copy(selected = next.id); maybeOpen()
    }
    fun retry() {
        reopenings = 0; taken = false
        if (state.thermalBlocked || !granted() || !foreground) return
        if (state.preview == PreviewLifecycle.ERROR) { if (send(CameraEvent.UserRetry)) maybeOpen() }
        else maybeOpen()
    }
    /** Until when a breakdown does not ask for the photo once more, because it already did. */
    private var againUntil = 0L
    /**
     * The camera itself broke down while it took a photo. Whoever pressed cannot know that, so the photo is taken as soon as the camera is back:
     * once, in the same mode, with the same lens and zoom, and only while the moment still lasts.
     */
    private fun takeAgain(lost: String?, zoom: Float) {
        val now = SystemClock.elapsedRealtime(); if (now < againUntil) return
        val until = now + AGAIN_WITHIN; againUntil = until + AGAIN_WITHIN
        val scene = ui.scene; val lens = ui.selected; val wanted = zoom.takeIf { it > 1.05f }; zoomAfter = wanted
        scope.launch {
            while (SystemClock.elapsedRealtime() < until) {
                delay(30)
                if (!foreground || state.mode != CameraMode.PHOTO || ui.scene != scene || ui.selected != lens || state.photo.id != lost) return@launch
                if (photoAllowed() && !zoomController.hasWork() && (wanted == null || kotlin.math.abs(ui.zoom - wanted) < 0.05f) && shoot()) return@launch
            }
        }
    }
    internal fun fail(error: CameraError, autoRetry: Boolean = true, point: BindingIssuePoint = BindingIssuePoint.UNSPECIFIED, nativeCode: Int? = null) {
        if (disposed) return
        val lost = point == BindingIssuePoint.NATIVE_ERROR && state.mode == CameraMode.PHOTO && state.photo.exposure == ExposureState.EXPOSING; val zoom = ui.zoom
        noteBinding(point, nativeCode); Trail.note("CAMERA_$error", detail = listOfNotNull(point.name, state.mode.name, nativeCode?.toString()).joinToString(" "))
        trace("FAILURE", code = nativeCode, retry = autoRetry && error != CameraError.PERMISSION_REVOKED && foreground && state.retriesRemaining > 0 && !state.thermalBlocked)
        if (error == CameraError.BIND_FAILED && state.mode == CameraMode.VIDEO && !state.video.busy)
            ui.selected?.let(video::bindingFailed)
        // A session that cannot hold a slow full-size photo is opened again with the phone's ordinary list.
        val id = ui.selected
        // Opened with brighter lights and failed: the next attempt goes without them, and nothing else is given up for it.
        val shone = radiantOpen && id != null && error == CameraError.BIND_FAILED && state.preview != PreviewLifecycle.ACTIVE; if (shone) { radiantRefused += id; radiantOpen = false }
        val sized = !shone && error == CameraError.BIND_FAILED && state.mode == CameraMode.PHOTO && !state.photo.busy && state.preview != PreviewLifecycle.ACTIVE && id != null && liveLimit(id) != LiveLimit.FAST_SIZES &&
            ui.requestedPhotoDimensions != null && ui.requestedPhotoDimensions != ui.resolutionInventory?.let { JpegCapturePolicy.preferred(it.normal) }
        val silent = point == BindingIssuePoint.BIND_TIMEOUT || point == BindingIssuePoint.PROVIDER_TIMEOUT
        val limited = sized && id != null && when (SilentSizes.answer(!silent, if (silent) ++silences else silences, capturePreferences.getInt(SILENT_RUNS + id, 0))) {
            SilentSizes.Answer.TRY_AGAIN -> false
            SilentSizes.Answer.SMALLER_FOR_NOW -> { limitedForNow += id; capturePreferences.edit { putInt(SILENT_RUNS + id, 1) }; true }
            SilentSizes.Answer.SMALLER_FROM_NOW_ON -> { capturePreferences.edit { putInt(LIVE_LIMIT + id, LiveLimit.FAST_SIZES.ordinal) }; true }
        }
        // A phone may list a lens that apps cannot use. The main camera must not be lost over it.
        if (error == CameraError.BIND_FAILED && !limited && id != null && id == ui.ultrawide?.id && state.preview != PreviewLifecycle.ACTIVE && !state.photo.busy && !state.video.busy) { brokenLenses += id; zoomAfter = null; ui = ui.copy(selected = ui.mainLens, ultrawide = null) }
        ui = ui.copy(crossing = null)
        if (!sensorActive) ui = ui.copy(sensor = null)
        if (state.generation == null) send(CameraEvent.Open(granted(), generation("unselected")))
        send(CameraEvent.CameraFailed(error))
        ui = ui.copy(notice = when (error) { CameraError.NO_CAMERA -> CameraNotice.NO_CAMERA; CameraError.PERMISSION_REVOKED -> CameraNotice.PERMISSION; else -> CameraNotice.CAMERA_FAILED })
        if ((autoRetry || limited) && error != CameraError.PERMISSION_REVOKED && foreground && state.retriesRemaining > 0 && !state.thermalBlocked) {
            val expected = state.generation
            handler.postDelayed({ if (!disposed && foreground && granted() && state.generation == expected) { if (send(CameraEvent.Retry)) maybeOpen() else if (state.preview == PreviewLifecycle.ERROR) reopenLater() } }, 400)
        } else if (error != CameraError.NO_CAMERA && error != CameraError.PERMISSION_REVOKED) reopenLater()
        if (lost && error != CameraError.PERMISSION_REVOKED) takeAgain(state.photo.id, zoom)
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
        follower.reset(); followed = null; touchedUntil = 0
        rest.run(false); watch.stop(); extras.stop(); ring.stop(); governor.reset(); focusWatch.reset(); guide.reset(); distant.reset(); wideScene.reset(); shaded = null; burnt = 0.0; ui = ui.copy(freezing = null, wide = false)
        val oldPreview = preview; val oldCapture = imageCapture; val oldVideo = video.useCase
        preview = null; imageCapture = null; boundCamera = null
        val oldSession = fastSession; fastSession = null; sweeping = false
        val unbound = runCatching { if (oldSession != null) provider?.unbind(oldSession) else provider?.unbind(*listOfNotNull(oldPreview, oldCapture, oldVideo).toTypedArray()) }.isSuccess
        trace(if (unbound) "UNBIND_RETURN" else "UNBIND_FAILED", releasedGeneration)
        video.unbound()
        frames.reset(null); responsiveness.stop(); handler.removeCallbacks(paceTick)
        ui = ui.copy(capabilities = null, controlsBusy = false, settling = false, flash = FlashSetting.OFF, torchOn = false, previewDimensions = null, photoDimensions = null, focusFeedback = FocusFeedback.IDLE, focusHeld = false, resolutionInventory = null, requestedPhotoDimensions = null, extensions = null, professional = null)
    }
    internal fun send(event: CameraEvent): Boolean {
        val transition = CameraReducer.reduce(state, event) as? CameraTransition.Accepted ?: return false
        ui = ui.copy(camera = transition.state); finishing.busy = transition.state.video.busy || ui.reopening; photos.busy = transition.state.video.busy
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
    fun setSelfTimer(value: SelfTimer) { if (ui.countdown == null) { ui = ui.copy(selfTimer = value); if (ui.keepSetup) capturePreferences.edit { putInt(KEPT_TIMER, value.ordinal) } } }
    fun wish(change: (CameraWishes) -> CameraWishes) { val next = change(ui.wishes); if (next == ui.wishes) return; next.keep(capturePreferences); ui = ui.copy(wishes = next); placed() }
    /** Follows the place only while the camera is in front. Also to be called when the permission has just been given. */
    fun placed() = whereabouts.follow(foreground && ui.wishes.place)
    private fun click() { if (ui.wishes.click) runCatching { (clicks ?: android.media.MediaActionSound().also { it.load(android.media.MediaActionSound.SHUTTER_CLICK); clicks = it }).play(android.media.MediaActionSound.SHUTTER_CLICK) } }
    /** The finishing of a photo whose scene asks for [look], with the style that is worn now; null when the photo stays as the phone made it. */
    internal fun developed(look: PhotoLook = PhotoLook.AUTOMATIC): Finish? { val style = ui.wishes.style; val natural = ui.profile == PhotoProfile.NATURAL
        return if (natural && style == com.precisioncam.core.processing.PhotoStyle.ORIGINAL) null else Finish((if (natural) PhotoLook.PLAIN else look).styled(style)) }
    internal fun worn(look: PhotoLook) = look.styled(ui.wishes.style)
    fun setVolumeKeys(value: VolumeKeys) { capturePreferences.edit { putString(VOLUME_KEYS, value.name) }; ui = ui.copy(volumeKeys = value) }
    fun setKeepSetup(value: Boolean) {
        capturePreferences.edit { putBoolean(KEEP_SETUP, value); putInt(KEPT_TIMER, ui.selfTimer.ordinal); putInt(KEPT_FLASH, flashWish.ordinal); putString(KEPT_MODE, ui.shownMode.name) }
        ui = ui.copy(keepSetup = value)
    }
    /** A volume key was pressed; false leaves it to the phone. [again] is true while it is being held. */
    fun volumeKey(up: Boolean, again: Boolean): Boolean {
        if (ui.volumeKeys == VolumeKeys.SOUND || state.preview != PreviewLifecycle.ACTIVE && !state.video.busy) return false
        if (ui.volumeKeys == VolumeKeys.ZOOM) { val range = state.generation?.let { ui.capabilities?.controls?.zoom?.availableFor(it) } ?: return true
            setZoom((ui.zoom * if (up) 1.08f else 1 / 1.08f).coerceIn(range.minRatio.toFloat(), range.maxRatio.toFloat())); return true }
        if (!again) press()
        return true
    }
    /** The shutter of whichever mode is on the screen. */
    fun press() { if (state.mode == CameraMode.PHOTO) pressShutter() else if (state.video.busy) stopVideo() else startVideo() }
    /** Opens the camera the way somebody asked for from outside the app, or as it was left. Before the camera opens this costs nothing. */
    fun startWith(mode: CameraMode, facing: Facing? = null) {
        if (state.video.busy || mode !in STARTABLE) return
        if (state.preview == PreviewLifecycle.ACTIVE) selectMode(mode) else startWish = mode to facing
    }
    private var startWish: Pair<CameraMode, Facing?>? = null
    private fun followWish() { val (mode, facing) = startWish ?: return; startWish = null
        if (mode.session != state.mode && !send(CameraEvent.ModeRequested(mode.session))) return
        facingWish = facing; val lens = if (facing == null) ui.selected else ui.choices.firstOrNull { it.facing == facing }?.id
        ui = if (mode.session == CameraMode.PHOTO) ui.copy(scene = mode, selected = lens) else ui.copy(videoScene = mode, selected = lens)
    }
    /** The mode of the last time, if the photographer wants that. */
    /** Another app waits for one photo or video, perhaps of a limited size. It gets what the camera gives: no finishing afterwards, and no other mode. */
    private var serving = false; private var servedLimits: VideoLimits? = null
    fun serve(bytes: Long?, millis: Long?) { serving = true; servedLimits = VideoLimits(bytes ?: Long.MAX_VALUE, millis ?: Long.MAX_VALUE); video.single = true; ui = ui.copy(profile = PhotoProfile.NATURAL, wishes = ui.wishes.copy(style = PhotoStyle.ORIGINAL)) }
    fun servedAgain() { ui = ui.copy(served = null) }
    fun startAsLeft() { if (ui.keepSetup) CameraMode.entries.firstOrNull { it.name == capturePreferences.getString(KEPT_MODE, null) }?.let { startWith(it) } }
    /** True once: the first time somebody opens a video mode, the microphone has to be asked for, or the first film would be silent. */
    fun wantsMicrophone(): Boolean = !state.video.busy && video.wantsMicrophone()
    /** Matches the mirrored front preview. Applies to later exposures from a front camera only. */
    fun setMirrorSelfies(value: Boolean) {
        capturePreferences.edit { putBoolean(MIRROR_SELFIES, value) }
        ui = ui.copy(mirrorSelfies = value)
    }
    /** Shutter action: exposes now, starts the countdown, or cancels a running one. */
    fun pressShutter() {
        if (ui.countdown != null) { cancelCountdown(); return }
        if (ui.selfTimer == SelfTimer.OFF) {
            if (shoot() || state.mode != CameraMode.PHOTO) return
            if (state.preview == PreviewLifecycle.ACTIVE && (ui.captureInFlight || ui.ioBusy || state.photo.busy)) ui = ui.copy(queued = true)
            // A press while the zoom is still arriving counts too.
            else if (ui.controlsBusy || zoomController.hasWork() || state.preview == PreviewLifecycle.BINDING) { val token = state.generation; zoomController.hurry(); scope.launch { repeat(60) { delay(50); if (state.generation != token || shoot()) return@launch } } }
            return
        }
        val token = state.generation ?: return
        if (state.mode != CameraMode.PHOTO || !controlsAllowed()) return
        if (zoomController.hasWork()) { if (countdownJob?.isActive == true) return
            // The countdown locks the zoom, so it starts as soon as that has arrived.
            zoomController.hurry(); countdownJob = scope.launch { repeat(60) { delay(50); if (state.generation != token) return@launch; if (!zoomController.hasWork()) { pressShutter(); return@launch } } }
            return }
        val seconds = ui.selfTimer.seconds
        ui = ui.copy(countdown = seconds)
        countdownJob = scope.launch {
            for (left in seconds downTo 1) { ui = ui.copy(countdown = left); delay(1_000) }
            countdownJob = null; ui = ui.copy(countdown = null)
            if (state.generation != token || !shoot()) ui = ui.copy(notice = CameraNotice.TIMER_MISSED)
        }
    }
    fun cancelCountdown() {
        countdownJob?.cancel(); countdownJob = null
        if (ui.countdown != null) ui = ui.copy(countdown = null)
    }
    fun selectProfile(value: PhotoProfile) {
        capturePreferences.edit { putString(PROFILE, value.name) }
        ui = ui.copy(profile = value)
        if (value == PhotoProfile.MAXIMUM_QUALITY && !capturePreferences.contains(ENGINE_SPEED)) mediaExecutor.execute { runCatching(::measureEngine) }
    }
    fun selectFormat(value: PhotoFormat) { if (ui.captureInFlight || ui.countdown != null) return; capturePreferences.edit { putString(FORMAT, value.name) }; ui = ui.copy(format = value) }
    fun setKeepOriginals(value: Boolean) { capturePreferences.edit { putBoolean(KEEP_ORIGINALS, value) }; ui = ui.copy(keepOriginals = value) }
    /** Null is the ordinary size. The choice is remembered for this camera of this phone. */
    fun selectResolution(value: ResolutionOption?) {
        if (value != null && value !in ui.resolutionOptions) return
        val id = ui.selected ?: return
        capturePreferences.edit { putInt(RESOLUTION + id, value?.megapixels ?: 0) }
        ui = ui.copy(resolution = value)
    }
    fun cycleResolution() {
        val options = ui.resolutionOptions
        if (ui.scene != CameraMode.HIGH_RESOLUTION) { selectResolution(options.getOrNull(options.indexOf(ui.resolution) + 1)); return }
        if (options.isNotEmpty()) ui = ui.copy(largest = options[(options.indexOf(ui.activeResolution) + 1) % options.size])
    }

    /** The photographer's shutter: resolution and processing follow the chosen mode and profile. False means that nothing was requested. */
    fun shoot(): Boolean {
        if (state.mode != CameraMode.PHOTO || ui.screenLight) return false
        if (!ui.screenFlash || ui.flash == FlashSetting.OFF || ui.flash == FlashSetting.AUTO && !dim()) return expose()
        if (!controlsAllowed()) return false
        val token = state.generation ?: return false
        // The screen turns white, the exposure follows it, and only then is the photo taken.
        ui = ui.copy(screenLight = true)
        scope.launch {
            try {
                val from = SystemClock.elapsedRealtime(); delay(SCREEN_LIT)
                while (usable(token) && SystemClock.elapsedRealtime() - from < SCREEN_SETTLES && frames.newest(token)?.aeState.let { it != null && it != CaptureResult.CONTROL_AE_STATE_CONVERGED && it != CaptureResult.CONTROL_AE_STATE_LOCKED }) delay(30)
                if (usable(token) && expose()) { delay(50); withTimeoutOrNull(SCREEN_LONGEST) { while (ui.captureInFlight || ui.exposures != null) delay(20) } }
            } finally { ui = ui.copy(screenLight = false) }
        }
        return true
    }
    /** So little light that a face would be lost, from what the exposure needs now. */
    private fun dim(): Boolean { val now = state.generation?.let(frames::latest) ?: return false; return (now.iso ?: return false) * ((now.exposureNanos ?: return false) / 1e9) > DIM_LIGHT }
    internal fun expose(): Boolean { moment = if (serving) null else ring.press(); return exposed().also { if (it) { click(); val id = captureId.get(); val now = moment; momentOf = if (id != null && now != null) id to now else null }; moment = null } }
    fun setMaker(mode: CameraMode, on: Boolean) { val next = if (on) ui.makers + mode else ui.makers - mode; capturePreferences.edit { putStringSet(MAKER_MODES, next.map { it.name }.toSet()) }; ui = ui.copy(makers = next) }
    @Volatile internal var seriesHeld = false
    fun endSeries() { seriesHeld = false }
    fun closePhoneTest() { if (ui.phoneTest?.running != true) ui = ui.copy(phoneTest = null) }
    internal var liveWaiting = 0
    internal var following = 0
    /** A taken photo is never abandoned, but it waits while a recording needs the processor. */
    internal fun giveWay(): Boolean { while (!closed && ui.camera.video.busy) { waited = true; Thread.sleep(200) }; return false }
    /** The last merge stood still for a recording, so its duration says nothing about the engine. */
    @Volatile internal var waited = false
    /** Post-processing of a stored photo, on every usable core and in bounded memory. The camera stays usable. */
    fun improve(uri: Uri) = improvePhoto(uri, automatic = false, Finish())
    /** The gallery's editor. It always writes a new photo. */
    fun edit(uri: Uri, edit: PhotoEdit, /** An earlier version of the same edit, which this one takes the place of. */ instead: Uri? = null) = improvePhoto(uri, automatic = false, Finish(edit.look, "edited", portrait = edit.blur > 0, blur = if (edit.blur > 0) edit.blur else PortraitRows.USUAL, backdrop = edit.backdrop, edit = edit), instead)
    /** A film out of photos, made like every other film while something else goes on. */
    fun film(photos: List<Chosen>, title: String) { if (photos.isNotEmpty()) finishing.add(FinishJob(photos.first().id.toUri(), VideoFinish.FILM, SteadyChoice.OFF, photos = photos, title = title)) }
    fun processingThreads(): Int = BurstPlanner.threads(engineDevice())
    internal fun improvePhoto(uri: Uri, automatic: Boolean, finish: Finish, instead: Uri? = null) {
        if (uri in photos.sources && finish.tag == PhotoImprover.TAG || finish.tag == PhotoImprover.TAG && uri in ui.improvement.pairs) return
        ui = ui.copy(improvement = ui.improvement.copy(failed = null)); photos.add(uri, finish, keep = !automatic || ui.keepOriginals, instead)
    }

    /** The phone's own photo through the live session. False means that no exposure was requested. */
    fun takePhoto(finish: Finish? = null): Boolean {
        if (state.mode == CameraMode.PHOTO && ui.ioBusy && state.photo.saving == MediaSavingState.WRITING && !ui.captureInFlight) return followingPhoto(finish)
        if (state.mode != CameraMode.PHOTO || state.video.busy || ui.recording.storageBusy || ui.countdown != null) return false
        val camera = ui.capabilities ?: return false
        val current = state.generation ?: return false
        if (!shutterAllowed() || zoomController.hasWork() || ui.ioBusy || ui.captureInFlight || memoryPermit.availablePermits() == 0) return false
        val decision = PhotoPolicy.select(camera, current, granted(), StillOutput.JPEG, PhotoProfile.NATURAL,
            WorkloadBudget(0, 1, 0, ui.thermal, false)) as? PhotoDecision.Available ?: return false
        scope.launch {
            val enlarged = if (description?.logical != false) null else ui.zoom
            sharpen(current)
            val outcome = capture(decision) {}
            if (finish != null && outcome is CaptureOutcome.Published) improvePhoto(outcome.media.uri.value.toUri(), automatic = true, finish.copy(enlarged = enlarged))
            shootQueued()
        }
        return true
    }
    /** A press during storage is not lost: the photo is taken as soon as the camera is free. */
    internal fun shootQueued() {
        if (!ui.queued) return
        ui = ui.copy(queued = false)
        if (foreground && state.preview == PreviewLifecycle.ACTIVE) shoot()
    }
    override suspend fun capture(decision: PhotoDecision.Available, onEvent: (CameraEvent) -> Unit): CaptureOutcome = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { continuation ->
            val current = state.generation
            val capture = imageCapture
            if (current == null || !usable(current) || capture == null || ui.ioBusy || ui.captureInFlight || !shutterAllowed() || zoomController.hasWork() ||
                decision.pipeline != PhotoPipeline.BASELINE_JPEG || decision.requestedProfile != PhotoProfile.NATURAL ||
                decision.plannedProfile != PhotoProfile.NATURAL || decision.recipe != null || ui.capabilities?.sessionFor(decision.session.configuration, current) == null) {
                continuation.resume(CaptureOutcome.Failed(if (granted()) CameraError.BIND_FAILED else CameraError.PERMISSION_REVOKED)); return@suspendCancellableCoroutine
            }
            val id = UUID.randomUUID().toString()
            if (!send(CameraEvent.Shutter(id))) { continuation.resume(CaptureOutcome.Failed(CameraError.CANCELLED)); return@suspendCancellableCoroutine }
            eventSink = onEvent; terminal = { if (continuation.isActive) continuation.resume(it) }
            captureId.set(id); ui = ui.copy(captureInFlight = true, notice = if (ui.notice in setOf(CameraNotice.SAVED, CameraNotice.RETAINED)) CameraNotice.READY else ui.notice) // What was said of the photo before is not true of this one.
            val shutterNanos = SystemClock.elapsedRealtimeNanos()
            val realtimeTimestamps = description?.realtimeTimestamps == true
            val negotiated = capture.resolutionInfo?.resolution?.let { PhotoDimensions(it.width, it.height) }
            val facing = ui.capabilities?.facing ?: Facing.UNKNOWN
            val mirrored = facing == Facing.FRONT && ui.mirrorSelfies
            val requested = ui.requestedPhotoDimensions; val ratio = ui.cut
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
                        check(jpeg(image.format) && memoryPermit.tryAcquire().also { permit = it })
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
                                mediaExecutor.execute { try { repository.save(bytes, rotation, publish = false, mirrored = mirrored, ratio = ratio) } finally { memoryPermit.release() } }
                                return@execute
                            }
                            val accepted = captureId.get() == id && state.photo.id == id && state.photo.exposure == ExposureState.EXPOSING
                            if (accepted) { send(CameraEvent.ExposureCompleted(id, false)); send(CameraEvent.SaveStarted(id)) }
                            // The sensor is free again; only the file is still being written.
                            ui = ui.copy(ioBusy = true, captureInFlight = false)
                            if (accepted) ui = ui.copy(measurements = measurements)
                            mediaExecutor.execute {
                                val result = try { repository.save(bytes, rotation, publish = accepted, mirrored = mirrored, ratio = ratio) }
                                    catch (_: Exception) { PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)) }
                                    catch (_: OutOfMemoryError) { PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)) }
                                    finally { memoryPermit.release() }
                                main.execute {
                                    if (!disposed) {
                                        ui = ui.copy(ioBusy = false)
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
                override fun onError(exception: ImageCaptureException) { noted("PHOTO", exception); main.execute { captureFailed(id) } }
            }) } catch (error: Exception) { noted("PHOTO", error); captureFailed(id) }
        }
    }
    internal fun noted(place: String, error: Throwable?) { if (error !is kotlin.coroutines.cancellation.CancellationException && error != null) Trail.note(place, error) }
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
    internal fun applyOutcome(id: String?, result: PhotoWriteResult, exported: Boolean) {
        when (val outcome = result.outcome) {
            is CaptureOutcome.Published -> { if (id != null) link(momentOf?.takeIf { it.first == id }?.second, outcome.media.uri.value.toUri()); if (!exported) selfie(outcome.media.uri.value.toUri()); if (id != null) send(CameraEvent.MediaPublished(id, outcome.media)); ui = ui.copy(lastPublished = outcome.media.uri.value.toUri(), served = if (serving && !exported) outcome.media.uri.value.toUri() else null, notice = if (exported) CameraNotice.EXPORTED else CameraNotice.SAVED) }
            is CaptureOutcome.Retained -> { if (id != null) send(CameraEvent.MediaRetained(id, outcome.media)); ui = ui.copy(notice = if (result.failure == CameraError.STORAGE_FULL) CameraNotice.STORAGE_FULL else CameraNotice.RETAINED) }
            is CaptureOutcome.Failed -> { if (id != null) send(CameraEvent.PhotoFailed(id, outcome.error)); ui = ui.copy(notice = if (outcome.error == CameraError.STORAGE_FULL) CameraNotice.STORAGE_FULL else CameraNotice.SAVE_FAILED) }
        }
        if (id != null && captureId.get() == id) { captureId.set(null); complete(result.outcome) }
    }
    internal fun selfie(uri: Uri) { if (ui.capabilities?.facing == Facing.FRONT) MediaNotes.of(app).selfie(uri) }
    internal fun refreshInventory() {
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
    /** Scenes share the photo session, so choosing one needs no new session unless video is open. */
    fun selectMode(mode: CameraMode) {
        if (serving) return
        val session = mode.session
        if (!ui.offered(mode) || ui.ioBusy || ui.captureInFlight || ui.recording.storageBusy || ui.countdown != null || state.video.busy) return
        if (state.thermalBlocked || mode == ui.shownMode && state.preview != PreviewLifecycle.SUSPENDED) return
        val before = ui.shownMode; val lens = lens(mode) ?: ui.selected
        // Video modes differ in speed and steadiness, which a running session cannot change.
        val reopen = lens != ui.selected || session == CameraMode.VIDEO && !(before in LIVE_VIDEO && mode in LIVE_VIDEO)
        if (session != state.mode) { if (!send(CameraEvent.ModeRequested(session))) return }
        else if (reopen && !send(CameraEvent.SessionInvalidated(if (lens != ui.selected) InvalidationReason.CAMERA_SWITCH else InvalidationReason.CONFIGURATION_CHANGED))) return
        beforeMacro = if (mode == CameraMode.MACRO) beforeMacro ?: ui.selected else null
        if (ui.keepSetup) capturePreferences.edit { putString(KEPT_MODE, mode.name) }
        thaw(); distant.reset(); wideScene.reset(); ui = ui.copy(wide = false)
        val manual = before == CameraMode.PRO_PHOTO || before == CameraMode.PRO_VIDEO; val near = before == CameraMode.MACRO
        ui = if (session == CameraMode.PHOTO) ui.copy(scene = mode, selected = lens, pro = ProSettings(), queued = false, largest = null) else ui.copy(videoScene = mode, selected = lens, pro = ProSettings(), queued = false)
        if (manual) updatePro(ProSettings()) else if (state.preview == PreviewLifecycle.ACTIVE) boundCamera?.let(::applyRequest)
        if (mode == CameraMode.MACRO) approach() else if (near && ui.zoom > 1f && state.preview == PreviewLifecycle.ACTIVE) glideZoom(1f)
        watchRest(); maybeOpen()
    }
    private fun raw(camera: CameraDescription) = camera.professional.rawSizes.isNotEmpty() && camera.capabilities.advertises(Feature.RAW)
    /** The camera that a mode needs, or null when the one in use is right. */
    private fun lens(mode: CameraMode): String? {
        val current = known.firstOrNull { it.capabilities.cameraId == ui.selected }; val back = known.filter { it.capabilities.facing == Facing.BACK }; val main = back.firstOrNull { it.capabilities.cameraId == ui.choices.firstOrNull { choice -> choice.facing == Facing.BACK }?.id }
        val normal = ui.mainLens?.takeIf { ui.selected == ui.ultrawide?.id }
        fun near(of: CameraDescription) = of.professional.maximumFocusDiopters ?: 0.0
        return when (mode) {
            // A small extra lens is only worth its smaller sensor when it comes clearly closer.
            CameraMode.MACRO -> (back.filter { it !== main && near(it) >= 1.5 * maxOf(main?.let(::near) ?: 0.0, 4.0) && (it.burstSizes + it.resolutions.live).any { size -> size.pixels >= 5_000_000 } }.maxByOrNull(::near) ?: main)?.capabilities?.cameraId
            CameraMode.DOCUMENT, CameraMode.PANORAMA -> if (current?.capabilities?.facing == Facing.FRONT) main?.capabilities?.cameraId else beforeMacro ?: normal
            // These need what only the main sensor has: its size, its light or its speed.
            CameraMode.PORTRAIT, CameraMode.HIGH_RESOLUTION, CameraMode.SLOW_MOTION -> beforeMacro ?: normal
            CameraMode.RAW_DNG -> if (current != null && raw(current)) null else (main?.takeIf(::raw) ?: known.firstOrNull(::raw))?.capabilities?.cameraId
            else -> beforeMacro
        }
    }
    /** What the phone's automatic exposure uses now, as a starting point for manual values. */
    fun measuredExposure(): Pair<Int, Long>? = state.generation?.let(frames::latest)?.let { frame -> frame.iso?.let { iso -> frame.exposureNanos?.let { iso to it } } }
    fun updatePro(value: ProSettings) {
        ui = ui.copy(pro = value)
        val token = state.generation ?: return
        val camera = boundCamera ?: return
        if (state.preview != PreviewLifecycle.ACTIVE) return
        applyRequest(camera)?.addListener({ if (usable(token) && !granted()) send(CameraEvent.PermissionRevoked) }, main)
    }
    fun selectAperture(value: Float) { if (value !in PortraitRows.APERTURES) return; capturePreferences.edit { putFloat(APERTURE, value) }; ui = ui.copy(aperture = value) }
    fun selectVideoQuality(quality: String) {
        if (state.mode != CameraMode.VIDEO || state.photo.busy || state.video.busy || ui.ioBusy || ui.captureInFlight) return
        if (video.selectQuality(quality) && send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))) maybeOpen()
    }
    fun selectFrameRate(rate: FrameRate) = reopenVideo { video.selectRate(rate) }
    fun setVideoSteady(choice: SteadyChoice) = reopenVideo { video.selectSteady(choice) }
    private fun reopenVideo(change: () -> Boolean) {
        if (state.mode != CameraMode.VIDEO || state.photo.busy || state.video.busy || ui.ioBusy || ui.captureInFlight) return
        if (change() && send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))) maybeOpen()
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
            val limits = admission.limits?.let { most -> servedLimits?.let { VideoLimits(minOf(most.maximumBytes, it.maximumBytes), minOf(most.maximumDurationMillis, it.maximumDurationMillis)) } ?: most }
            if (limits == null) { video.decline(id, RecordingError.RESOURCE_LIMIT); return@diskAndStart }
            if (!video.qualityAdmitted()) { video.blocked(setOf(VideoAdmissionBlock.QUALITY)); video.decline(id, RecordingError.RESOURCE_LIMIT); return@diskAndStart }
            video.start(id, generation, limits)
        }
    }
    fun stopVideo() { send(CameraEvent.VideoStopRequested) }
    fun pauseVideo() { if (state.video.phase == RecordingState.RECORDING) video.pause() }
    fun resumeVideo() { if (state.video.phase == RecordingState.PAUSED) video.resume() }
    private fun videoEvent(event: CameraEvent) {
        val accepted = send(event)
        // The app may have been closed while the recording was being stored; what the mode promised still happens.
        if (!accepted && disposed && event is CameraEvent.VideoFinalized) ((event.result as? RecordingResult.Published)?.media?.uri?.value?.toUri())?.let { finishRecording(it, video.ended) }
        if (accepted && event is CameraEvent.VideoStarted && ui.videoScene == CameraMode.PANORAMA) { sweeping = true; boundCamera?.let(::applyRequest) }
        if (accepted && event is CameraEvent.VideoFinalized) {
            if (sweeping) { sweeping = false; boundCamera?.let(::applyRequest) }
            ((event.result as? RecordingResult.Published)?.media?.uri?.value?.toUri())?.let { finishRecording(it, video.ended) }
            if (!disposed) ui = ui.copy(notice = when (val result = event.result) {
                is RecordingResult.Published -> CameraNotice.SAVED
                is RecordingResult.Failed -> if (result.output is com.precisioncam.core.media.MediaOutput.Recoverable) CameraNotice.RETAINED else CameraNotice.SAVE_FAILED
            })
            updateRotation(); maybeOpen()
        }
    }
    /** What the mode promised happens now, after the recording is safe in the gallery. The [moments] in it that are to be photos come first, because the recording may go afterwards. */
    private fun finishRecording(uri: Uri, moments: List<Long>) {
        selfie(uri); if (serving) { ui = ui.copy(served = uri); return }; val job = finishJob(uri); if (moments.isEmpty() || android.os.Build.VERSION.SDK_INT < 29) { job?.let(finishing::add); return }
        Processing.hold(app)
        mediaExecutor.execute {
            val cut = VideoCut(app); var last: Uri? = null
            for (moment in moments) runCatching { cut.still(uri, moment) }.onSuccess { last = it }.onFailure { noted("VIDEO_STILL", it) }
            main.execute { last?.let { if (!disposed) ui = ui.copy(lastPublished = it) }; job?.let(finishing::add); Processing.release(app) }
        }
    }
    private fun finishJob(uri: Uri): FinishJob? {
        // The app's finishing works with eight bits a colour, so a recording with ten stays as it is.
        if (ui.recording.radiantOn || serving) return null
        val phone = (ui.recording.stream?.steadiness ?: Steadiness.NONE) != Steadiness.NONE; val smooth = ui.recording.rate == FrameRate.SMOOTH && ui.recording.stream?.rate != RateRange(60, 60)
        // What the phone steadied itself is not cropped again. Its light and colours still need to be evened out.
        val choice = if (ui.recording.steady == SteadyChoice.NORMAL && phone) SteadyChoice.OFF else ui.recording.steady
        val kind = when (ui.videoScene) {
            CameraMode.TIME_LAPSE -> VideoFinish.TIME_LAPSE; CameraMode.SLOW_MOTION -> VideoFinish.SLOW_MOTION; CameraMode.PANORAMA -> VideoFinish.PANORAMA
            else -> if (ui.recording.steady != SteadyChoice.OFF || smooth) VideoFinish.STEADY else return null
        }
        val angle = Math.toDegrees(2 * kotlin.math.atan(kotlin.math.tan(Math.toRadians((description ?: known.firstOrNull { it.capabilities.cameraId == ui.selected })?.viewAngle ?: 65.0) / 2) / ui.zoom.coerceAtLeast(0.3f)))
        return FinishJob(uri, kind, choice, angle, removeSource = kind == VideoFinish.TIME_LAPSE || kind == VideoFinish.PANORAMA || !ui.keepOriginals, smooth = smooth && kind == VideoFinish.STEADY)
    }
    /** Steadies a stored video again or for the first time. It always becomes a new video. */
    fun steadyVideo(uri: Uri) = finishing.add(FinishJob(uri, VideoFinish.STEADY, SteadyChoice.STRONG, smooth = ui.recording.rate == FrameRate.SMOOTH, asked = true))
    /** What waits for the charger is made now. */ fun hurryVideos() = finishing.hurry()
    fun retryVideo(token: String) { if (!state.video.busy && !state.photo.busy && !ui.ioBusy) video.retry(token) }
    fun exportVideo(token: String, destination: Uri) { if (!state.video.busy && !state.photo.busy && !ui.ioBusy) video.retry(token, destination) }
    fun privateVideoUri(token: String): Uri = video.privateUri(token)
    fun videoSavedComposition(requestNanos: Long) = video.savedComposition(requestNanos)
    /** A chosen ratio is travelled to; [setZoom] follows the fingers. */
    fun glideZoom(ratio: Float) = zoomController.request(ratio.toDouble(), ZoomInput.RATIO_ACTION)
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
        governor.reset()
        control(boundCamera?.cameraControl?.setExposureCompensationIndex(index.coerceIn(descriptor.minIndex, descriptor.maxIndex)), token) { actual -> ui = ui.copy(ev = actual) }
    }
    fun cycleFlash() = selectFlash(ui.flash.next())
    fun selectFlash(value: FlashSetting) {
        if (state.mode != CameraMode.PHOTO) return
        val token = state.generation ?: return
        if (ui.torchOn || !controlsAllowed() || !ui.screenFlash && ui.capabilities?.supports(Feature.FLASH, token) != true) return
        flashWish = value; if (ui.keepSetup) capturePreferences.edit { putInt(KEPT_FLASH, value.ordinal) }
        if (ui.screenFlash) ui = ui.copy(flash = value) else pulse(value)
    }
    private fun pulse(value: FlashSetting) {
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
        if (enabled) { flashWish = FlashSetting.OFF; imageCapture?.flashMode = ImageCapture.FLASH_MODE_OFF; ui = ui.copy(flash = FlashSetting.OFF) }
        control(camera.cameraControl.enableTorch(enabled), token) { ui = ui.copy(torchOn = camera.cameraInfo.torchState.value == TorchState.ON) }
    }
    /** [hold] keeps focus and light there until another point is touched; otherwise the phone takes over again after a while. */
    fun focus(x: Float, y: Float, hold: Boolean = false): Boolean {
        val token = state.generation ?: return false
        val descriptor = ui.capabilities?.controls?.focus?.availableFor(token) ?: return false
        val view = view ?: return false
        if (!controlsAllowed()) return false
        val flags = (if (descriptor.supportsTapAf) FocusMeteringAction.FLAG_AF else 0) or (if (descriptor.supportsTapAe) FocusMeteringAction.FLAG_AE else 0)
        if (flags == 0) return false
        val point = view.meteringPointFactory.createPoint(x.coerceIn(0f, view.width.toFloat()), y.coerceIn(0f, view.height.toFloat()))
        val action = FocusMeteringAction.Builder(point, flags).run { if (hold) disableAutoCancel() else setAutoCancelDuration(TOUCH_SECONDS, TimeUnit.SECONDS) }.build()
        val camera = boundCamera ?: return false
        if (!camera.cameraInfo.isFocusMeteringSupported(action)) return false
        // The request for a face would otherwise outrank the touched point.
        touchedUntil = if (hold) Long.MAX_VALUE else SystemClock.elapsedRealtime() + TOUCH_SECONDS * 1_000
        val held = followed != null || distant.diopters != null || wideScene.wide; follower.reset(); followed = null; distant.reset(); wideScene.reset(); ui = ui.copy(wide = false)
        thaw(); if (held) applyRequest(camera)
        // What was added for a face must not brighten the point that is measured now.
        if (descriptor.supportsTapAe) { if (governor.index != 0 && ui.ev == 0) camera.cameraControl.setExposureCompensationIndex(0); governor.reset() }
        focusWatch.reset()
        ui = ui.copy(focusFeedback = FocusFeedback.WORKING, focusHeld = false)
        control(camera.cameraControl.startFocusAndMetering(action), token) { result ->
            ui = ui.copy(focusHeld = hold, focusFeedback = FocusFeedbackPolicy.completed(descriptor.type, descriptor.supportsTapAf, result.isFocusSuccessful),
                notice = if (hold) CameraNotice.FOCUS_HELD else if (!descriptor.supportsTapAf) CameraNotice.METERED else if (result.isFocusSuccessful) CameraNotice.FOCUSED else CameraNotice.FOCUS_NOT_LOCKED)
        }
        return true
    }
    fun centerFocus() { view?.let { focus(it.width / 2f, it.height / 2f) } }
    /** A running countdown freezes the composition, so the exposure cannot meet a pending command. */
    /** A photo needs no more than a running session. That the app is still trying out the controls of a camera it has just opened must not cost the moment. */
    internal fun shutterAllowed() = !ui.controlsBusy || ui.settling
    internal fun photoAllowed() = shutterAllowed() && ui.countdown == null && foreground && granted() && !state.thermalBlocked && state.preview == PreviewLifecycle.ACTIVE && !state.photo.busy && !ui.ioBusy && !ui.captureInFlight &&
        !ui.recording.storageBusy && !state.video.busy
    private fun controlsAllowed() = ui.countdown == null && foreground && granted() && !state.thermalBlocked && state.preview == PreviewLifecycle.ACTIVE && !state.photo.busy && !ui.controlsBusy && !ui.ioBusy && !ui.captureInFlight &&
        !ui.recording.storageBusy && state.video.phase !in setOf(RecordingState.STARTING, RecordingState.FINALIZING)
    private fun <T> control(future: ListenableFuture<T>?, token: SessionGeneration, success: (T) -> Unit) {
        if (future == null) return
        val operation = ++controlVersion
        ui = ui.copy(controlsBusy = true)
        future.addListener({
            if (!usable(token) || operation != controlVersion) return@addListener
            runCatching { success(future.get()) }.onFailure { ui = ui.copy(notice = CameraNotice.CONTROL_FAILED, focusFeedback = if (ui.focusFeedback == FocusFeedback.WORKING) FocusFeedback.FAILED else ui.focusFeedback, focusHeld = false); if (!granted()) send(CameraEvent.PermissionRevoked) }
            ui = ui.copy(controlsBusy = false)
        }, main)
        handler.postDelayed({ if (usable(token) && operation == controlVersion && ui.controlsBusy) {
            controlVersion++; future.cancel(true); ui = ui.copy(controlsBusy = false, notice = CameraNotice.CONTROL_FAILED, focusFeedback = if (ui.focusFeedback == FocusFeedback.WORKING) FocusFeedback.FAILED else ui.focusFeedback)
        } }, 4_000)
    }
    internal fun rotation() = view?.display?.rotation ?: Surface.ROTATION_0
    /** Which way up the next photo or video is. A screen that has turned itself already says so; one that stays upright leaves it to the sensor. */
    internal fun turned() = rotation().let { if (it == Surface.ROTATION_0) held else it }
    fun updateRotation() { imageCapture?.targetRotation = turned(); preview?.targetRotation = rotation(); if (!state.video.busy) video.useCase?.targetRotation = turned()
        val tilt = if (rotation() == Surface.ROTATION_0) HeldTurn.of(held) else 0; if (tilt != ui.tilt) ui = ui.copy(tilt = tilt) }
    override suspend fun close() { withContext(Dispatchers.Main.immediate) { dispose() } }
    fun dispose() {
        if (disposed) return
        sensorCancelled = true; closed = true
        // Both queues go on without this screen.
        finishing.listen(null); finishing.busy = false; photos.listen(null); photos.busy = false
        detach(); disposed = true; watch.close(); extras.close(); ring.close(); whereabouts.follow(false); microphones.follow(false); clicks?.release(); thermal.close(); display.unregisterDisplayListener(displayListener)
        runCatching { app.getSystemService(android.hardware.camera2.CameraManager::class.java).unregisterAvailabilityCallback(availability) }
        complete(CaptureOutcome.Failed(CameraError.CANCELLED)); scope.cancel()
        handler.removeCallbacksAndMessages(null)
        // Process-lifetime workers finish already acquired media; they retain no camera/surface.
    }
}
