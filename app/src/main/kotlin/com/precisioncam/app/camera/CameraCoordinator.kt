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
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MeteringPointFactory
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.google.common.util.concurrent.ListenableFuture
import com.precisioncam.app.burst.BurstImages
import com.precisioncam.app.feedback.PhoneTest
import com.precisioncam.app.feedback.Trail
import com.precisioncam.app.media.Chosen
import com.precisioncam.app.media.FinishJob
import com.precisioncam.app.media.FinishingState
import com.precisioncam.app.media.NegativeStore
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
import com.precisioncam.app.media.RetainedPhoto
import com.precisioncam.app.media.ShotJudge
import com.precisioncam.app.media.VideoCut
import com.precisioncam.app.media.VideoFinishQueue
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.PhoneLimits
import com.precisioncam.core.performance.PhoneMeasures
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.performance.WorkloadBudget
import com.precisioncam.core.processing.*
import com.precisioncam.core.video.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/** What the maker's modes are called here. */
internal val MAKERS = mapOf(CameraMode.PHOTO to OemExtension.HDR, CameraMode.NIGHT to OemExtension.NIGHT, CameraMode.PORTRAIT to OemExtension.BOKEH)
private const val MAKER_MODES = "maker_modes"
/** The longest series. The files go to the gallery one by one, so this bounds time and room, not memory. */ private const val MOST_SERIES = 20
/** Video modes that share one session and differ only in what may be set by hand. */
private val LIVE_VIDEO = setOf(CameraMode.VIDEO, CameraMode.PRO_VIDEO)
private const val MIRROR_SELFIES = "mirror_selfies"
private const val VOLUME_KEYS = "volume_keys"; private const val KEEP_SETUP = "keep_setup"; private const val KEPT_TIMER = "kept_timer"; private const val KEPT_FLASH = "kept_flash"; private const val KEPT_MODE = "kept_mode"
/** Modes that open on every phone without another lens or a large picture, so that a start never ends in an error. */
private val STARTABLE = setOf(CameraMode.PHOTO, CameraMode.PORTRAIT, CameraMode.NIGHT, CameraMode.DOCUMENT, CameraMode.PRO_PHOTO, CameraMode.VIDEO, CameraMode.PRO_VIDEO, CameraMode.TIME_LAPSE)
/** Milliseconds the white screen needs to be seen, the longest wait for the exposure to follow it, and the longest it may stay. */ private const val SCREEN_LIT = 260L; private const val SCREEN_SETTLES = 1_100L; private const val SCREEN_LONGEST = 6_000L
/** ISO times seconds: about ISO 500 at 1/25 s, which is a lamp in the evening. */ private const val DIM_LIGHT = 20.0
private const val PROFILE = "profile"; private const val START_PROFILE = "start_profile"; private const val MEASURED_ENGINE = "measured_engine_ms"
private const val KEEP_ORIGINALS = "keep_originals"
private const val APERTURE = "aperture"
private const val FORMAT = "photo_format"
private const val ENGINE_SPEED = "nanos_per_pixel_frame"
/** The most that the engine enlarges by itself. */
private const val MOST_ZOOM = 8f
/** Pixels kept around the zoomed part, so that a moving hand does not leave it. */
private const val SURROUNDINGS = 64
/** Finished photos taken for one merged picture. */
private const val MOST_STILLS = 6
/** Nobody holds a phone still for long: after this time a live burst ends as soon as it has [LEAST_STILLS] photos. */
private const val STILLS_MILLIS = 1_500L
/** A picture larger than its photos lives from their number, so it may take a little longer. */
private const val LARGER_MILLIS = 2_200L
private const val LEAST_STILLS = 3
/** Photos for a scene that is too bright for one of them, when nobody asked for the most. */
private const val BRIGHT_STILLS = 3
/** The most that the ordinary profile takes, how long it may hold the phone still for them, and how long it may work on them afterwards. */ private const val ADAPTIVE_STILLS = 4; private const val BRIEF_MILLIS = 900L; private const val ADAPTIVE_MILLIS = 6_000L
/** Part of the viewfinder that has to be burnt out before a darker photo is worth its time. */
private const val BURNT = 0.035
/** From here on it is worth it even to somebody who wants a single quick photo. */
private const val MUCH_BURNT = 0.06
/** Light of that darker photo. */
private const val DARKER = 0.22
/** Modes in which the app shortens the exposure for movement. */
private val FROZEN = setOf(CameraMode.PHOTO, CameraMode.PORTRAIT)
/** Modes whose viewfinder shows the light of the finished photo. */
private val EVENED = setOf(CameraMode.PHOTO, CameraMode.PORTRAIT, CameraMode.HIGH_RESOLUTION)
/** Bursts that may wait for their processing. Their photos are files, so they cost room and not memory. */
private const val MOST_WAITING = 3
/** Modes whose light and focus the app leaves alone: the photographer decides, or the parts have to match. */
private val UNWATCHED = setOf(CameraMode.PRO_PHOTO, CameraMode.PRO_VIDEO, CameraMode.RAW_DNG, CameraMode.DOCUMENT, CameraMode.PANORAMA)
private const val RESOLUTION = "megapixels_camera_"
private const val WITHDRAWN = "refused_sizes_"
// Renamed in 0.3.1: before it, a single slow opening could keep a phone at smaller photos, so every phone is asked once more.
private const val LIVE_LIMIT = "live_sizes_asked_camera_"
/** How long a session may take before its speed is judged. */ private const val PACE_SETTLES = 3_000L
private const val SILENT_RUNS = "silent_runs_camera_"
/** How long a touched point keeps focus and light before the phone takes over again. */
private const val TOUCH_SECONDS = 8L

enum class VolumeKeys { SHUTTER, ZOOM, SOUND }
enum class CameraNotice { STARTING, READY, SAVED, RETAINED, STORAGE_FULL, SAVE_FAILED, EXPORTED, PERMISSION, NO_CAMERA, CAMERA_FAILED, COOLING, CONTROL_FAILED, FOCUSED, FOCUS_NOT_LOCKED, FOCUS_HELD, METERED, TIMER_MISSED, IMPROVED, IMPROVE_FAILED, SENSOR_FALLBACK, NO_PERSON, VIDEO_FINISHED, VIDEO_UNFINISHED, SERIES }
/** A series that was taken while the shutter was held. [best] is the one the app thinks is worth keeping. */
data class Series(val photos: List<Uri>, val best: Int)
/** The same scene through this app and through the mode of the phone's maker. */
data class Comparison(val mode: CameraMode, val running: Boolean, /** Whether the maker's photo won; null when one of the two failed. */ val maker: Boolean? = null)
enum class SensorStage { PREPARING, EXPOSING, PROCESSING, SAVING }
/** A capture that needed the camera for itself. The viewfinder shows [frozen] until it is live again. */
data class SensorWork(val stage: SensorStage, val megapixels: Int, val frames: Int, val frozen: android.graphics.Bitmap?)
/** A burst that is being turned into one photo while the camera is already free again. */
data class BurstProgress(val frames: Int, val megapixels: Int, val progress: Float = 0f)
/** The photographer's own settings; null leaves a value to the phone. Exposure is manual only when both of its parts are set. */
data class ProSettings(val iso: Int? = null, val exposureNanos: Long? = null, val focusDiopters: Float? = null, val whiteBalance: WhiteBalancePreset = WhiteBalancePreset.AUTO)
/** What happens to an ordinary photo after it is stored. */
data class Finish(val look: PhotoLook = PhotoLook.AUTOMATIC, val tag: String = PhotoImprover.TAG, val portrait: Boolean = false, /** Only the sheet of paper is kept, seen from above. */ val document: Boolean = false,
    /** How many times digital zoom stretched the photo, or null when only the photo itself can tell. */ val enlarged: Float? = null,
    /** How strongly a portrait's background is blurred. */ val blur: Float = PortraitRows.USUAL,
    /** What a portrait's people stand before. */ val backdrop: Backdrop = Backdrop.BLUR,
    /** What the owner asked for in the editor; the look, the blur and the backdrop above are the same as in here. */ val edit: PhotoEdit? = null) {
    /** Whether the engine may decide about the light itself; the editor's settings are the photographer's own. */ val automatic get() = tag != "edited"
}
data class BurstSummary(val size: PhotoDimensions, val plannedFrames: Int, val threads: Int, val report: BurstReport?, val fallback: BurstFallback?, val saved: List<Uri>,
    /** From the shutter until the first and until the last frame had arrived, when the viewfinder's own session took them. */ val firstMillis: Long? = null, val allMillis: Long? = null)
