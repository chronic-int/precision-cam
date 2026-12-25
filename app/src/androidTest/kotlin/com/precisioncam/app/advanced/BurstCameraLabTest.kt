package com.precisioncam.app

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.PreviewLifecycle
import com.precisioncam.core.processing.PhotoProfile
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Virtual camera only: proves the main shutter's processing and storage paths, never photographic quality. */
@RunWith(AndroidJUnit4::class)
class BurstCameraLabTest {
    private val context = advancedLabContext()
    private val before = com.precisioncam.app.media.PhotoRepository(context).published().map { it.uri }.toSet()
    private fun camera(activity: MainActivity) = ViewModelProvider(activity)[CameraViewModel::class.java].camera
    private fun state(scenario: ActivityScenario<MainActivity>): CameraUiState { var value: CameraUiState? = null; scenario.onActivity { value = camera(it).ui }; return value!! }
    private fun await(scenario: ActivityScenario<MainActivity>, what: String, check: (CameraUiState) -> Boolean): CameraUiState {
        val end = SystemClock.elapsedRealtime() + 150_000
        while (SystemClock.elapsedRealtime() < end) { val now = state(scenario); if (check(now)) return now; Thread.sleep(100) }
        val last = state(scenario); throw AssertionError("$what: preview=${last.camera.preview} notice=${last.notice} sensor=${last.sensor?.stage} improvement=${last.improvement}")
    }
    private fun idle(s: CameraUiState) = s.camera.preview == PreviewLifecycle.ACTIVE && !s.controlsBusy && !s.ioBusy && !s.captureInFlight && s.sensor == null && s.processing == null && s.improvement.active == null && s.improvement.waiting == 0
    private fun size(uri: Uri): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        return bounds.outWidth to bounds.outHeight
    }
    private fun run(profile: PhotoProfile, test: (ActivityScenario<MainActivity>) -> Unit) {
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                await(scenario, "Ready", ::idle)
                // The emulator's speed is not what is tested here; a fixed value keeps the burst from being planned away.
                context.getSharedPreferences("capture", android.content.Context.MODE_PRIVATE).edit().putFloat("nanos_per_pixel_frame", 200f).commit()
                scenario.onActivity { camera(it).selectProfile(profile); camera(it).setKeepOriginals(true) }
                test(scenario)
            }
        } finally { com.precisioncam.app.media.PhotoRepository(context).published().filterNot { it.uri in before }.forEach { context.contentResolver.delete(it.uri, null, null) } }
    }

    @Test fun burstIsCapturedProcessedAndBothPhotosArePublished() = run(PhotoProfile.MAXIMUM_QUALITY) { scenario ->
        val first = state(scenario).camera.generation
        scenario.onActivity { assertTrue(camera(it).shoot()); assertFalse("One capture at a time", camera(it).shoot()) }
        val done = await(scenario, "Burst stored") { it.burst != null && idle(it) }
        val result = done.burst!!; val report = result.report
        assertEquals("The running viewfinder takes the photos", first, done.camera.generation)
        assertNotNull("Time until the first photo", result.firstMillis); assertTrue(result.allMillis!! >= result.firstMillis!!)
        android.util.Log.i("P110Performance", "Live burst: first photo after ${result.firstMillis} ms, all after ${result.allMillis} ms")
        assertEquals("Untouched and finished photo", 2, result.saved.size)
        for (uri in result.saved) assertEquals(result.size.width to result.size.height, size(uri))
        advancedLabLog(org.json.JSONObject().put("kind", "BURST").put("camera_ordinal", 0).put("status", if (report == null) "ORIGINAL_KEPT" else "FUSED")
            .put("width", result.size.width).put("height", result.size.height).put("frames", report?.frames ?: result.plannedFrames).put("threads", report?.threads ?: result.threads)
            .put("effective_hundredths", ((report?.effectiveFrames ?: 1.0) * 100).toInt()).put("noise_hundredths", ((report?.measuredNoise ?: 0.0) * 100).toInt()).put("processing_ms", (report?.millis ?: 0).toInt()))
    }
    /** Pressing again while the merged photo is still being made takes another photo at once instead of waiting for it. */
    @Test fun aSecondMergedPhotoDoesNotWaitForTheFirst() = run(PhotoProfile.MAXIMUM_QUALITY) { scenario ->
        val known = com.precisioncam.app.media.PhotoRepository(context).published().size; val first = state(scenario).camera.generation
        scenario.onActivity { assertTrue(camera(it).shoot()) }
        await(scenario, "Exposed") { !it.captureInFlight }
        scenario.onActivity { assertTrue("Ready for the next one", camera(it).shoot()) }
        val done = await(scenario, "Both stored") { it.burst != null && idle(it) }
        assertEquals("No session was closed", first, done.camera.generation)
        assertEquals("Two untouched and two finished photos", known + 4, com.precisioncam.app.media.PhotoRepository(context).published().size)
    }
    @Test fun adaptivePhotoIsImprovedAtFullSizeAndKeepsItsOriginal() = run(PhotoProfile.PRECISION_ADAPTIVE) { scenario ->
        scenario.onActivity { assertTrue(camera(it).shoot()) }
        val done = await(scenario, "Improved photo") { it.improvement.pairs.isNotEmpty() && idle(it) }
        val (improved, original) = done.improvement.pairs.entries.single()
        assertEquals(size(original), size(improved))
        val orientations = listOf(original, improved).map { uri -> context.contentResolver.openInputStream(uri)!!.use { androidx.exifinterface.media.ExifInterface(it).getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 0) } }
        assertEquals(orientations[0], orientations[1])
    }
    /** A scene of the virtual camera has no person, so the portrait keeps its background and says so. Night must store one finished photo. */
    @Test fun nightAndPortraitStoreFinishedPhotosWithoutANewSession() = run(PhotoProfile.PRECISION_ADAPTIVE) { scenario ->
        val first = state(scenario).camera.generation
        scenario.onActivity { camera(it).selectMode(com.precisioncam.core.camera.CameraMode.PORTRAIT); assertEquals(first, camera(it).ui.camera.generation); assertTrue(camera(it).shoot()) }
        val portrait = await(scenario, "Portrait") { it.improvement.pairs.isNotEmpty() && idle(it) }
        val (blurred, source) = portrait.improvement.pairs.entries.single(); assertEquals(size(source), size(blurred))
        scenario.onActivity { camera(it).selectMode(com.precisioncam.core.camera.CameraMode.NIGHT); assertTrue(camera(it).shoot()) }
        val night = await(scenario, "Night") { it.improvement.pairs.size > 1 && idle(it) }
        assertEquals(com.precisioncam.core.camera.CameraMode.NIGHT, night.shownMode)
    }
    /** The virtual sensor has no larger mode, so its ordinary size goes through the full-sensor route. */
    @Test fun sensorRouteStoresThePhonesJpegWithoutTheHeap() = run(PhotoProfile.NATURAL) { scenario ->
        val ready = state(scenario); val id = ready.camera.generation!!.cameraId; val size = ready.photoDimensions!!
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        val file = java.io.File.createTempFile("sensor", ".jpg", context.cacheDir)
        try {
            val settings = com.precisioncam.app.camera.SensorSettings(id, 0, 1f, 0, com.precisioncam.core.camera.FlashSetting.OFF, false)
            val photo = com.precisioncam.app.camera.SensorCapture(context, settings) { false }.use { it.open(); it.photo(com.precisioncam.core.camera.ResolutionOption(size, com.precisioncam.core.camera.SensorRoute.STANDARD), file) {} }
            assertEquals(file.length(), photo.receipt.length)
            val stored = com.precisioncam.app.media.PhotoRepository(context).saveFile(photo.file, photo.receipt, photo.rotation, tag = "sensor")
            val uri = Uri.parse((stored.outcome as com.precisioncam.core.camera.CaptureOutcome.Published).media.uri.value)
            assertEquals(size.width to size.height, size(uri))
        } finally { file.delete() }
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        await(scenario, "Viewfinder after the sensor route", ::idle)
    }
    /** Phones with small uncompressed frames give several finished photos instead, which must decode to frames of the same size. */
    @Test fun severalFinishedPhotosBecomeFramesOfTheirFullSize() = run(PhotoProfile.NATURAL) { scenario ->
        val ready = state(scenario); val id = ready.camera.generation!!.cameraId; val size = ready.photoDimensions!!
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        val files = List(2) { java.io.File.createTempFile("still", ".jpg", context.cacheDir) }
        try {
            val settings = com.precisioncam.app.camera.SensorSettings(id, 0, 1f, 0, com.precisioncam.core.camera.FlashSetting.OFF, false)
            com.precisioncam.app.camera.SensorCapture(context, settings) { false }.use { it.open(); it.stills(size, files) {} }
            val improver = com.precisioncam.app.media.PhotoImprover(context, com.precisioncam.app.media.PhotoRepository(context))
            for (file in files) { val frame = improver.frame(file); assertEquals((size.width and 1.inv()) to (size.height and 1.inv()), frame.width to frame.height) }
        } finally { files.forEach { it.delete() } }
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        await(scenario, "Viewfinder after several photos", ::idle)
    }
}
