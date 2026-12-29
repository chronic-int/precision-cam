@file:androidx.annotation.OptIn(markerClass = [androidx.camera.camera2.interop.ExperimentalCamera2Interop::class])

package com.precisioncam.app.camera

import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.ImageCapture
import androidx.core.content.edit
import com.precisioncam.app.feedback.PhoneTest
import com.precisioncam.app.media.PhotoWriteResult
import com.precisioncam.app.media.Processing
import com.precisioncam.app.media.ShotJudge
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.PhoneLimits
import com.precisioncam.core.performance.PhoneMeasures
import com.precisioncam.core.processing.*
import com.precisioncam.core.video.*
import kotlinx.coroutines.*

/*
 * Photos that are taken to compare or to measure: a series, the maker's way against this app, and the test of the phone.
 * Everything here runs on the main thread unless it says otherwise.
 */

/** Takes the scene twice, once in each way, and from then on uses the way that did better. Both photos stay in the gallery. */
internal fun CameraCoordinator.compareMakers(mode: CameraMode) {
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

/** Photos one after the other for as long as the shutter is held. All of them are kept, and the best one is improved. */
internal fun CameraCoordinator.startSeries(): Boolean {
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

/** Measures what this phone does with the app: the viewfinder, the shutter and the engine. No picture of it is kept. */
internal fun CameraCoordinator.testPhone() {
    if (ui.phoneTest?.running == true) return
    ui = ui.copy(phoneTest = PhoneTest(PhoneTest.Step.VIEWFINDER))
    scope.launch {
        try {
            check(withTimeoutOrNull(12_000) { while (!photoAllowed()) delay(100); true } == true) { "No viewfinder" }
            val token = checkNotNull(state.generation); responsiveness.start(token); delay(3_500)
            val gaps = responsiveness.snapshot()?.previewResultGaps; ui = ui.copy(phoneTest = ui.phoneTest?.copy(step = PhoneTest.Step.SHUTTER, flow = gaps?.medianNanos?.let { 1e9 / it }, longestGap = gaps?.maxNanos?.let { it / 1e6 }))
            // The light may just be corrected. That passes, and must not cost the measurement.
            withTimeoutOrNull(6_000) { while (!photoAllowed()) delay(50) }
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
internal fun CameraCoordinator.startWhereMeasured(test: PhoneTest): Pair<PhotoProfile, FrameRate> {
    val sixty = boundCamera?.cameraInfo?.supportedFrameRateRanges.orEmpty().any { it.upper == 60 }
    val measures = PhoneMeasures(test.flow, test.shutterNext, test.engine, sixty); val profile = PhoneLimits.profile(measures); val rate = PhoneLimits.rate(measures)
    capturePreferences.edit { test.engine?.let { putInt(MEASURED_ENGINE, it.toInt()) } }; ui = ui.copy(workMillis = test.engine?.toInt())
    if (!capturePreferences.contains(PROFILE)) ui = ui.copy(profile = profile)
    capturePreferences.edit { putString(START_PROFILE, profile.name) }; video.startWith(rate)
    return ui.profile to video.ui.rate
}
