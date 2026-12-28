@file:androidx.annotation.OptIn(markerClass = [androidx.camera.camera2.interop.ExperimentalCamera2Interop::class])

package com.precisioncam.app.camera

import android.net.Uri
import android.os.SystemClock
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.net.toUri
import com.google.common.util.concurrent.ListenableFuture
import com.precisioncam.app.burst.BurstImages
import com.precisioncam.app.media.NegativeStore
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.PhotoWorkers
import com.precisioncam.app.media.PhotoWriteResult
import com.precisioncam.app.media.Processing
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.processing.*
import com.precisioncam.core.video.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.util.concurrent.TimeUnit

/*
 * How one photo is taken from several exposures, or by the phone maker's own way, and how it is finished afterwards.
 * The coordinator decides that a photo is taken; the routes to it are here.
 * Everything here runs on the main thread unless it says otherwise.
 */

internal fun CameraCoordinator.exposed(): Boolean {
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
internal fun CameraCoordinator.adaptive(): Int { val now = state.generation?.let(frames::latest); return AdaptiveBurst.frames(now?.iso, now?.exposureNanos, burnt > MUCH_BURNT, ui.freezing != null) }

/** One burst: what is taken and what becomes of it. [area] rebuilds a part of the frames at another size, and [zoom] is what the camera itself does. */
internal class BurstWork(/** The merged photo is only the beginning of this. */ val then: Finish? = null, val plan: BurstPlan, val look: PhotoLook, val tag: String, val area: Reconstruction? = null, val zoom: Float, val option: ResolutionOption? = null, /** What the owner wore when the shutter was pressed. */ val style: com.precisioncam.core.processing.PhotoStyle) {
    /** The second around the photo, when it is kept. */ var moment: String? = null
    /** What is kept of each frame. */ val interest: Float get() = area?.let { plan.size.width.toFloat() / it.width } ?: 1f
    val size: PhotoDimensions get() = area?.let { PhotoDimensions(it.outputWidth, it.outputHeight) } ?: plan.size
}

/** Finished photos of the full size, merged at that size or, for a MERGED option, at a larger one. Each may take a second, so they are few. */
internal fun CameraCoordinator.stillWork(option: ResolutionOption, look: PhotoLook = PhotoLook.MERGED, tag: String = if (option.route == SensorRoute.MERGED) "merged" else "burst", most: Int = MOST_STILLS, budget: Long = 12_000, then: Finish? = null): BurstWork? {
    val source = PhotoDimensions(option.source.width and 1.inv(), option.source.height and 1.inv()); val larger = option.route == SensorRoute.MERGED
    val plan = BurstPlanner.plan(engineDevice(), PhotoProfile.MAXIMUM_QUALITY, listOf(source), most = most, budget = budget) ?: return null
    return BurstWork(then, plan, look, tag, if (larger) Reconstruction(0, 0, source.width, source.height, option.size.width, option.size.height) else null, ui.zoom, option, ui.wishes.style).also { it.moment = moment }
}

/** For phones whose uncompressed frames are smaller than their ordinary photo, which would otherwise never merge anything. */
internal fun CameraCoordinator.ordinaryStills(look: PhotoLook, tag: String): BurstWork? {
    val ordinary = ui.photoDimensions ?: return null; val option = ResolutionOption(ordinary, SensorRoute.STANDARD)
    if (description?.burstSizes?.any { it.pixels >= ordinary.pixels * 9 / 10 } != false || ordinary.pixels > JpegCapturePolicy.MAX_PIXELS || (ui.selected.orEmpty() to option) in refused) return null
    return stillWork(option, look, tag)
}

internal fun CameraCoordinator.frameWork(option: ResolutionOption): BurstWork? {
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
internal fun CameraCoordinator.ownZoom(): Float = if (description?.logical != false || ui.zoom < 1.05f) 1f else ui.zoom.coerceAtMost(MOST_ZOOM)

/** The part of a frame that is merged, with the surroundings that alignment needs. */
internal fun CameraCoordinator.share(zoom: Float): Double = (1.0 / zoom + 0.05).coerceAtMost(1.0).let { it * it }

internal fun CameraCoordinator.engineDevice(): BurstDevice {
    val runtime = Runtime.getRuntime()
    return BurstDevice(runtime.availableProcessors(), runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()),
        capturePreferences.getFloat(ENGINE_SPEED, 200f).toDouble().coerceAtLeast(0.1), if (state.thermalBlocked) ThermalState.CRITICAL else ui.thermal)
}

/** Null when this phone cannot fuse a burst at its ordinary size right now: processing must never cost resolution. */
internal fun CameraCoordinator.burstWork(most: Int, budget: Long, look: PhotoLook, tag: String): BurstWork? {
    val described = description ?: return null
    val ordinary = ui.photoDimensions ?: return null
    val sizes = described.burstSizes.filter { it.pixels >= ordinary.pixels * 9 / 10 && it.pixels <= JpegCapturePolicy.MAX_PIXELS }.let { all -> all.filter { it.isFourThree }.ifEmpty { all } }
    val zoom = ownZoom()
    val plan = BurstPlanner.plan(engineDevice(), PhotoProfile.MAXIMUM_QUALITY, sizes, most, budget, share(zoom)) ?: return null
    val area = if (zoom == 1f) null else Reconstruction.zoomed(plan.size.width, plan.size.height, zoom, plan.size.width, plan.size.height)
    return BurstWork(null, plan, look, tag, area, ui.zoom / zoom, style = ui.wishes.style).also { it.moment = moment }
}

/** Runs the real engine on a small synthetic burst. The first run warms the runtime and is not counted. */
internal fun CameraCoordinator.measureEngine() {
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
internal fun <T> CameraCoordinator.withSensor(work: SensorWork, refusal: ResolutionOption?, zoom: Float, finish: Finish?, interest: Float = 1f, /** Takes the photo without a session of this app. */ maker: ((() -> Unit) -> T)? = null, capture: (SensorCapture, () -> Unit) -> T, store: (T, Boolean) -> PhotoWriteResult?): Boolean {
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
internal fun CameraCoordinator.ordinaryInstead(finish: Finish?) {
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

internal fun CameraCoordinator.sensorPhoto(option: ResolutionOption): Boolean { val ratio = ui.cut; return withSensor(SensorWork(SensorStage.PREPARING, ui.kept(option.size), 1, null), option, ui.zoom,
    developed(if (ui.scene == CameraMode.PRO_PHOTO) PhotoLook.PRO else PhotoLook.FULL_SENSOR),
    capture = { sensor, exposing ->
        val file = java.io.File.createTempFile("sensor", ".jpg", app.cacheDir)
        try { sensor.photo(option, file, exposing) } catch (error: Throwable) { file.delete(); throw error }
    }, store = { photo, mirrored -> try { repository.saveFile(photo.file, photo.receipt, photo.rotation, mirrored, "sensor", ratio) } finally { photo.file.delete() } }) }

/** The sensor's own data for a raw developer, and the photo of the same moment for everyone else. */
internal fun CameraCoordinator.sensorRaw(): Boolean { val ratio = ui.cut; val option = ResolutionOption(ui.photoDimensions ?: return false, SensorRoute.STANDARD)
    // A refusal says nothing about this size without the sensor's data, so it is not remembered against it.
    return withSensor(SensorWork(SensorStage.PREPARING, option.megapixels, 1, null), null, ui.zoom, developed(),
        capture = { sensor, exposing ->
            val file = java.io.File.createTempFile("sensor", ".jpg", app.cacheDir); val negative = java.io.File.createTempFile("negative", ".dng", app.cacheDir)
            try { sensor.raw(option, file, negative, exposing) } catch (error: Throwable) { file.delete(); negative.delete(); throw error }
        }, store = { taken, mirrored -> try {
            if (android.os.Build.VERSION.SDK_INT >= 29) runCatching { NegativeStore.publish(app, taken.negative) }.onFailure { main.execute { ui = ui.copy(notice = CameraNotice.SAVE_FAILED) } }
            repository.saveFile(taken.photo.file, taken.photo.receipt, taken.photo.rotation, mirrored, "raw", ratio)
        } finally { taken.photo.file.delete(); taken.negative.delete() } }) }

/** The maker's own mode takes this photo, where it was chosen and exists. Nothing is improved afterwards: the maker has finished it. */
internal fun CameraCoordinator.makerPhoto(mode: CameraMode, wanted: Boolean = mode in ui.makers): Boolean {
    val token = state.generation ?: return false; val size = ui.photoDimensions ?: return false
    if (!wanted) return false; val selector = extensionDiscovery.selectorFor(MAKERS[mode] ?: return false, token) ?: return false; val from = provider ?: return false; val surface = view ?: return false
    val ratio = ui.cut; val rotation = turned(); val zoom = ui.zoom
    return withSensor(SensorWork(SensorStage.PREPARING, ui.kept(size), 1, null), null, zoom, null, maker = { exposing ->
        val file = java.io.File.createTempFile("sensor", ".jpg", app.cacheDir)
        try { MakerCapture(from, selector, surface, rotation, zoom) { sensorCancelled }.photo(file, exposing) } catch (error: Throwable) { file.delete(); throw error }
    }, capture = { _, _ -> error("Not used") }, store = { photo, mirrored -> try { repository.saveFile(photo.file, photo.receipt, photo.rotation, mirrored, "maker", ratio) } finally { photo.file.delete() } })
}

/** Cameras whose viewfinder session did not deliver the photos that a burst needs. */ private val notLive = mutableSetOf<String>()
/** What a burst through the viewfinder's session makes: the chosen computed size, or a cleaner photo of the ordinary one. */
internal fun CameraCoordinator.liveOption(): ResolutionOption? {
    val ordinary = ui.photoDimensions ?: return null; val chosen = ui.activeResolution
    if (chosen == null) return ResolutionOption(ordinary, SensorRoute.STANDARD, stills = true).takeIf { (ui.profile == PhotoProfile.MAXIMUM_QUALITY || ui.profile == PhotoProfile.PRECISION_ADAPTIVE && adaptive() > 1) && ownZoom() == 1f && ordinary.pixels <= JpegCapturePolicy.MAX_PIXELS }
    if (chosen.route != SensorRoute.MERGED || ordinary.pixels * 10 < chosen.source.pixels * 9) return null
    val shape = chosen.size.width.toDouble() / chosen.size.height / (ordinary.width.toDouble() / ordinary.height)
    return if (shape in 0.99..1.01) chosen.copy(source = ordinary, stills = true) else null
}

internal fun CameraCoordinator.live(work: BurstWork): Boolean { val source = work.option?.source ?: return false; val id = ui.selected ?: return false
    return imageCapture != null && id !in notLive && source == ui.photoDimensions && (work.option.camera == null || work.option.camera == id) && work.interest == 1f && ui.torchOn.not() }

internal class Still(val file: java.io.File, val rotation: Int, val timestamp: Long, val width: Int, val height: Int, val atMillis: Long)

/** Takes up to files.size photos; two are always under way, so that the sensor does not wait for the file of the one before. */
internal suspend fun CameraCoordinator.exposures(capture: ImageCapture, token: SessionGeneration, files: List<java.io.File>, started: Long, limit: Long = STILLS_MILLIS, more: () -> Boolean = { true }, shown: (Int) -> Unit = {}): List<Still> {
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

internal fun CameraCoordinator.described(token: SessionGeneration, still: Still) = frames.exact(token, still.timestamp).let { SensorMetadata(it?.exposureNanos, it?.iso, null, null, System.currentTimeMillis()) }

/** One more photo with much less light, which still shows the sky or the street before a window. Null when this phone cannot take one now. */
internal suspend fun CameraCoordinator.darker(capture: ImageCapture, camera: Camera, token: SessionGeneration, file: java.io.File, like: Still, started: Long): Still? {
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
internal fun CameraCoordinator.liveBurst(work: BurstWork): Boolean {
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

internal fun CameraCoordinator.published(result: PhotoWriteResult?): Uri? = (result?.outcome as? CaptureOutcome.Published)?.media?.uri?.value?.toUri()

/** The next photo while the one before is still being written: a phone writes for longer than it needs to expose. */
internal fun CameraCoordinator.followingPhoto(finish: Finish?): Boolean {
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

internal fun CameraCoordinator.sensorStills(work: BurstWork): Boolean {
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

internal fun CameraCoordinator.sensorBurst(work: BurstWork): Boolean {
    val plan = work.plan; val megapixels = ui.kept(work.size); val ratio = ui.cut
    return withSensor(SensorWork(SensorStage.PREPARING, megapixels, plan.frames, null), work.option, work.zoom, null, work.interest,
        // Buffers are reserved before the first frame, so allocation cannot stretch the burst.
        capture = { sensor, exposing -> sensor.burst(plan.size, MutableList(plan.frames) { YuvFrame.allocate(plan.size.width, plan.size.height) }, exposing) },
        store = { burst, mirrored -> finishBurst(work, burst, mirrored, ratio) })
}

/** Pictures of a merged burst. Fields are emptied as soon as they are stored, because each holds many megabytes. */
internal class Merged(var original: YuvFrame?, var picture: PlanarRows?, val report: BurstReport?, val reason: BurstFallback?)

internal fun CameraCoordinator.merge(work: BurstWork, burst: SensorBurst): Merged = BurstFusion(work.plan.threads).use { engine ->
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

/** [stored] is an untouched photo of the same moment that is already safe. */
internal fun CameraCoordinator.finishBurst(work: BurstWork, burst: SensorBurst, mirrored: Boolean, /** What is kept of the picture; [stored] has that shape already. */ ratio: Double?, stored: PhotoWriteResult? = null, times: Pair<Long, Long>? = null, dark: (() -> YuvFrame)? = null): PhotoWriteResult? {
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

/** Waits, for a moment only, while the lens is still moving, and tries once more where the phone found nothing sharp. */
internal suspend fun CameraCoordinator.sharpen(token: SessionGeneration) {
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
