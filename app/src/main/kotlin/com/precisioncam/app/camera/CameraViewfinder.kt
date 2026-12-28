@file:androidx.annotation.OptIn(markerClass = [androidx.camera.camera2.interop.ExperimentalCamera2Interop::class])

package com.precisioncam.app.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import android.os.SystemClock
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.MeteringPointFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.common.util.concurrent.ListenableFuture
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.processing.*
import com.precisioncam.core.video.*
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

/*
 * What the running viewfinder reacts to: faces, movement, light, distance and the speed at which it can be shown.
 * Everything here runs on the main thread unless it says otherwise.
 */

/** Focus and light follow the nearest face, unless the photographer touched a point or set the distance. */
internal fun CameraCoordinator.faces(token: SessionGeneration, boxes: List<SubjectBox>) {
    val camera = boundCamera ?: return
    if (!usable(token) || state.preview != PreviewLifecycle.ACTIVE || state.photo.busy || ui.captureInFlight || SystemClock.elapsedRealtime() < touchedUntil || ui.pro.focusDiopters != null) return
    val change = follower.seen(boxes, SystemClock.elapsedRealtime()) ?: return
    followed = (change as? FaceFollower.Change.Follow)?.face
    applyRequest(camera)
}

internal fun CameraCoordinator.watching() = !disposed && foreground && state.preview == PreviewLifecycle.ACTIVE && !ui.captureInFlight && !state.photo.busy && !ui.controlsBusy && ui.countdown == null && !sweeping && !state.thermalBlocked && !zoomController.hasWork() &&
    SystemClock.elapsedRealtime() >= touchedUntil && ui.shownMode !in UNWATCHED

/** The phone decides about the exposure again. */
internal fun CameraCoordinator.thaw() {
    val hurried = guide.hurrying; if (guide.exposure == null && !hurried) return
    guide.reset(); ui = ui.copy(freezing = null); val camera = boundCamera ?: return
    if (state.preview == PreviewLifecycle.ACTIVE) { applyRequest(camera); if (hurried && ui.ev == 0) camera.cameraControl.setExposureCompensationIndex(governor.index) }
}

/** How fast things move, and how bright the picture is. */
internal fun CameraCoordinator.moved(speed: SceneSpeed?, level: Int) {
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
internal fun CameraCoordinator.paceKey(id: String) = "pace_${com.precisioncam.app.BuildConfig.VERSION_CODE}_${state.mode.name}_$id"

/** Once a second: does the viewfinder flow? If it does not, the app gives something up for it, by itself and on any phone. */
internal fun CameraCoordinator.keepPace() {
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
internal fun CameraCoordinator.scene(reading: SceneReading, head: FloatArray?) {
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
internal fun CameraCoordinator.search(camera: Camera, head: FloatArray?) {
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
internal fun CameraCoordinator.applyRequest(camera: Camera): ListenableFuture<Void?>? {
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

internal fun CameraCoordinator.whiteBalanceMode(value: WhiteBalancePreset): Int? = when (value) {
    WhiteBalancePreset.INCANDESCENT -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT; WhiteBalancePreset.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
    WhiteBalancePreset.WARM_FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_WARM_FLUORESCENT; WhiteBalancePreset.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
    WhiteBalancePreset.CLOUDY_DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT; WhiteBalancePreset.TWILIGHT -> CaptureRequest.CONTROL_AWB_MODE_TWILIGHT
    WhiteBalancePreset.SHADE -> CaptureRequest.CONTROL_AWB_MODE_SHADE; WhiteBalancePreset.OFF, WhiteBalancePreset.AUTO -> null
}
