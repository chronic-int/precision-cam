package com.precisioncam.app.camera

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.precisioncam.app.feedback.PhoneTest
import com.precisioncam.app.media.FinishingState
import com.precisioncam.app.media.PhotoEdit
import com.precisioncam.app.media.PhotoImprover
import com.precisioncam.app.media.RetainedPhoto
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.processing.*
import com.precisioncam.core.video.*
import kotlinx.coroutines.*

/** What the maker's modes are called here. */
internal val MAKERS = mapOf(CameraMode.PHOTO to OemExtension.HDR, CameraMode.NIGHT to OemExtension.NIGHT, CameraMode.PORTRAIT to OemExtension.BOKEH)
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