/** Several photos for one picture are being taken through the running viewfinder. */
data class Exposures(val done: Int, val total: Int)
/** [active] is null when nothing runs. [pairs] maps an improved photo to the one it came from. */
data class ImprovementState(val active: Uri? = null, val progress: Float = 0f, val waiting: Int = 0, val pairs: Map<Uri, Uri> = emptyMap(), val failed: Uri? = null)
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
    val flash: FlashSetting = FlashSetting.OFF, val mirrorSelfies: Boolean = false, val controlsBusy: Boolean = false, /** The controls of a camera that was just opened are being tried out; photos are possible already. */ val settling: Boolean = false, val ioBusy: Boolean = false,
    val captureInFlight: Boolean = false, val retained: List<RetainedPhoto> = emptyList(),
    val lastPublished: Uri? = null, val thermal: ThermalState = ThermalState.UNKNOWN,
    val notice: CameraNotice = CameraNotice.STARTING,
    val focusFeedback: FocusFeedback = FocusFeedback.IDLE,
    /** Focus and light stay at the touched point until another one is touched. */ val focusHeld: Boolean = false,
    val previewDimensions: PhotoDimensions? = null,
    val photoDimensions: PhotoDimensions? = null,
    val measurements: CaptureMeasurements? = null,
    val resolutionInventory: JpegResolutionInventory? = null,
    val requestedPhotoDimensions: PhotoDimensions? = null,
    val recording: VideoUiState = VideoUiState(),
    val extensions: ExtensionInventory? = null,
    val professional: ProfessionalCameraInventory? = null,
    val profile: PhotoProfile = PhotoProfile.PRECISION_ADAPTIVE,
    val keepOriginals: Boolean = true,
    val resolutionOptions: List<ResolutionOption> = emptyList(),
    val withheldMegapixels: Int? = null,
    val resolution: ResolutionOption? = null,
    val sensor: SensorWork? = null,
    val burst: BurstSummary? = null,
    val improvement: ImprovementState = ImprovementState(),
    /** Photo mode in use: the ordinary one, or a scene that shares its session. */ val scene: CameraMode = CameraMode.PHOTO,
    /** The same for the video session. */ val videoScene: CameraMode = CameraMode.VIDEO,
    /** The size chosen in the high-resolution scene; null is the largest one. */ val largest: ResolutionOption? = null,
    /** Whether any camera hands out the sensor's own data. */ val rawOffered: Boolean = false,
    /** How near this camera focuses, in metres, or null when the phone does not say. */ val nearestMetres: Float? = null,
    val finishing: FinishingState = FinishingState(),
    val processing: BurstProgress? = null, val exposures: Exposures? = null,
    val pro: ProSettings = ProSettings(),
    /** Lens opening whose blur a portrait gets. */ val aperture: Float = 2.8f,
    /** Shape of the next photo, and how long this screen is compared to its width. */ val format: PhotoFormat = PhotoFormat.CLASSIC, val screenRatio: Double = 16.0 / 9,
    /** The main camera that faces the way of the one in use, and the ultrawide lens beside it when the phone lists that as a camera of its own. */ val mainLens: String? = null, val ultrawide: WideLens? = null,
    /** The last view of one lens while the next one opens. */ val crossing: android.graphics.Bitmap? = null,
    /** Something fast is in the picture and the exposure is short for it: its time in nanoseconds, or 0 when the phone chooses it. */ val freezing: Long? = null,
    /** The whole view is in focus rather than one spot. */ val wide: Boolean = false,
    /** The camera was lost and the app is opening it again by itself. */ val reopening: Boolean = false,
    /** The screen itself is lighting a selfie at this moment. */ val screenLight: Boolean = false,
    /** What the volume keys do while the camera is on the screen. */ val volumeKeys: VolumeKeys = VolumeKeys.SHUTTER,
    /** The next start continues with the mode, flash and timer of this one. */ val keepSetup: Boolean = false,
    /** Degrees by which icons have to turn to stand upright on a screen that does not turn itself. */ val tilt: Int = 0,
    /** Modes in which the phone maker's own way takes the photo. */ val makers: Set<CameraMode> = emptySet(), val comparison: Comparison? = null,
    /** The shutter is held and photos follow one another. */ val series: Boolean = false, val lastSeries: Series? = null,
    /** The phone lies or stands still, so that a night photo may expose for longer. */ val resting: Boolean = false,
    /** What the owner has chosen once and for all. */ val wishes: CameraWishes = CameraWishes(),
    /** What the test of this phone measured for the finishing of one large photo. */ val workMillis: Int? = null,
    /** This camera makes Ultra HDR photos, and the open session does. */ val radiantOffered: Boolean = false, val radiantOn: Boolean = false,
    /** What was taken for another app that waits for it. */ val served: Uri? = null,
    /** The test of this phone, as far as it has come. */ val phoneTest: PhoneTest? = null,
    /** The shutter was pressed while the previous photo was still being stored. */ val queued: Boolean = false,
) {
    val shownMode: CameraMode get() = if (camera.mode == CameraMode.PHOTO) scene else videoScene
    /** A front camera without a lamp of its own: the screen lights the face instead. */
    val screenFlash: Boolean get() = camera.mode == CameraMode.PHOTO && capabilities?.facing == Facing.FRONT && !capabilities.advertises(Feature.FLASH)
    /** Modes for which this phone's maker offers a way of its own. */
    val makersOffered: List<CameraMode> get() = MAKERS.filter { (_, kind) -> extensions?.observations?.get(kind)?.availability == ExtensionAvailability.ADVERTISED_BIND_REQUIRED }.keys.toList()
    /** A flash is possible now, from whatever lights it. */
    val flashOffered: Boolean get() = camera.mode == CameraMode.PHOTO && (screenFlash || camera.generation?.let { capabilities?.supports(Feature.FLASH, it) } == true)
    /** What the photo is cut to, or null for all of it. A page has its own shape. */
    val cut: Double? get() = if (camera.mode != CameraMode.PHOTO || scene == CameraMode.DOCUMENT || format == PhotoFormat.CLASSIC) null else format.ratio(screenRatio)
    /** Megapixels that are left of [size] in the chosen format. */
    fun kept(size: PhotoDimensions): Int = Math.round(size.pixels / 1_000_000.0 * (cut?.let { PhotoCut.share(size.width, size.height, it) } ?: 1.0)).toInt()
    /** The ultrawide lens where the mode in use has a purpose for it. */
    val wideLens: WideLens? get() = ultrawide?.takeIf { shownMode in WIDE_MODES }
    /** What the zoom of the open camera has to be multiplied by, so that 1× is always the main one. */
    val lensScale: Float get() = wideLens?.takeIf { it.id == selected }?.ratio ?: 1f
    /** The full sensor cannot be zoomed without discarding what it adds, so zoomed photos use the ordinary size. */
    val activeResolution: ResolutionOption? get() = if (zoom !in 0.95f..1.05f) null else when (scene) {
        CameraMode.PHOTO -> resolution
        // The photographer's own settings live in the ordinary session; a larger size opens another one without them.
        CameraMode.PRO_PHOTO -> resolution?.takeIf { pro == ProSettings() && it.route in setOf(SensorRoute.STANDARD, SensorRoute.MAXIMUM_SENSOR) }
        CameraMode.HIGH_RESOLUTION -> largest ?: resolutionOptions.lastOrNull()
        else -> null
    }
    /** What this phone can do in [mode]. Finished videos and raw files need the shared gallery of Android 10. */
    fun offered(mode: CameraMode): Boolean = when (mode) {
        CameraMode.RAW_DNG -> rawOffered && android.os.Build.VERSION.SDK_INT >= 29
        CameraMode.TIME_LAPSE, CameraMode.SLOW_MOTION, CameraMode.PANORAMA -> android.os.Build.VERSION.SDK_INT >= 29
        else -> true
    }
    private companion object { val WIDE_MODES = setOf(CameraMode.PHOTO, CameraMode.NIGHT, CameraMode.PRO_PHOTO, CameraMode.VIDEO, CameraMode.PRO_VIDEO, CameraMode.TIME_LAPSE) }
}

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
    private val follower = FaceFollower()
    private var followed: SubjectBox? = null
    /** Until when a touched point has priority over faces. */
    private var touchedUntil = 0L
    /** Exposure that the app adds by itself so that a person stays visible. The photographer's own setting always wins. */
    private val governor = LightGovernor()
    private val focusWatch = FocusWatch()
    private val lamps = LampLight(LampLight.mains(runCatching { app.getSystemService(android.telephony.TelephonyManager::class.java)?.networkCountryIso?.ifBlank { null } }.getOrNull() ?: java.util.Locale.getDefault().country))
    private val guide = ShutterGuide(lamps)
    private val pace = ViewfinderPace()
    /** The first seconds of a session, or those after a photo, are no measure of its speed. */ private var paceFrom = 0L
    private val paceTick = Runnable { keepPace() }
    private val distant = DistantFocus()
    private val wideScene = WideScene()
    /** Where this lens is sharp from close by to the horizon, in dioptres, when the phone knows its distances. */ private var hyperfocal: Float? = null
    /** Part of the last viewfinder picture that was burnt out. */ private var burnt = 0.0
    /** Exposure of the one photo that saves what is too bright for the others. */ private var shaded: ShutterGuide.Exposure? = null
    private val watch = ViewfinderWatch(handler, { view }, ::watching, { ui.thermal != ThermalState.NOMINAL || state.photo.busy || ui.processing != null },
        { state.mode == CameraMode.PHOTO && ui.shownMode in FROZEN }, { state.mode == CameraMode.PHOTO && ui.shownMode in EVENED && PaceRelief.PLAIN_SCREEN !in pace.given && ui.profile != PhotoProfile.NATURAL && ui.thermal == ThermalState.NOMINAL }, ::moved, ::scene)
    /** The second around each photo, where the owner wants it. */ private val ring = MomentRing(app, handler, { view }, { ui }) { MomentRing.turn(turned()) }
    /** The one that belongs to the photo that is being taken, and to the one that CameraX has in hand. */ private var moment: String? = null; private var momentOf: Pair<String, String>? = null
    private fun link(moment: String?, photo: Uri?) { if (moment != null && photo != null) MediaNotes.of(app).moment(photo, moment) }
    /** Instruments and codes over the viewfinder. */ internal val extras = ViewfinderExtras(handler, { view }) { ui }
    private val whereabouts = com.precisioncam.app.media.Whereabouts(app).also { from -> repository.here = { if (ui.wishes.place) from.now() else null } }
    private var clicks: android.media.MediaActionSound? = null
    private var opening = false
    private var openVersion = 0L
    private var controlVersion = 0L
    private var lastRationale = false
    private var foreground = false
    private var disposed = false
    /** A Camera2 session of [SensorCapture] owns the camera; the viewfinder must not reopen it yet. */
    private var sensorActive = false
    @Volatile private var sensorCancelled = false
    private val refused = mutableSetOf<Pair<String, ResolutionOption>>()
    private val improver = PhotoImprover(app, repository)
    @Volatile private var closed = false
    private var terminal: ((CaptureOutcome) -> Unit)? = null
    private var eventSink: ((CameraEvent) -> Unit)? = null
    private val finishing = VideoFinishQueue.of(app)
    private val photos = PhotoFinishQueue.of(app)
    /** Every camera as it was last described, so that a mode can ask for the lens it needs. */ private var known: List<CameraDescription> = emptyList()
    /** The camera to return to after macro. */ private var beforeMacro: String? = null
    /** Zoom that was asked for together with another lens. */ private var zoomAfter: Float? = null
    /** Extra lenses that this phone lists but would not open. */ private val brokenLenses = mutableSetOf<String>()
    private var fastSession: androidx.camera.core.SessionConfig? = null
    /** Light and colour stand still while the camera sweeps, or the parts of a panorama would not match. */ private var sweeping = false
    /** One exposure and one white balance for the photos of one picture. */ private var holding = false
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
        private set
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
    private val rest = RestWatch(app) { still -> ui = ui.copy(resting = still) }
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
    private val zoomController = CameraZoomController(handler, main,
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
        Trail.start(app)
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
    private fun usable(token: SessionGeneration) = !disposed && foreground && granted() && !state.thermalBlocked && binding == token && state.generation == token
    private fun maybeOpen() {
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
    private fun jpeg(format: Int) = format == ImageFormat.JPEG || android.os.Build.VERSION.SDK_INT >= 34 && format == ImageFormat.JPEG_R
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
    private fun name(option: ResolutionOption) = "${option.size.width}x${option.size.height}/${option.route}/${option.camera.orEmpty()}"
    /** Sizes that this phone mentions but refused once. They stay out until the next version of the app, because each attempt costs seconds. */
    private fun withdrawn(id: String?): Set<String> = capturePreferences.getStringSet(WITHDRAWN + com.precisioncam.app.BuildConfig.VERSION_CODE + "_" + id, null).orEmpty()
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
    private fun fail(error: CameraError, autoRetry: Boolean = true, point: BindingIssuePoint = BindingIssuePoint.UNSPECIFIED, nativeCode: Int? = null) {
        if (disposed) return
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
    private fun send(event: CameraEvent): Boolean {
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
    private fun developed(look: PhotoLook = PhotoLook.AUTOMATIC): Finish? { val style = ui.wishes.style; val natural = ui.profile == PhotoProfile.NATURAL
        return if (natural && style == com.precisioncam.core.processing.PhotoStyle.ORIGINAL) null else Finish((if (natural) PhotoLook.PLAIN else look).styled(style)) }
    private fun worn(look: PhotoLook) = look.styled(ui.wishes.style)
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
    private fun expose(): Boolean { moment = if (serving) null else ring.press(); return exposed().also { if (it) { click(); val id = captureId.get(); val now = moment; momentOf = if (id != null && now != null) id to now else null }; moment = null } }
    private fun exposed(): Boolean {
        // A pulse lights one exposure, not a burst. While one burst is being merged, the next photo is an ordinary one.
        val quiet = (ui.flash != FlashSetting.ON || ui.screenFlash) && !ui.torchOn
        val burst = quiet && PhotoWorkers.burst.availablePermits() > 0 && liveWaiting == 0
        val improved = developed()
        when (ui.scene) {
            CameraMode.NIGHT -> {
                if (quiet && makerPhoto(CameraMode.NIGHT)) return true
                if (burst) burstWork(BurstPlanner.MAX_FRAMES, 15_000, PhotoLook.NIGHT, "night")?.let { return sensorBurst(it) }
                if (burst) ordinaryStills(PhotoLook.NIGHT, "night")?.let { return sensorStills(it) }
                return takePhoto(Finish(worn(PhotoLook.NIGHT), "night"))
            }
            CameraMode.MACRO -> {
                if (burst) burstWork(8, 10_000, PhotoLook.MACRO, "macro")?.let { return sensorBurst(it) }
                if (burst) ordinaryStills(PhotoLook.MACRO, "macro")?.let { return sensorStills(it) }
                return takePhoto(Finish(worn(PhotoLook.MACRO), "macro"))
            }
            CameraMode.DOCUMENT -> return takePhoto(Finish(PhotoLook.DOCUMENT, "document", document = true))
            CameraMode.RAW_DNG -> return sensorRaw()
            CameraMode.PORTRAIT -> { if (quiet && makerPhoto(CameraMode.PORTRAIT)) return true
                val portrait = Finish(worn(PhotoLook.PORTRAIT), "portrait", portrait = true, blur = PortraitRows.strength(ui.aperture))
                // Merged first and cut out afterwards: less noise on the skin, and an outline that is easier to find.
                if (quiet && ui.profile != PhotoProfile.NATURAL && burst) { val most = if (ui.profile == PhotoProfile.MAXIMUM_QUALITY) maxOf(BRIGHT_STILLS, adaptive()) else adaptive(); val ordinary = ui.photoDimensions
                    if (most > 1 && ownZoom() == 1f && ordinary != null && ordinary.pixels <= JpegCapturePolicy.MAX_PIXELS) stillWork(ResolutionOption(ordinary, SensorRoute.STANDARD, stills = true), most = most, budget = ADAPTIVE_MILLIS, then = portrait)?.takeIf(::live)?.let { return liveBurst(it) } }
                return takePhoto(portrait)
            }
            CameraMode.PRO_PHOTO -> {
                ui.activeResolution?.let { return sensorPhoto(it) }
                return takePhoto(developed(PhotoLook.PRO))
            }
            else -> Unit
        }
        if (quiet && ui.scene == CameraMode.PHOTO && burnt > MUCH_BURNT && ui.activeResolution == null && makerPhoto(CameraMode.PHOTO)) return true
        // The running viewfinder takes the photos at once. Closing it for a session of the engine's own would cost seconds, and the moment with them.
        if (quiet && ui.scene == CameraMode.PHOTO && PhotoWorkers.burst.availablePermits() > 0 && liveWaiting < MOST_WAITING) liveOption()?.let { option -> val full = ui.profile == PhotoProfile.MAXIMUM_QUALITY || option.route == SensorRoute.MERGED; stillWork(option, most = if (full) MOST_STILLS else adaptive(), budget = if (full) 12_000 else ADAPTIVE_MILLIS)?.takeIf(::live)?.let { return liveBurst(it) } }
        // Closing the viewfinder takes longer than somebody needs to run out of the picture.
        if (ui.freezing != null && ui.activeResolution == null) return takePhoto(improved)
        ui.activeResolution?.let { option ->
            if (option.route == SensorRoute.STANDARD || option.route == SensorRoute.MAXIMUM_SENSOR) {
                if (burst && ui.profile == PhotoProfile.MAXIMUM_QUALITY && option.route == SensorRoute.STANDARD && option.size.pixels <= JpegCapturePolicy.MAX_PIXELS) stillWork(option)?.let { return sensorStills(it) }
                return sensorPhoto(option)
            }
            if (option.stills) {
                if (burst) stillWork(option)?.let { return sensorStills(it) }
                // One of those photos is still the largest that is possible now.
                if (option.source == ui.photoDimensions) return takePhoto(improved).also { taken -> if (taken) ui = ui.copy(notice = CameraNotice.SENSOR_FALLBACK) }
                return sensorPhoto(ResolutionOption(option.source, SensorRoute.STANDARD)).also { taken -> if (taken) ui = ui.copy(notice = CameraNotice.SENSOR_FALLBACK) }
            }
            if (burst) frameWork(option)?.let { return sensorBurst(it) }
            // Too little memory, too much heat or the flash: the photo is taken at the ordinary size, and the app says so.
            return takePhoto(improved).also { taken -> if (taken) ui = ui.copy(notice = CameraNotice.SENSOR_FALLBACK) }
        }
        if (burst && ui.profile == PhotoProfile.MAXIMUM_QUALITY) {
            burstWork(BurstPlanner.usefulFrames(state.generation?.let(frames::latestIso)), BurstPlanner.MAXIMUM_MILLIS, PhotoLook.MERGED, "burst")?.let { return sensorBurst(it) }
            ordinaryStills(PhotoLook.MERGED, "burst")?.let { return sensorStills(it) }
        }
        return takePhoto(improved)
    }
    /** What the light asks for at this moment. */
    private fun adaptive(): Int { val now = state.generation?.let(frames::latest); return AdaptiveBurst.frames(now?.iso, now?.exposureNanos, burnt > MUCH_BURNT, ui.freezing != null) }
    /** One burst: what is taken and what becomes of it. [area] rebuilds a part of the frames at another size, and [zoom] is what the camera itself does. */
    private class BurstWork(/** The merged photo is only the beginning of this. */ val then: Finish? = null, val plan: BurstPlan, val look: PhotoLook, val tag: String, val area: Reconstruction? = null, val zoom: Float, val option: ResolutionOption? = null, /** What the owner wore when the shutter was pressed. */ val style: com.precisioncam.core.processing.PhotoStyle) {
        /** The second around the photo, when it is kept. */ var moment: String? = null
        /** What is kept of each frame. */ val interest: Float get() = area?.let { plan.size.width.toFloat() / it.width } ?: 1f
        val size: PhotoDimensions get() = area?.let { PhotoDimensions(it.outputWidth, it.outputHeight) } ?: plan.size
    }
    /** Finished photos of the full size, merged at that size or, for a MERGED option, at a larger one. Each may take a second, so they are few. */
    private fun stillWork(option: ResolutionOption, look: PhotoLook = PhotoLook.MERGED, tag: String = if (option.route == SensorRoute.MERGED) "merged" else "burst", most: Int = MOST_STILLS, budget: Long = 12_000, then: Finish? = null): BurstWork? {
        val source = PhotoDimensions(option.source.width and 1.inv(), option.source.height and 1.inv()); val larger = option.route == SensorRoute.MERGED
        val plan = BurstPlanner.plan(engineDevice(), PhotoProfile.MAXIMUM_QUALITY, listOf(source), most = most, budget = budget) ?: return null
        return BurstWork(then, plan, look, tag, if (larger) Reconstruction(0, 0, source.width, source.height, option.size.width, option.size.height) else null, ui.zoom, option, ui.wishes.style).also { it.moment = moment }
    }
    /** For phones whose uncompressed frames are smaller than their ordinary photo, which would otherwise never merge anything. */
    private fun ordinaryStills(look: PhotoLook, tag: String): BurstWork? {
        val ordinary = ui.photoDimensions ?: return null; val option = ResolutionOption(ordinary, SensorRoute.STANDARD)
        if (description?.burstSizes?.any { it.pixels >= ordinary.pixels * 9 / 10 } != false || ordinary.pixels > JpegCapturePolicy.MAX_PIXELS || (ui.selected.orEmpty() to option) in refused) return null
        return stillWork(option, look, tag)
    }
    private fun frameWork(option: ResolutionOption): BurstWork? {
        if (option.route == SensorRoute.FRAMES) {
            val plan = BurstPlanner.plan(engineDevice(), PhotoProfile.MAXIMUM_QUALITY, listOf(option.size)) ?: return null
            return BurstWork(null, plan, PhotoLook.MERGED, "burst", zoom = ui.zoom, option = option, style = ui.wishes.style).also { it.moment = moment }
        }
        val plan = BurstPlanner.plan(engineDevice(), PhotoProfile.MAXIMUM_QUALITY, listOf(option.source), budget = 12_000) ?: return null
        return BurstWork(null, plan, PhotoLook.MERGED, "merged", Reconstruction(0, 0, option.source.width, option.source.height, option.size.width, option.size.height), ui.zoom, option, ui.wishes.style).also { it.moment = moment }
    }
    /**
     * The part of the zoom that the engine does itself: all of it, up to a limit. It has several samples for each new pixel and
     * cleans them before they grow; the phone would stretch one sample with its noise. Phones that change lenses while zooming keep their own way.
     */
    private fun ownZoom(): Float = if (description?.logical != false || ui.zoom < 1.05f) 1f else ui.zoom.coerceAtMost(MOST_ZOOM)
    /** The part of a frame that is merged, with the surroundings that alignment needs. */
    private fun share(zoom: Float): Double = (1.0 / zoom + 0.05).coerceAtMost(1.0).let { it * it }
    private fun engineDevice(): BurstDevice {
        val runtime = Runtime.getRuntime()
        return BurstDevice(runtime.availableProcessors(), runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()),
            capturePreferences.getFloat(ENGINE_SPEED, 200f).toDouble().coerceAtLeast(0.1), if (state.thermalBlocked) ThermalState.CRITICAL else ui.thermal)
    }
    /** Null when this phone cannot fuse a burst at its ordinary size right now: processing must never cost resolution. */
    private fun burstWork(most: Int, budget: Long, look: PhotoLook, tag: String): BurstWork? {
        val described = description ?: return null
        val ordinary = ui.photoDimensions ?: return null
        val sizes = described.burstSizes.filter { it.pixels >= ordinary.pixels * 9 / 10 && it.pixels <= JpegCapturePolicy.MAX_PIXELS }.let { all -> all.filter { it.isFourThree }.ifEmpty { all } }
        val zoom = ownZoom()
        val plan = BurstPlanner.plan(engineDevice(), PhotoProfile.MAXIMUM_QUALITY, sizes, most, budget, share(zoom)) ?: return null
        val area = if (zoom == 1f) null else Reconstruction.zoomed(plan.size.width, plan.size.height, zoom, plan.size.width, plan.size.height)
        return BurstWork(null, plan, look, tag, area, ui.zoom / zoom, style = ui.wishes.style).also { it.moment = moment }
    }
    /** Runs the real engine on a small synthetic burst. The first run warms the runtime and is not counted. */
    private fun measureEngine() {
        val random = java.util.Random(1)
        val frames = List(3) { YuvFrame.allocate(640, 480).also { frame -> random.nextBytes(frame.y); for (i in frame.y.indices) frame.y[i] = (100 + (frame.y[i].toInt() and 15)).toByte(); frame.u.fill(-128); frame.v.fill(-128) } }
        val speed = BurstFusion(BurstPlanner.threads(BurstDevice(Runtime.getRuntime().availableProcessors(), 0, 1.0, ThermalState.NOMINAL))).use { engine ->
            engine.fuse(frames)
            (0 until 2).minOf { val started = System.nanoTime(); engine.fuse(frames); (System.nanoTime() - started).toDouble() } / (640 * 480 * 3)
        }
        capturePreferences.edit { putFloat(ENGINE_SPEED, speed.toFloat()) }
    }

    /**
     * Hands the camera to [SensorCapture] and back. [store] runs while the viewfinder is already live again; for a burst it runs
     * beside the improvements, so that the next photo does not wait for it.
     */
    private fun <T> withSensor(work: SensorWork, refusal: ResolutionOption?, zoom: Float, finish: Finish?, interest: Float = 1f, /** Takes the photo without a session of this app. */ maker: ((() -> Unit) -> T)? = null, capture: (SensorCapture, () -> Unit) -> T, store: (T, Boolean) -> PhotoWriteResult?): Boolean {
        val current = state.generation ?: return false
        val id = ui.selected ?: return false
        val merging = work.frames > 1
        if (!photoAllowed() || zoomController.hasWork() || !usable(current) ||
            ui.capabilities == null || !memoryPermit.tryAcquire()) return false
        if (merging && !PhotoWorkers.burst.tryAcquire()) { memoryPermit.release(); return false }
        val degrees = when (turned()) { Surface.ROTATION_90 -> 90; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 270; else -> 0 }
        val settings = SensorSettings(refusal?.camera ?: id, degrees, zoom, ui.ev + if (ui.ev == 0) governor.index else 0, if (merging || ui.screenFlash) FlashSetting.OFF else ui.flash, ui.torchOn, interest, frames.newest(current)?.subject, ui.zoom, merging && ui.scene == CameraMode.NIGHT && rest.still)
        val mirrored = ui.capabilities?.facing == Facing.FRONT && ui.mirrorSelfies
        val enlarged = if (description?.logical != false) null else zoom
        val instead = finish ?: developed()
        val frozen = runCatching { view?.bitmap }.getOrNull()
        sensorActive = true; sensorCancelled = false
        ui = ui.copy(sensor = work.copy(frozen = frozen), captureInFlight = true)
        send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))
        captureExecutor.execute {
            val taken = try {
                val exposing = { main.execute { ui = ui.copy(sensor = ui.sensor?.copy(stage = SensorStage.EXPOSING)) } }
                Result.success(if (maker != null) maker(exposing) else SensorCapture(app, settings) { sensorCancelled }.use { sensor ->
                    sensor.open()
                    capture(sensor, exposing)
                })
            } catch (error: Exception) { Result.failure(error) } catch (error: OutOfMemoryError) { Result.failure(error) }
            memoryPermit.release(); if (!sensorCancelled) noted(if (maker != null) "MAKER_MODE" else "OWN_SESSION", taken.exceptionOrNull())
            main.execute {
                sensorActive = false
                if (taken.isFailure) {
                    if (merging) PhotoWorkers.burst.release()
                    if (disposed) return@execute
                    // A size that this phone advertises but refuses is not offered again in this session.
                    if (refusal != null && foreground && !sensorCancelled) { refused += id to refusal
                        capturePreferences.edit { putInt(RESOLUTION + id, 0); if (refusal.unproven) putStringSet(WITHDRAWN + com.precisioncam.app.BuildConfig.VERSION_CODE + "_" + id, withdrawn(id) + name(refusal)) }
                        ui = ui.copy(largest = null) }
                    ui = ui.copy(sensor = null, captureInFlight = false)
                    maybeOpen()
                    if (foreground && !sensorCancelled) ordinaryInstead(instead)
                    return@execute
                }
                if (!disposed) {
                    ui = ui.copy(sensor = ui.sensor?.copy(stage = SensorStage.SAVING), captureInFlight = false, processing = if (merging) BurstProgress(work.frames, work.megapixels) else ui.processing, ioBusy = !merging)
                    maybeOpen()
                }
                Processing.hold(app)
                (if (merging) PhotoWorkers.improve else mediaExecutor).execute {
                    val result = try { store(taken.getOrThrow(), mirrored) } catch (error: Exception) { noted("STORE", error); null } catch (error: OutOfMemoryError) { noted("STORE", error); null } finally { if (merging) PhotoWorkers.burst.release() }
                    main.execute {
                        // The queue takes the photo even when the app has been closed meanwhile.
                        val published = published(result); if (published != null && finish != null) improvePhoto(published, automatic = true, finish.copy(enlarged = enlarged))
                        Processing.release(app); if (disposed) return@execute
                        ui = if (merging) ui.copy(processing = null) else ui.copy(ioBusy = false)
                        applyOutcome(null, result ?: PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)), false)
                        if (!merging) shootQueued()
                    }
                    refreshInventory()
                }
            }
        }
        return true
    }
    /** The moment must not be lost because an optional route failed: take the ordinary photo as soon as the viewfinder is back. */
    private fun ordinaryInstead(finish: Finish?) {
        scope.launch {
            repeat(100) {
                if (!foreground || disposed) return@launch
                if (photoAllowed()) {
                    // In the high-resolution scene the next size is the better answer than the ordinary photo.
                    if (if (ui.scene == CameraMode.HIGH_RESOLUTION) shoot() else takePhoto(finish)) ui = ui.copy(notice = CameraNotice.SENSOR_FALLBACK)
                    return@launch
                }
                delay(100)
            }
        }
    }
    private fun sensorPhoto(option: ResolutionOption): Boolean { val ratio = ui.cut; return withSensor(SensorWork(SensorStage.PREPARING, ui.kept(option.size), 1, null), option, ui.zoom,
        developed(if (ui.scene == CameraMode.PRO_PHOTO) PhotoLook.PRO else PhotoLook.FULL_SENSOR),
        capture = { sensor, exposing ->
            val file = java.io.File.createTempFile("sensor", ".jpg", app.cacheDir)
            try { sensor.photo(option, file, exposing) } catch (error: Throwable) { file.delete(); throw error }
        }, store = { photo, mirrored -> try { repository.saveFile(photo.file, photo.receipt, photo.rotation, mirrored, "sensor", ratio) } finally { photo.file.delete() } }) }
    /** The sensor's own data for a raw developer, and the photo of the same moment for everyone else. */
    private fun sensorRaw(): Boolean { val ratio = ui.cut; val option = ResolutionOption(ui.photoDimensions ?: return false, SensorRoute.STANDARD)
        // A refusal says nothing about this size without the sensor's data, so it is not remembered against it.
        return withSensor(SensorWork(SensorStage.PREPARING, option.megapixels, 1, null), null, ui.zoom, developed(),
            capture = { sensor, exposing ->
                val file = java.io.File.createTempFile("sensor", ".jpg", app.cacheDir); val negative = java.io.File.createTempFile("negative", ".dng", app.cacheDir)
                try { sensor.raw(option, file, negative, exposing) } catch (error: Throwable) { file.delete(); negative.delete(); throw error }
            }, store = { taken, mirrored -> try {
                if (android.os.Build.VERSION.SDK_INT >= 29) runCatching { NegativeStore.publish(app, taken.negative) }.onFailure { main.execute { ui = ui.copy(notice = CameraNotice.SAVE_FAILED) } }
                repository.saveFile(taken.photo.file, taken.photo.receipt, taken.photo.rotation, mirrored, "raw", ratio)
            } finally { taken.photo.file.delete(); taken.negative.delete() } }) }
    fun setMaker(mode: CameraMode, on: Boolean) { val next = if (on) ui.makers + mode else ui.makers - mode; capturePreferences.edit { putStringSet(MAKER_MODES, next.map { it.name }.toSet()) }; ui = ui.copy(makers = next) }
    /** The maker's own mode takes this photo, where it was chosen and exists. Nothing is improved afterwards: the maker has finished it. */
    private fun makerPhoto(mode: CameraMode, wanted: Boolean = mode in ui.makers): Boolean {
        val token = state.generation ?: return false; val size = ui.photoDimensions ?: return false
        if (!wanted) return false; val selector = extensionDiscovery.selectorFor(MAKERS[mode] ?: return false, token) ?: return false; val from = provider ?: return false; val surface = view ?: return false
        val ratio = ui.cut; val rotation = turned(); val zoom = ui.zoom
        return withSensor(SensorWork(SensorStage.PREPARING, ui.kept(size), 1, null), null, zoom, null, maker = { exposing ->
            val file = java.io.File.createTempFile("sensor", ".jpg", app.cacheDir)
            try { MakerCapture(from, selector, surface, rotation, zoom) { sensorCancelled }.photo(file, exposing) } catch (error: Throwable) { file.delete(); throw error }
        }, capture = { _, _ -> error("Not used") }, store = { photo, mirrored -> try { repository.saveFile(photo.file, photo.receipt, photo.rotation, mirrored, "maker", ratio) } finally { photo.file.delete() } })
    }
    /** Takes the scene twice, once in each way, and from then on uses the way that did better. Both photos stay in the gallery. */
    fun compareMakers(mode: CameraMode) {
        if (ui.comparison?.running == true || ui.shownMode != mode || mode !in ui.makersOffered || !photoAllowed()) return
        ui = ui.copy(comparison = Comparison(mode, true))
        scope.launch {
            suspend fun taken(start: () -> Boolean): Uri? {
                val before = ui.lastPublished
                if (withTimeoutOrNull(15_000) { while (!photoAllowed() || !start()) delay(100); true } != true) return null
                withTimeoutOrNull(120_000) { while (ui.captureInFlight || ui.sensor != null || ui.ioBusy || ui.processing != null || state.photo.busy || ui.improvement.active != null || ui.improvement.waiting > 0 || ui.lastPublished == before) delay(150) }
                return ui.lastPublished?.takeIf { it != before }
            }
            val chosen = ui.makers; val winner = try {
                ui = ui.copy(makers = chosen - mode); val own = taken { expose() }; val theirs = if (own == null) null else taken { makerPhoto(mode, wanted = true) }
                if (own == null || theirs == null) null else withContext(mediaExecutor.asCoroutineDispatcher()) { runCatching { ShotJudge.reading(app, theirs).score > ShotJudge.reading(app, own).score }.onFailure { noted("COMPARE", it) }.getOrNull() }
            } finally { ui = ui.copy(makers = chosen) }
            if (winner != null) setMaker(mode, winner)
            ui = ui.copy(comparison = Comparison(mode, false, winner))
        }
    }
    @Volatile private var seriesHeld = false
    /** Photos one after the other for as long as the shutter is held. All of them are kept, and the best one is improved. */
    fun startSeries(): Boolean {
        val token = state.generation ?: return false; val capture = imageCapture ?: return false
        if (ui.scene != CameraMode.PHOTO || ui.selfTimer != SelfTimer.OFF || ui.activeResolution != null || !photoAllowed() || zoomController.hasWork() || !usable(token) || !memoryPermit.tryAcquire()) return false
        val started = SystemClock.elapsedRealtime(); val mirrored = ui.capabilities?.facing == Facing.FRONT && ui.mirrorSelfies; val ratio = ui.cut; val finish = developed()
        seriesHeld = true; ui = ui.copy(captureInFlight = true, series = true, exposures = Exposures(0, MOST_SERIES))
        scope.launch {
            val files = List(MOST_SERIES) { java.io.File.createTempFile("series", ".jpg", app.cacheDir) }; var stills = emptyList<Still>(); val flash = capture.flashMode
            try { capture.flashMode = ImageCapture.FLASH_MODE_OFF; stills = exposures(capture, token, files, started, Long.MAX_VALUE / 2, { seriesHeld }) { done -> ui = ui.copy(exposures = ui.exposures?.copy(done = done)) } }
            finally { seriesHeld = false; capture.flashMode = flash; memoryPermit.release(); ui = ui.copy(captureInFlight = false, series = false, exposures = null) }
            files.filterNot { file -> stills.any { it.file == file } }.forEach { it.delete() }
            if (stills.isEmpty()) { ordinaryInstead(finish); return@launch }
            ui = ui.copy(ioBusy = true); Processing.hold(app)
            mediaExecutor.execute {
                val kept = mutableListOf<Pair<Uri, BestShot.Shot>>(); var last: PhotoWriteResult? = null
                for (still in stills) try {
                    last = repository.save(still.file.readBytes(), still.rotation, mirrored = mirrored, tag = "series", ratio = ratio)
                    published(last)?.let { uri -> kept += uri to runCatching { ShotJudge.shot(still.file, still.rotation) }.getOrElse { noted("SERIES", it); BestShot.Shot(0.0) } }
                } catch (error: Exception) { noted("SERIES", error) } catch (error: OutOfMemoryError) { noted("SERIES", error) } finally { still.file.delete() }
                val best = if (kept.isEmpty()) -1 else BestShot.pick(kept.map { it.second })
                main.execute {
                    if (best >= 0 && finish != null) improvePhoto(kept[best].first, automatic = true, finish)
                    Processing.release(app); if (disposed) return@execute
                    ui = ui.copy(ioBusy = false); applyOutcome(null, last ?: PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)), false)
                    if (best >= 0) ui = ui.copy(lastSeries = Series(kept.map { it.first }, best), notice = if (kept.size > 1) CameraNotice.SERIES else ui.notice)
                    if (best >= 0 && ui.capabilities?.facing == Facing.FRONT) kept.forEach { selfie(it.first) }
                }
                refreshInventory()
            }
        }
        return true
    }
    fun endSeries() { seriesHeld = false }
    /** Measures what this phone does with the app: the viewfinder, the shutter and the engine. No picture of it is kept. */
    fun testPhone() {
        if (ui.phoneTest?.running == true) return
        ui = ui.copy(phoneTest = PhoneTest(PhoneTest.Step.VIEWFINDER))
        scope.launch {
            try {
                check(withTimeoutOrNull(12_000) { while (!photoAllowed()) delay(100); true } == true) { "No viewfinder" }
                val token = checkNotNull(state.generation); responsiveness.start(token); delay(3_500)
                val gaps = responsiveness.snapshot()?.previewResultGaps; ui = ui.copy(phoneTest = ui.phoneTest?.copy(step = PhoneTest.Step.SHUTTER, flow = gaps?.medianNanos?.let { 1e9 / it }, longestGap = gaps?.maxNanos?.let { it / 1e6 }))
                val times = mutableListOf<Long>(); val capture = imageCapture
                if (capture != null && usable(token) && photoAllowed() && memoryPermit.tryAcquire()) {
                    val files = List(3) { java.io.File.createTempFile("still", ".jpg", app.cacheDir) }; val flash = capture.flashMode; ui = ui.copy(captureInFlight = true)
                    try { capture.flashMode = ImageCapture.FLASH_MODE_OFF; val from = SystemClock.elapsedRealtime(); exposures(capture, token, files, from) { times += SystemClock.elapsedRealtime() - from } }
                    finally { capture.flashMode = flash; memoryPermit.release(); files.forEach { it.delete() }; ui = ui.copy(captureInFlight = false) }
                }
                ui = ui.copy(phoneTest = ui.phoneTest?.copy(step = PhoneTest.Step.ENGINE, shutter = times.firstOrNull(), shutterNext = if (times.size < 2) null else (times.last() - times.first()) / (times.size - 1)))
                val engine = withContext(mediaExecutor.asCoroutineDispatcher()) { measureEngine(); (capturePreferences.getFloat(ENGINE_SPEED, 200f) * 12_000_000.0 * 4 / 1e6).toLong() }
                val video = org.json.JSONObject().put("sizes", org.json.JSONArray(ui.recording.eligibleQualities)).put("rates", org.json.JSONArray(ui.recording.rates.map { it.fps }))
                val offered = ui.extensions?.observations?.filterValues { it.availability == ExtensionAvailability.ADVERTISED_BIND_REQUIRED }?.keys.orEmpty(); val done = ui.phoneTest?.copy(engine = engine) ?: return@launch
                val report = withContext(Dispatchers.Default) { PhoneTest.report(app, done, offered, video) }
                ui = ui.copy(phoneTest = done.copy(step = PhoneTest.Step.DONE, report = report, started = startWhereMeasured(done)))
            } catch (error: Exception) { noted("PHONE_TEST", error); ui = ui.copy(phoneTest = ui.phoneTest?.copy(step = PhoneTest.Step.FAILED)); if (error is CancellationException) throw error }
        }
    }
    /** Whoever has not chosen yet starts from now on with what this phone has shown that it can do. */
    private fun startWhereMeasured(test: PhoneTest): Pair<PhotoProfile, FrameRate> {
        val sixty = boundCamera?.cameraInfo?.supportedFrameRateRanges.orEmpty().any { it.upper == 60 }
        val measures = PhoneMeasures(test.flow, test.shutterNext, test.engine, sixty); val profile = PhoneLimits.profile(measures); val rate = PhoneLimits.rate(measures)
        capturePreferences.edit { test.engine?.let { putInt(MEASURED_ENGINE, it.toInt()) } }; ui = ui.copy(workMillis = test.engine?.toInt())
        if (!capturePreferences.contains(PROFILE)) ui = ui.copy(profile = profile)
        capturePreferences.edit { putString(START_PROFILE, profile.name) }; video.startWith(rate)
        return ui.profile to video.ui.rate
    }
    fun closePhoneTest() { if (ui.phoneTest?.running != true) ui = ui.copy(phoneTest = null) }
    private var liveWaiting = 0
    /** Cameras whose viewfinder session did not deliver the photos that a burst needs. */ private val notLive = mutableSetOf<String>()
    /** What a burst through the viewfinder's session makes: the chosen computed size, or a cleaner photo of the ordinary one. */
    private fun liveOption(): ResolutionOption? {
        val ordinary = ui.photoDimensions ?: return null; val chosen = ui.activeResolution
        if (chosen == null) return ResolutionOption(ordinary, SensorRoute.STANDARD, stills = true).takeIf { (ui.profile == PhotoProfile.MAXIMUM_QUALITY || ui.profile == PhotoProfile.PRECISION_ADAPTIVE && adaptive() > 1) && ownZoom() == 1f && ordinary.pixels <= JpegCapturePolicy.MAX_PIXELS }
        if (chosen.route != SensorRoute.MERGED || ordinary.pixels * 10 < chosen.source.pixels * 9) return null
        val shape = chosen.size.width.toDouble() / chosen.size.height / (ordinary.width.toDouble() / ordinary.height)
        return if (shape in 0.99..1.01) chosen.copy(source = ordinary, stills = true) else null
    }
    private fun live(work: BurstWork): Boolean { val source = work.option?.source ?: return false; val id = ui.selected ?: return false
        return imageCapture != null && id !in notLive && source == ui.photoDimensions && (work.option.camera == null || work.option.camera == id) && work.interest == 1f && ui.torchOn.not() }
    private class Still(val file: java.io.File, val rotation: Int, val timestamp: Long, val width: Int, val height: Int, val atMillis: Long)
    /** Takes up to files.size photos; two are always under way, so that the sensor does not wait for the file of the one before. */
    private suspend fun exposures(capture: ImageCapture, token: SessionGeneration, files: List<java.io.File>, started: Long, limit: Long = STILLS_MILLIS, more: () -> Boolean = { true }, shown: (Int) -> Unit = {}): List<Still> {
        val answers = Channel<Result<Still>>(Channel.UNLIMITED); val taken = mutableListOf<Still>(); var asked = 0; var ended = 0; var failed = false
        fun ask() {
            val file = files[asked++]
            runCatching { capture.takePicture(captureExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) { answers.trySend(runCatching { image.use {
                    check(jpeg(it.format)); val buffer = it.planes[0].buffer.duplicate()
                    java.io.FileOutputStream(file).channel.use { channel -> while (buffer.hasRemaining()) channel.write(buffer) }
                    Still(file, it.imageInfo.rotationDegrees, it.imageInfo.timestamp, it.width, it.height, SystemClock.elapsedRealtime() - started)
                } }) }
                override fun onError(exception: ImageCaptureException) { answers.trySend(Result.failure(exception)) }
            }) }.onFailure { answers.trySend(Result.failure(it)) }
        }
        ask(); if (files.size > 1) ask()
        while (ended < asked) {
            val answer = withTimeoutOrNull(12_000) { answers.receive() } ?: break
            ended++; answer.onSuccess { taken += it; shown(taken.size) }.onFailure { failed = true }
            val enough = SystemClock.elapsedRealtime() - started > limit && asked >= LEAST_STILLS
            if (asked < files.size && !failed && !enough && more() && usable(token)) ask()
        }
        return taken.sortedBy { it.timestamp }
    }
    private fun described(token: SessionGeneration, still: Still) = frames.exact(token, still.timestamp).let { SensorMetadata(it?.exposureNanos, it?.iso, null, null, System.currentTimeMillis()) }
    /** One more photo with much less light, which still shows the sky or the street before a window. Null when this phone cannot take one now. */
    private suspend fun darker(capture: ImageCapture, camera: Camera, token: SessionGeneration, file: java.io.File, like: Still, started: Long): Still? {
        if (burnt < BURNT || guide.exposure != null || guide.hurrying || !usable(token)) return null
        suspend fun <T> done(future: ListenableFuture<T>?): Boolean { if (future == null) return false; val end = CompletableDeferred<Boolean>(); future.addListener({ end.complete(runCatching { future.get() }.isSuccess) }, main); return withTimeoutOrNull(900) { end.await() } == true }
        val facts = description?.professional; val range = facts?.manualExposure?.takeIf { facts.aeOff }; val frame = frames.exact(token, like.timestamp) ?: frames.latest(token); val iso = frame?.iso; val nanos = frame?.exposureNanos
        val ready = if (range != null && iso != null && nanos != null) {
            val light = iso.toDouble() * nanos * (frame.boost ?: 100) / 100 * DARKER; val least = (iso * DARKER).toInt().coerceIn(range.minIso, range.maxIso)
            // Less sensitivity first: a much shorter time would show the flicker of lamps as bands.
            val pulse = lamps.shortest(light / DARKER) ?: 0; val time = maxOf(light / least, pulse.toDouble())
            // A lamp allows no shorter time. A photo that would hardly be darker saves nothing.
            if (time * least > light / DARKER * 0.6) return null
            shaded = ShutterGuide.Exposure(least, time.toLong().coerceIn(range.minExposureNanos, range.maxExposureNanos)); done(applyRequest(camera))
        } else {
            val light = ui.capabilities?.controls?.exposureCompensation?.availableFor(token); val step = light?.let { it.step.numerator.toDouble() / it.step.denominator } ?: return null
            val index = Math.round(-2 / step).toInt().coerceAtLeast(light.minIndex); if (index * step > -1.2) return null
            holding = false; applyRequest(camera); done(camera.cameraControl.setExposureCompensationIndex(index))
        }
        try { return if (ready && usable(token)) exposures(capture, token, listOf(file), started).firstOrNull() else null }
        finally { val manual = shaded != null; shaded = null; if (!manual && usable(token)) camera.cameraControl.setExposureCompensationIndex(if (ui.ev != 0) ui.ev else governor.index) }
    }
    /** The photos of one merged picture, taken by the viewfinder's own session with one exposure and one white balance. */
    private fun liveBurst(work: BurstWork): Boolean {
        val token = state.generation ?: return false; val capture = imageCapture ?: return false; val camera = boundCamera ?: return false; val id = ui.selected ?: return false
        if (!photoAllowed() || zoomController.hasWork() || !usable(token) ||
            ui.capabilities == null || !memoryPermit.tryAcquire()) return false
        val started = SystemClock.elapsedRealtime(); val mirrored = ui.capabilities?.facing == Facing.FRONT && ui.mirrorSelfies; val plan = work.plan; val keep = ui.keepOriginals; val ratio = ui.cut
        val megapixels = ui.kept(work.size); val instead = work.then ?: Finish(worn(PhotoLook.AUTOMATIC)); val brief = work.then != null || plan.frames <= ADAPTIVE_STILLS && ui.profile != PhotoProfile.MAXIMUM_QUALITY
        ui = ui.copy(captureInFlight = true, exposures = Exposures(0, plan.frames))
        scope.launch {
            val files = List(plan.frames) { java.io.File.createTempFile("still", ".jpg", app.cacheDir) }; var stills = emptyList<Still>(); val shade = java.io.File.createTempFile("shade", ".jpg", app.cacheDir); var dark: Still? = null
            try {
                sharpen(token); ui = ui.copy(captureInFlight = true)
                val flash = capture.flashMode; holding = true
                try { applyRequest(camera); capture.flashMode = ImageCapture.FLASH_MODE_OFF; if (usable(token)) stills = exposures(capture, token, files, started, if (work.size.pixels > plan.size.pixels) LARGER_MILLIS else if (brief) BRIEF_MILLIS else STILLS_MILLIS) { done -> ui = ui.copy(exposures = ui.exposures?.copy(done = done)) }
                    if (stills.size > 1) dark = darker(capture, camera, token, shade, stills.first(), started) }
                finally { holding = false; capture.flashMode = flash; if (usable(token)) applyRequest(camera) }
            } finally { memoryPermit.release(); ui = ui.copy(captureInFlight = false, exposures = null) }
            files.filterNot { file -> stills.any { it.file == file } }.forEach { it.delete() }; val darkest = dark; if (darkest == null) shade.delete()
            if (stills.isEmpty()) { shade.delete(); notLive += id; ordinaryInstead(instead); return@launch }
            // Another size than promised cannot be merged as planned; the photos themselves are still good.
            if (stills.any { it.width != plan.size.width && it.width and 1.inv() != plan.size.width }) notLive += id
            liveWaiting++; ui = ui.copy(processing = ui.processing ?: BurstProgress(stills.size, megapixels))
            val metadata = described(token, stills.first())
            // The first photo is stored before anything else happens, so that nothing can take the moment away any more.
            val safe = CompletableDeferred<PhotoWriteResult>()
            mediaExecutor.execute {
                val first = try { repository.save(stills.first().file.readBytes(), stills.first().rotation, mirrored = mirrored, tag = "single", ratio = ratio) } catch (_: Exception) { PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)) } catch (_: OutOfMemoryError) { PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)) }
                link(work.moment, published(first)); safe.complete(first); main.execute { if (!disposed) applyOutcome(null, first, false) }
            }
            Processing.hold(app)
            PhotoWorkers.improve.execute {
                val original = runBlocking { safe.await() }
                val result = try {
                    main.execute { ui = ui.copy(processing = BurstProgress(stills.size, megapixels)) }
                    val pictures = stills.mapTo(mutableListOf()) { still -> improver.frame(still.file).also { check(it.width == plan.size.width && it.height == plan.size.height) { "Unexpected photo size" } } }
                    finishBurst(work, SensorBurst(pictures, stills.first().rotation, metadata), mirrored, ratio, original, stills.first().atMillis to stills.maxOf { it.atMillis }, if (darkest == null) null else ({ improver.frame(darkest.file) }))
                } catch (error: Exception) { noted("MERGE", error); null } catch (error: OutOfMemoryError) { noted("MERGE", error); null } finally { stills.forEach { it.file.delete() }; shade.delete() }
                val before = published(original); val after = published(result)
                if (!keep && before != null && after != null && after != before) runCatching { app.contentResolver.delete(before, null, null) }
                main.execute {
                    liveWaiting--; if (result == null && before != null) improvePhoto(before, automatic = true, instead)
                    // The merged picture was only a step on the way, so the finished one takes its place.
                    if (after != null && after != before && work.then != null) { ui = ui.copy(improvement = ui.improvement.copy(failed = null)); photos.add(after, work.then, keep = false) }
                    Processing.release(app); if (disposed) return@execute
                    ui = ui.copy(processing = if (liveWaiting > 0) ui.processing else null)
                    if (result != null) applyOutcome(null, result, false)
                }
                refreshInventory()
            }
            shootQueued()
        }
        return true
    }
    private fun published(result: PhotoWriteResult?): Uri? = (result?.outcome as? CaptureOutcome.Published)?.media?.uri?.value?.toUri()
    /** The next photo while the one before is still being written: a phone writes for longer than it needs to expose. */
    private fun followingPhoto(finish: Finish?): Boolean {
        val token = state.generation ?: return false; val capture = imageCapture ?: return false
        if (!usable(token) || state.preview != PreviewLifecycle.ACTIVE || ui.countdown != null || ui.captureInFlight || !shutterAllowed() || state.video.busy || zoomController.hasWork() || following >= MOST_WAITING) return false
        val started = SystemClock.elapsedRealtime(); val mirrored = ui.capabilities?.facing == Facing.FRONT && ui.mirrorSelfies; val enlarged = if (description?.logical != false) null else ui.zoom; val ratio = ui.cut
        following++; ui = ui.copy(captureInFlight = true)
        scope.launch {
            val file = java.io.File.createTempFile("still", ".jpg", app.cacheDir)
            val still = try { exposures(capture, token, listOf(file), started).firstOrNull() } finally { ui = ui.copy(captureInFlight = false) }
            if (still == null) { file.delete(); following--; ui = ui.copy(notice = CameraNotice.CAMERA_FAILED); return@launch }
            Processing.hold(app)
            mediaExecutor.execute {
                val result = try { repository.save(file.readBytes(), still.rotation, mirrored = mirrored, ratio = ratio) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null } finally { file.delete() }
                main.execute { following--; published(result)?.let { if (finish != null) improvePhoto(it, automatic = true, finish.copy(enlarged = enlarged)) }
                    Processing.release(app); if (disposed) return@execute
                    applyOutcome(null, result ?: PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED)), false) }
                refreshInventory()
            }
            shootQueued()
        }
        return true
    }
    private var following = 0
    private fun sensorStills(work: BurstWork): Boolean {
        if (live(work)) return liveBurst(work)
        val plan = work.plan; val ratio = ui.cut
        return withSensor(SensorWork(SensorStage.PREPARING, ui.kept(work.size), plan.frames, null), work.option, work.zoom, null, work.interest,
            capture = { sensor, exposing ->
                val files = mutableListOf<java.io.File>()
                try { repeat(plan.frames) { files += java.io.File.createTempFile("still", ".jpg", app.cacheDir) }; sensor.stills(checkNotNull(work.option).source, files, exposing) }
                catch (error: Throwable) { files.forEach { it.delete() }; throw error }
            },
            store = { stills, mirrored -> try {
                val frames = stills.files.mapTo(mutableListOf()) { file -> improver.frame(file).also { check(it.width == plan.size.width && it.height == plan.size.height) { "Unexpected photo size" } } }
                finishBurst(work, SensorBurst(frames, stills.rotation, stills.metadata), mirrored, ratio)
            } catch (error: Throwable) {
                // The photos exist, so one of them is kept whatever happens to the rest.
                if (error !is Exception && error !is OutOfMemoryError) throw error
                val file = stills.files.first(); repository.saveFile(file, com.precisioncam.core.media.TransferReceipt.of(file), stills.rotation, mirrored, "sensor", ratio)
            } finally { stills.files.forEach { it.delete() } } })
    }
    private fun sensorBurst(work: BurstWork): Boolean {
        val plan = work.plan; val megapixels = ui.kept(work.size); val ratio = ui.cut
        return withSensor(SensorWork(SensorStage.PREPARING, megapixels, plan.frames, null), work.option, work.zoom, null, work.interest,
            // Buffers are reserved before the first frame, so allocation cannot stretch the burst.
            capture = { sensor, exposing -> sensor.burst(plan.size, MutableList(plan.frames) { YuvFrame.allocate(plan.size.width, plan.size.height) }, exposing) },
            store = { burst, mirrored -> finishBurst(work, burst, mirrored, ratio) })
    }
    /** Pictures of a merged burst. Fields are emptied as soon as they are stored, because each holds many megabytes. */
    private class Merged(var original: YuvFrame?, var picture: PlanarRows?, val report: BurstReport?, val reason: BurstFallback?)
    private fun merge(work: BurstWork, burst: SensorBurst): Merged = BurstFusion(work.plan.threads).use { engine ->
        val whole = work.plan.size; val cropped = work.interest > 1f; var area = work.area
        if (area != null && cropped) {
            // Zoom needs only the middle, so nothing else is held or aligned.
            val left = (area.left - SURROUNDINGS).coerceAtLeast(0); val top = (area.top - SURROUNDINGS).coerceAtLeast(0)
            val right = (area.left + area.width + SURROUNDINGS).coerceAtMost(whole.width); val bottom = (area.top + area.height + SURROUNDINGS).coerceAtMost(whole.height)
            for (index in burst.frames.indices) burst.frames[index] = burst.frames[index].part(left, top, right - left, bottom - top)
            area = area.copy(left = area.left - left, top = area.top - top)
        }
        val outcome = engine.fuse(burst.frames, FinishSettings.NONE, area, onDemand = area != null, cancelled = ::giveWay)
        burst.frames.clear()
        when (outcome) {
            // A zoomed original has to be enlarged too, which is only worth the memory when it is kept.
            is BurstOutcome.Fused -> Merged(if (area == null || !cropped) outcome.anchor else if (ui.keepOriginals) engine.enlarge(outcome.anchor, area) else outcome.output, outcome.rebuilt ?: outcome.output, outcome.report, null)
            is BurstOutcome.UseOriginal -> Merged(if (area != null && cropped) engine.enlarge(outcome.anchor, area) else outcome.anchor, if (area == null) outcome.anchor else engine.enlarged(outcome.anchor, area), null, outcome.reason)
        }
    }
    /** A taken photo is never abandoned, but it waits while a recording needs the processor. */
    private fun giveWay(): Boolean { while (!closed && ui.camera.video.busy) { waited = true; Thread.sleep(200) }; return false }
    /** The last merge stood still for a recording, so its duration says nothing about the engine. */
    @Volatile private var waited = false
    /** [stored] is an untouched photo of the same moment that is already safe. */
    private fun finishBurst(work: BurstWork, burst: SensorBurst, mirrored: Boolean, /** What is kept of the picture; [stored] has that shape already. */ ratio: Double?, stored: PhotoWriteResult? = null, times: Pair<Long, Long>? = null, dark: (() -> YuvFrame)? = null): PhotoWriteResult? {
        val plan = work.plan
        fun shown(value: Float) = main.execute { ui = ui.copy(processing = ui.processing?.copy(progress = value)) }
        waited = false
        val merged = merge(work, burst)
        // Rebuilding is planned for separately, so only plain merging measures the speed.
        merged.report?.takeIf { work.area == null && !waited }?.let { report ->
            val stored = capturePreferences.getFloat(ENGINE_SPEED, 200f).toDouble()
            capturePreferences.edit { putFloat(ENGINE_SPEED, BurstPlanner.learned(stored, report.millis * 1_000_000.0 / (plan.size.pixels * report.frames)).toFloat()) }
        }
        // What burnt out in every photo of the burst comes from the darker one. Without it the picture is only less good.
        if (dark != null) runCatching { val bright = checkNotNull(merged.original); val shade = dark(); HighlightRows.of(checkNotNull(merged.picture), bright, shade)?.let { merged.picture = it } }
        if (ratio != null) {
            // Everything before this needs the whole frames: movement and light are read from all of the picture.
            val picture = checkNotNull(merged.picture); val original = merged.original; val same = picture === original
            merged.picture = PhotoCut.of(picture.width, picture.height, ratio)?.let { CutRows(picture, it) } ?: picture
            // What only has to be stored as it is needs no more of the frame in memory either.
            if (!same && published(stored) != null) merged.original = null
            else if (original != null) merged.original = PhotoCut.of(original.width, original.height, ratio)?.let { original.part(it.left, it.top, it.width, it.height) } ?: original
        }
        shown(0.5f)
        // The untouched photo is safe before the longer finishing starts.
        fun saveOriginal() = repository.save(BurstImages.withMetadata(BurstImages.jpeg(checkNotNull(merged.original)), burst.metadata, app.cacheDir), burst.rotation, mirrored = mirrored, tag = "single")
        var original = if (published(stored) != null) stored else if (ui.keepOriginals) saveOriginal() else null
        if (merged.picture !== merged.original && original != null) merged.original = null
        val look = if (work.then != null) PhotoLook.PLAIN else (if (merged.report == null && work.look == PhotoLook.MERGED) PhotoLook.AUTOMATIC else work.look).styled(work.style)
        // What the burst itself resolves is real detail and no stretched grain. A single frame has none of that.
        val stretched = (work.area?.scale ?: 1f) / if (merged.report == null) 1f else Reconstruction.RESOLVED
        val finished = runCatching { improver.finish(checkNotNull(merged.picture), look, burst.metadata, burst.rotation, mirrored, work.tag, plan.threads, stretched, { shown(0.5f + it / 2) }, ::giveWay) }.getOrNull()
        if (finished == null && original == null) original = saveOriginal()
        val pair = published(finished)?.let { after -> published(original)?.takeIf { stored == null || ui.keepOriginals }?.let { after to it } }
        val summary = BurstSummary(work.size, plan.frames, plan.threads, merged.report, merged.reason, listOfNotNull(published(original), published(finished)), times?.first, times?.second)
        if (pair != null) MediaNotes.of(app).pair(pair.first, pair.second); link(work.moment, published(original)); link(work.moment, published(finished))
        main.execute { ui = ui.copy(burst = summary, improvement = ui.improvement.copy(pairs = ui.improvement.pairs + listOfNotNull(pair))) }
        return finished ?: original
    }

    /** Post-processing of a stored photo, on every usable core and in bounded memory. The camera stays usable. */
    fun improve(uri: Uri) = improvePhoto(uri, automatic = false, Finish())
    /** The gallery's editor. It always writes a new photo. */
    fun edit(uri: Uri, edit: PhotoEdit, /** An earlier version of the same edit, which this one takes the place of. */ instead: Uri? = null) = improvePhoto(uri, automatic = false, Finish(edit.look, "edited", portrait = edit.blur > 0, blur = if (edit.blur > 0) edit.blur else PortraitRows.USUAL, backdrop = edit.backdrop, edit = edit), instead)
    /** A film out of photos, made like every other film while something else goes on. */
    fun film(photos: List<Chosen>, title: String) { if (photos.isNotEmpty()) finishing.add(FinishJob(photos.first().id.toUri(), VideoFinish.FILM, SteadyChoice.OFF, photos = photos, title = title)) }
    fun processingThreads(): Int = BurstPlanner.threads(engineDevice())
    private fun improvePhoto(uri: Uri, automatic: Boolean, finish: Finish, instead: Uri? = null) {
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
    /** Waits, for a moment only, while the lens is still moving, and tries once more where the phone found nothing sharp. */
    private suspend fun sharpen(token: SessionGeneration) {
        fun phase() = frames.newest(token)?.let { FocusPhase.of(it.afMode, it.afState) } ?: FocusPhase.SETTLED
        val tap = ui.capabilities?.controls?.focus?.availableFor(token)?.supportsTapAf == true
        val started = SystemClock.elapsedRealtime(); var swept = !tap || started < touchedUntil // A touched point is the photographer's own choice.
        if (ShutterFocus.step(phase(), 0, swept) == ShutterFocus.Step.SHOOT) return
        ui = ui.copy(captureInFlight = true)
        try {
            while (usable(token)) {
                when (ShutterFocus.step(phase(), SystemClock.elapsedRealtime() - started, swept)) {
                    ShutterFocus.Step.SHOOT -> return
                    ShutterFocus.Step.WAIT -> delay(20)
                    ShutterFocus.Step.SWEEP -> {
                        swept = true
                        val camera = boundCamera ?: return; val view = view ?: return
                        val point = view.meteringPointFactory.createPoint(view.width / 2f, view.height / 2f)
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF).setAutoCancelDuration(TOUCH_SECONDS, TimeUnit.SECONDS).build()
                        if (!camera.cameraInfo.isFocusMeteringSupported(action)) return
                        val done = CompletableDeferred<Unit>()
                        camera.cameraControl.startFocusAndMetering(action).addListener({ done.complete(Unit) }, main)
                        withTimeoutOrNull(ShutterFocus.SWEEP_MILLIS) { done.await() }
                        return
                    }
                }
            }
        } finally { ui = ui.copy(captureInFlight = false) }
    }
    /** A press during storage is not lost: the photo is taken as soon as the camera is free. */
    private fun shootQueued() {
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
    private fun noted(place: String, error: Throwable?) { if (error !is kotlin.coroutines.cancellation.CancellationException && error != null) Trail.note(place, error) }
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
            is CaptureOutcome.Published -> { if (id != null) link(momentOf?.takeIf { it.first == id }?.second, outcome.media.uri.value.toUri()); if (!exported) selfie(outcome.media.uri.value.toUri()); if (id != null) send(CameraEvent.MediaPublished(id, outcome.media)); ui = ui.copy(lastPublished = outcome.media.uri.value.toUri(), served = if (serving && !exported) outcome.media.uri.value.toUri() else null, notice = if (exported) CameraNotice.EXPORTED else CameraNotice.SAVED) }
            is CaptureOutcome.Retained -> { if (id != null) send(CameraEvent.MediaRetained(id, outcome.media)); ui = ui.copy(notice = if (result.failure == CameraError.STORAGE_FULL) CameraNotice.STORAGE_FULL else CameraNotice.RETAINED) }
            is CaptureOutcome.Failed -> { if (id != null) send(CameraEvent.PhotoFailed(id, outcome.error)); ui = ui.copy(notice = if (outcome.error == CameraError.STORAGE_FULL) CameraNotice.STORAGE_FULL else CameraNotice.SAVE_FAILED) }
        }
        if (id != null && captureId.get() == id) { captureId.set(null); complete(result.outcome) }
    }
    private fun selfie(uri: Uri) { if (ui.capabilities?.facing == Facing.FRONT) MediaNotes.of(app).selfie(uri) }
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
    /** Focus and light follow the nearest face, unless the photographer touched a point or set the distance. */
    private fun faces(token: SessionGeneration, boxes: List<SubjectBox>) {
        val camera = boundCamera ?: return
        if (!usable(token) || state.preview != PreviewLifecycle.ACTIVE || state.photo.busy || ui.captureInFlight || SystemClock.elapsedRealtime() < touchedUntil || ui.pro.focusDiopters != null) return
        val change = follower.seen(boxes, SystemClock.elapsedRealtime()) ?: return
        followed = (change as? FaceFollower.Change.Follow)?.face
        applyRequest(camera)
    }
    private fun watching() = !disposed && foreground && state.preview == PreviewLifecycle.ACTIVE && !ui.captureInFlight && !state.photo.busy && !ui.controlsBusy && ui.countdown == null && !sweeping && !state.thermalBlocked && !zoomController.hasWork() &&
        SystemClock.elapsedRealtime() >= touchedUntil && ui.shownMode !in UNWATCHED
    fun selectAperture(value: Float) { if (value !in PortraitRows.APERTURES) return; capturePreferences.edit { putFloat(APERTURE, value) }; ui = ui.copy(aperture = value) }
    /** The phone decides about the exposure again. */
    private fun thaw() {
        val hurried = guide.hurrying; if (guide.exposure == null && !hurried) return
        guide.reset(); ui = ui.copy(freezing = null); val camera = boundCamera ?: return
        if (state.preview == PreviewLifecycle.ACTIVE) { applyRequest(camera); if (hurried && ui.ev == 0) camera.cameraControl.setExposureCompensationIndex(governor.index) }
    }
    /** How fast things move, and how bright the picture is. */
    private fun moved(speed: SceneSpeed?, level: Int) {
        val token = state.generation ?: return; val camera = boundCamera ?: return
        if (!usable(token) || !watching()) return
        if (state.mode != CameraMode.PHOTO || ui.shownMode !in FROZEN || ui.flash == FlashSetting.ON && !ui.screenFlash || ui.torchOn || ui.ev != 0) { thaw(); return }
        val now = SystemClock.elapsedRealtime(); val facts = description?.professional; val frame = frames.latest(token); val range = facts?.manualExposure?.takeIf { facts.aeOff }
        // An exposure that this app asked for itself says nothing about what the phone would choose.
        val own = frame?.takeIf { (it.aeState ?: 0) != 0 }?.let { of -> of.iso?.let { iso -> of.exposureNanos?.let { ShutterGuide.Exposure(iso * (of.boost ?: 100) / 100, it) } } }
        lamps.seen(frames.newest(token)?.lamp)
        if (range != null) { if (guide.next(speed, own, level, range, now)) { ui = ui.copy(freezing = guide.exposure?.nanos); applyRequest(camera) } }
        else if (guide.hurry(speed, frame?.exposureNanos, now, own?.light)) {
            ui = ui.copy(freezing = if (guide.hurrying) 0L else null); applyRequest(camera)
            // A picture that is asked to be darker is exposed for a shorter time; the finishing opens it again.
            val light = ui.capabilities?.controls?.exposureCompensation?.availableFor(token) ?: return
            camera.cameraControl.setExposureCompensationIndex(if (guide.hurrying) Math.round(-1.0 * light.step.denominator / light.step.numerator).toInt().coerceAtLeast(light.minIndex) else governor.index)
        }
    }
    /** What was learned about a camera holds for this version of the app; the next one tries everything again. */
    private fun paceKey(id: String) = "pace_${com.precisioncam.app.BuildConfig.VERSION_CODE}_${state.mode.name}_$id"
    /** Once a second: does the viewfinder flow? If it does not, the app gives something up for it, by itself and on any phone. */
    private fun keepPace() {
        val token = state.generation ?: return; val camera = boundCamera ?: return; val id = ui.selected ?: return
        if (!usable(token) || state.preview != PreviewLifecycle.ACTIVE) return
        handler.postDelayed(paceTick, 1_000)
        val (screen, sensor) = responsiveness.lately(); val now = SystemClock.elapsedRealtime()
        val ordinary = !ui.captureInFlight && !state.photo.busy && !ui.ioBusy && !ui.controlsBusy && ui.processing == null && ui.improvement.active == null && ui.finishing.active == null && !state.video.busy && !zoomController.hasWork() &&
            !sensorActive && !sweeping && !holding && ui.pro.iso == null && ui.thermal in setOf(ThermalState.NOMINAL, ThermalState.LIGHT, ThermalState.UNKNOWN) && ui.shownMode !in setOf(CameraMode.SLOW_MOTION, CameraMode.TIME_LAPSE)
        if (!ordinary) { paceFrom = now + PACE_SETTLES; pace.restart(); return }
        if (now < paceFrom) return
        val frame = frames.latest(token); val reading = PaceReading(sensor.medianNanos, sensor.p95Nanos, frame?.exposureNanos, frame?.iso, description?.professional?.manualExposure?.maxIso, screen.p95Nanos)
        if (pace.darkened(reading)) { applyRequest(camera); return }
        when (val relief = pace.next(reading)) {
            null, PaceRelief.PLAIN_SCREEN -> Unit
            PaceRelief.QUICK_LIGHT -> applyRequest(camera)
            PaceRelief.LIGHT_SESSION, PaceRelief.SMALL_SESSION -> {
                // The picture of an emulator is slow whatever it is asked for.
                if (android.os.Build.HARDWARE in setOf("ranchu", "goldfish")) return
                capturePreferences.edit { putInt(paceKey(id), if (relief == PaceRelief.LIGHT_SESSION) 1 else 2) }
                // Whoever has set something keeps it; the lighter session then comes with the next opening.
                if (ui.zoom in 0.95f..1.05f && ui.ev == 0 && ui.flash == FlashSetting.OFF && !ui.torchOn && ui.countdown == null && now >= touchedUntil && !ui.focusHeld &&
                    send(CameraEvent.SessionInvalidated(InvalidationReason.CONFIGURATION_CHANGED))) maybeOpen()
            }
        }
    }
    /** What the viewfinder shows now. [head] is the middle of a face as shares of the picture. */
    private fun scene(reading: SceneReading, head: FloatArray?) {
        val token = state.generation ?: return; val camera = boundCamera ?: return
        if (!usable(token) || !watching()) return
        val now = SystemClock.elapsedRealtime(); val controls = ui.capabilities?.controls
        val light = controls?.exposureCompensation?.availableFor(token); burnt = reading.clipped
        if (light != null && guide.exposure == null && !guide.hurrying && ui.ev == 0 && ui.pro.iso == null && !ui.torchOn) {
            val reach = LightGovernor.Reach(light.minIndex, light.maxIndex, light.step.numerator.toDouble() / light.step.denominator,
                if (state.mode == CameraMode.VIDEO) LightGovernor.VIDEO else LightGovernor.PHOTO, if (state.mode == CameraMode.VIDEO) LightGovernor.TARGET else LightGovernor.PHOTO_TARGET).let { if (state.video.busy) it.copy(pace = LightGovernor.RECORDING_PACE) else it }
            if (governor.next(reading, reach, now)) camera.cameraControl.setExposureCompensationIndex(governor.index)
        }
        if (controls?.focus?.availableFor(token)?.supportsTapAf == true && ui.pro.focusDiopters == null) {
            val frame = frames.newest(token); val phase = frame?.let { FocusPhase.of(it.afMode, it.afState) } ?: FocusPhase.SETTLED; val person = head != null || followed != null
            if (state.mode == CameraMode.PHOTO && ui.shownMode in EVENED) {
                val wider = wideScene.next(reading, person, now); val further = distant.next(reading, phase, frame?.focusDistanceDiopters, hyperfocal, person, now)
                if (wider || further) { ui = ui.copy(wide = wideScene.wide || distant.diopters != null); applyRequest(camera); if (further) focusWatch.reset() else if (wideScene.wide && distant.diopters == null) search(camera, null) }
            }
            if (distant.diopters == null && focusWatch.next(reading, phase, state.video.busy, now)) search(camera, head)
        }
    }
    /** One new search of the lens, on the face if there is one. The phone goes on by itself afterwards. */
    private fun search(camera: Camera, head: FloatArray?) {
        val view = view ?: return; val size = surfaceSize ?: return
        if (view.width == 0 || view.height == 0) return
        val sideways = rotation().let { it == Surface.ROTATION_90 || it == Surface.ROTATION_270 }
        val long = maxOf(size.width, size.height).toFloat(); val short = minOf(size.width, size.height).toFloat(); val wide = if (sideways) long else short; val high = if (sideways) short else long
        val fit = maxOf(view.width / wide, view.height / high)
        // Only an upright phone shows the texture as it lies; otherwise the centre has to do.
        val u = if (head != null && rotation() == Surface.ROTATION_0) head[0] else 0.5f; val v = if (head != null && rotation() == Surface.ROTATION_0) head[1] else 0.5f
        val point = view.meteringPointFactory.createPoint(view.width / 2f + (u - 0.5f) * wide * fit, view.height / 2f + (v - 0.5f) * high * fit, if (wideScene.wide && head == null) 0.8f else MeteringPointFactory.getDefaultPointSize())
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF).setAutoCancelDuration(2, TimeUnit.SECONDS).build()
        if (camera.cameraInfo.isFocusMeteringSupported(action)) camera.cameraControl.startFocusAndMetering(action)
    }
    /** The viewfinder shows what the photo will be, because both use the same request. */
    private fun applyRequest(camera: Camera): ListenableFuture<Void?>? {
        val facts = description?.professional ?: return null
        val wanted = ui.pro; val iso = wanted.iso
        // A frame cannot be exposed for longer than it lasts, or the video would stutter.
        val exposure = wanted.exposureNanos?.let { if (state.mode == CameraMode.VIDEO) it.coerceAtMost(1_000_000_000L / (ui.recording.stream?.rate?.upper ?: 30)) else it }; val range = facts.manualExposure
        val options = CaptureRequestOptions.Builder().apply {
            if (iso != null && exposure != null && range != null && facts.aeOff) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso.coerceIn(range.minIso, range.maxIso))
                setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, exposure.coerceIn(range.minExposureNanos, range.maxExposureNanos))
            }
            val short = shaded ?: guide.exposure
            if ((iso == null || exposure == null) && short != null && range != null && facts.aeOff) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, short.iso.coerceIn(range.minIso, range.maxIso))
                setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, short.nanos.coerceIn(range.minExposureNanos, range.maxExposureNanos))
            } else if (guide.hurrying) {
                // Without a say in the exposure itself: the mode for sports where the phone has one, and never fewer than its even frames per second.
                val info = Camera2CameraInfo.from(camera.cameraInfo)
                // The mode for sports forgets the lamps on some phones, so it is kept for daylight.
                val scenes = if (lamps.shortest(measuredExposure()?.let { (iso, nanos) -> iso.toDouble() * nanos }) != null) intArrayOf() else info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES) ?: intArrayOf()
                listOf(CameraMetadata.CONTROL_SCENE_MODE_SPORTS, CameraMetadata.CONTROL_SCENE_MODE_ACTION).firstOrNull { it in scenes }?.let { setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE); setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, it) }
                info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.filter { it.lower == it.upper && it.upper in 24..30 }?.maxByOrNull { it.upper }?.let { setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
            }
            if (!guide.hurrying && PaceRelief.QUICK_LIGHT in pace.given && state.mode == CameraMode.PHOTO && ui.shownMode != CameraMode.NIGHT) Camera2CameraInfo.from(camera.cameraInfo).getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                ?.filter { it.upper in 24..30 && it.lower >= 20 }?.minWithOrNull(compareBy<android.util.Range<Int>> { it.lower }.thenByDescending { it.upper })?.let { setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
            if (sweeping || holding) {
                if (facts.aeLock) setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
                if (facts.awbLock) setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true)
            }
            if (wanted.focusDiopters != null && facts.afOff) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, wanted.focusDiopters.coerceIn(0f, facts.maximumFocusDiopters?.toFloat() ?: 0f))
            }
            val far = distant.diopters
            if (wanted.focusDiopters == null && far != null && facts.afOff) {
                setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, far.coerceIn(0f, facts.maximumFocusDiopters?.toFloat() ?: 0f))
            } else if (wanted.focusDiopters == null && wideScene.wide && followed == null) runCatching {
                val info = Camera2CameraInfo.from(camera.cameraInfo); val whole = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                // The phone measures its focus over nearly everything instead of the spot in the middle.
                if (whole != null && (info.getCameraCharacteristic(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0) > 0) { val x = whole.width() / 12; val y = whole.height() / 12
                    setCaptureRequestOption(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(MeteringRectangle(x, y, whole.width() - 2 * x, whole.height() - 2 * y, MeteringRectangle.METERING_WEIGHT_MAX - 1))) }
            }
            followed?.let { face ->
                val region = arrayOf(MeteringRectangle(face.left.coerceAtLeast(0), face.top.coerceAtLeast(0), face.width, face.height, MeteringRectangle.METERING_WEIGHT_MAX - 1))
                fun most(key: CameraCharacteristics.Key<Int>) = runCatching { Camera2CameraInfo.from(camera.cameraInfo).getCameraCharacteristic(key) }.getOrNull() ?: 0
                if (wanted.focusDiopters == null && most(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) > 0) setCaptureRequestOption(CaptureRequest.CONTROL_AF_REGIONS, region)
                if (wanted.iso == null && most(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) > 0) setCaptureRequestOption(CaptureRequest.CONTROL_AE_REGIONS, region)
            }
            whiteBalanceMode(wanted.whiteBalance)?.takeIf { wanted.whiteBalance in facts.whiteBalancePresets }?.let { setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, it) }
        }.build()
        return runCatching { Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(options) }.getOrNull()
    }
    private fun whiteBalanceMode(value: WhiteBalancePreset): Int? = when (value) {
        WhiteBalancePreset.INCANDESCENT -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT; WhiteBalancePreset.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
        WhiteBalancePreset.WARM_FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_WARM_FLUORESCENT; WhiteBalancePreset.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
        WhiteBalancePreset.CLOUDY_DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT; WhiteBalancePreset.TWILIGHT -> CaptureRequest.CONTROL_AWB_MODE_TWILIGHT
        WhiteBalancePreset.SHADE -> CaptureRequest.CONTROL_AWB_MODE_SHADE; WhiteBalancePreset.OFF, WhiteBalancePreset.AUTO -> null
    }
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
    private fun shutterAllowed() = !ui.controlsBusy || ui.settling
    private fun photoAllowed() = shutterAllowed() && ui.countdown == null && foreground && granted() && !state.thermalBlocked && state.preview == PreviewLifecycle.ACTIVE && !state.photo.busy && !ui.ioBusy && !ui.captureInFlight &&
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
    private fun rotation() = view?.display?.rotation ?: Surface.ROTATION_0
    /** Which way up the next photo or video is. A screen that has turned itself already says so; one that stays upright leaves it to the sensor. */
    private fun turned() = rotation().let { if (it == Surface.ROTATION_0) held else it }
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
