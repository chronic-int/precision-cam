package com.precisioncam.app

import android.Manifest
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.BindingIssuePoint
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.camera.testPhone
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Virtual-camera command/state checks; not evidence of real light output or physical level accuracy. */
@RunWith(AndroidJUnit4::class)
class CompositionToolsRuntimeTest {
    @Before fun grantCamera() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.executeShellCommand("pm grant ${instrumentation.targetContext.packageName} ${Manifest.permission.CAMERA}")
            .use { fd -> java.io.FileInputStream(fd.fileDescriptor).use { it.readBytes() } }
    }
    private fun controller(activity: MainActivity) = ViewModelProvider(activity)[CameraViewModel::class.java].camera
    private fun state(scenario: ActivityScenario<MainActivity>): CameraUiState = UiSettle.camera(scenario)
    private fun await(scenario: ActivityScenario<MainActivity>, label: String, predicate: (CameraUiState) -> Boolean): CameraUiState {
        val until = SystemClock.elapsedRealtime() + 35_000
        while (SystemClock.elapsedRealtime() < until) { val s = state(scenario); if (predicate(s)) return s; Thread.sleep(80) }
        val s = state(scenario); throw AssertionError("$label: ${s.notice} preview=${s.camera.preview} photo=${s.camera.photo.exposure} busy=${s.controlsBusy} storing=${s.ioBusy} exposing=${s.captureInFlight} exposures=${s.exposures} series=${s.series} last=${s.lastSeries?.photos?.size} zoom=${s.zoomControl?.pending} countdown=${s.countdown}, the session: ${session(scenario)}")
    }
    private fun session(scenario: ActivityScenario<MainActivity>): String = UiSettle.act(scenario) { controller(it).bindingTrace() }
    private fun events(scenario: ActivityScenario<MainActivity>): List<org.json.JSONObject> = org.json.JSONArray(session(scenario)).let { all -> List(all.length(), all::getJSONObject) }
    /** Finished photos of this app that Android's gallery knows. */
    private fun gallery(): Int = runCatching { InstrumentationRegistry.getInstrumentation().targetContext.contentResolver.query(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf("_id"), null, null, null)?.use { it.count } }.getOrNull() ?: 0
    private fun idle(s: CameraUiState) = s.camera.preview == PreviewLifecycle.ACTIVE && !s.controlsBusy && !s.ioBusy && !s.captureInFlight && s.zoomControl?.pending != true

    @Test fun countdownCancelsFreezesControlsAndDropsOnBackgroundWithoutExposing() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val photo = await(scenario, "Ready", ::idle).camera.photo.id
            scenario.onActivity { val c = controller(it); c.setSelfTimer(SelfTimer.THREE); c.pressShutter()
                assertEquals(3, c.ui.countdown)
                assertFalse("A countdown is not an exposure", c.ui.captureInFlight)
                assertFalse("No direct exposure during a countdown", c.takePhoto())
                c.pressShutter(); assertNull("Second press cancels", c.ui.countdown) }
            Thread.sleep(3_500)
            assertEquals("A cancelled countdown never exposes", photo, state(scenario).camera.photo.id)
            // Until Android 9 the test waits some seconds for a screen that never stands still, and the countdown must outlast that.
            scenario.onActivity { val c = controller(it); c.setSelfTimer(SelfTimer.TEN); c.pressShutter() }
            scenario.moveToState(Lifecycle.State.CREATED)
            assertNull(state(scenario).countdown)
            scenario.moveToState(Lifecycle.State.RESUMED)
            val back = await(scenario, "Foreground", ::idle)
            Thread.sleep(10_500)
            assertEquals("A backgrounded countdown never exposes later", photo, state(scenario).camera.photo.id)
            assertEquals(SelfTimer.TEN, back.selfTimer)
        }
    }
    @Test fun completedCountdownTakesExactlyOnePhoto() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val before = await(scenario, "Ready", ::idle).camera.photo.id
            val pressed = SystemClock.elapsedRealtime()
            scenario.onActivity { val c = controller(it); c.selectProfile(com.precisioncam.core.processing.PhotoProfile.NATURAL); c.setSelfTimer(SelfTimer.THREE); c.pressShutter() }
            await(scenario, "Timed exposure") { it.camera.photo.id != before }
            assertTrue(SystemClock.elapsedRealtime() - pressed >= 3_000)
            // A camera that broke down is asked once more, so the stored photo counts and not the first attempt.
            val stored = await(scenario, "Timed photo stored") { idle(it) && it.camera.photo.outcome != null && it.camera.photo.outcome !is CaptureOutcome.Failed }
            Thread.sleep(3_500)
            assertEquals(stored.camera.photo.id, state(scenario).camera.photo.id)
        }
    }
    @Test fun torchFollowsAcknowledgementExcludesFlashAndResetsWithTheSession() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val ready = await(scenario, "Ready", ::idle)
            org.junit.Assume.assumeTrue("Virtual camera has no light", ready.capabilities!!.supports(Feature.FLASH, ready.camera.generation!!))
            scenario.onActivity { val c = controller(it); c.cycleFlash(); assertEquals(FlashSetting.AUTO, c.ui.flash); c.cycleFlash(); assertEquals(FlashSetting.ON, c.ui.flash); c.toggleTorch(); assertFalse("Only an acknowledgement turns it on", c.ui.torchOn) }
            val lit = await(scenario, "Torch acknowledged") { it.torchOn && !it.controlsBusy }
            assertEquals(FlashSetting.OFF, lit.flash)
            scenario.onActivity { controller(it).selectFlash(FlashSetting.AUTO); assertEquals(FlashSetting.OFF, controller(it).ui.flash); controller(it).selectMode(CameraMode.VIDEO) }
            val video = await(scenario, "Video") { it.camera.mode == CameraMode.VIDEO && idle(it) }
            assertFalse("A new session starts dark", video.torchOn)
            scenario.onActivity { controller(it).toggleTorch() }
            await(scenario, "Video torch") { it.torchOn && !it.controlsBusy }
            scenario.onActivity { controller(it).toggleTorch() }
            await(scenario, "Torch off") { !it.torchOn && !it.controlsBusy }
        }
    }
    @Test fun mirroredSelfieAppliesOnlyToTheFrontCameraAndPersists() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val ready = await(scenario, "Ready", ::idle)
            org.junit.Assume.assumeTrue("Needs front and back cameras", ready.choices.map { it.facing }.containsAll(listOf(Facing.FRONT, Facing.BACK)))
            val original = ready.mirrorSelfies
            try {
                scenario.onActivity { controller(it).setMirrorSelfies(true) }
                fun shoot(facing: Facing): Int {
                    if (state(scenario).capabilities!!.facing != facing) scenario.onActivity { controller(it).switchCamera() }
                    val before = await(scenario, "$facing ready") { idle(it) && it.capabilities?.facing == facing }.camera.photo.id
                    scenario.onActivity { assertTrue(controller(it).takePhoto()) }
                    return await(scenario, "$facing saved") { idle(it) && it.camera.photo.id != before && it.measurements?.saved != null }.measurements!!.saved!!.orientation
                }
                assertTrue(shoot(Facing.BACK) in setOf(1, 3, 6, 8))
                assertTrue(shoot(Facing.FRONT) in setOf(2, 4, 5, 7))
                scenario.recreate()
                assertTrue(await(scenario, "Recreated", ::idle).mirrorSelfies)
                scenario.onActivity { controller(it).setMirrorSelfies(false) }
                assertTrue(shoot(Facing.FRONT) in setOf(1, 3, 6, 8))
            } finally { scenario.onActivity { controller(it).setMirrorSelfies(original) } }
        }
    }
    @Test fun aVolumeKeyTakesThePhotoAndCanBeGivenBackToThePhone() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val before = await(scenario, "Ready", ::idle).camera.photo.id
            fun key(activity: MainActivity, action: Int, again: Int = 0) = android.view.KeyEvent(0, 0, action, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, again).let { event ->
                if (action == android.view.KeyEvent.ACTION_DOWN) activity.onKeyDown(event.keyCode, event) else activity.onKeyUp(event.keyCode, event) }
            try {
                scenario.onActivity { val c = controller(it); c.selectProfile(com.precisioncam.core.processing.PhotoProfile.NATURAL); c.setVolumeKeys(com.precisioncam.app.camera.VolumeKeys.SHUTTER)
                    assertTrue(key(it, android.view.KeyEvent.ACTION_DOWN)); assertTrue(key(it, android.view.KeyEvent.ACTION_DOWN, 1)); assertTrue(key(it, android.view.KeyEvent.ACTION_UP)) }
                val taken = await(scenario, "Photo by key") { it.camera.photo.id != before && idle(it) && it.camera.photo.outcome != null }
                assertFalse("${taken.camera.photo.outcome}, ${taken.notice}, the session: ${session(scenario)}", taken.camera.photo.outcome is CaptureOutcome.Failed)
                scenario.onActivity { val c = controller(it); c.setVolumeKeys(com.precisioncam.app.camera.VolumeKeys.SOUND); assertFalse(c.volumeKey(true, false)) }
            } finally { scenario.onActivity { controller(it).setVolumeKeys(com.precisioncam.app.camera.VolumeKeys.SHUTTER) } }
        }
    }
    @Test fun aPhotoIsTakenAgainWhenTheCameraBreaksDownMeanwhile() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // A photo comes again only while its moment lasts. When the emulator's own camera breaks down once more meanwhile, that moment is over, and another photo has to show it.
            var stored: CameraUiState? = null; var turn = 0
            while (stored == null) { turn++
            val before = await(scenario, "Ready", ::idle).camera.photo.id; val noted = events(scenario).lastOrNull()?.optLong("sequence") ?: 0
            var lost: String? = null; val main = android.os.Handler(android.os.Looper.getMainLooper())
            scenario.onActivity { val c = controller(it); c.selectProfile(com.precisioncam.core.processing.PhotoProfile.NATURAL); assertTrue(c.takePhoto())
                val until = SystemClock.elapsedRealtime() + 10_000
                main.post(object : Runnable { override fun run() {
                    if (c.state.photo.id != before && c.state.photo.exposure == ExposureState.EXPOSING) { lost = c.state.photo.id; c.fail(CameraError.CAMERA_DISCONNECTED, point = BindingIssuePoint.NATIVE_ERROR) }
                    else if (SystemClock.elapsedRealtime() < until) main.postDelayed(this, 2)
                } }) }
            try { stored = await(scenario, "Taken again") { lost != null && idle(it) && it.camera.photo.id != lost && it.camera.photo.outcome is CaptureOutcome.Published } }
            catch (missing: AssertionError) {
                val end = state(scenario); val own = events(scenario).count { it.optLong("sequence") > noted && it.optString("point") == "FAILURE" } - 1 // One of them is this test's.
                if (turn == 3 || own < 1 || lost == null || !idle(end) || end.camera.photo.id != lost) throw missing
                InstrumentationRegistry.getInstrumentation().sendStatus(2, android.os.Bundle().apply { putString("p25_again", "turn $turn: the camera broke down $own more times by itself") })
            } }
            Thread.sleep(3_500)
            assertEquals("Once and not more", stored!!.camera.photo.id, state(scenario).camera.photo.id)
        }
    }
    @Test fun aShortcutOpensItsModeAndKeptChoicesComeBack() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val night = android.content.Intent(context, MainActivity::class.java).putExtra(Shortcuts.MODE, CameraMode.NIGHT.name)
        ActivityScenario.launch<MainActivity>(night).use { scenario ->
            await(scenario, "Night") { idle(it) && it.shownMode == CameraMode.NIGHT }
            scenario.onActivity { val c = controller(it); c.setSelfTimer(SelfTimer.TEN); c.setKeepSetup(true) }
        }
        try { ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val back = await(scenario, "As it was left") { idle(it) && it.shownMode == CameraMode.NIGHT }
            assertEquals(SelfTimer.TEN, back.selfTimer); scenario.onActivity { controller(it).setSelfTimer(SelfTimer.OFF); controller(it).setKeepSetup(false) }
        } } finally { context.getSharedPreferences("capture", android.content.Context.MODE_PRIVATE).edit().remove("keep_setup").remove("kept_mode").remove("kept_timer").commit() }
        ActivityScenario.launch(MainActivity::class.java).use { scenario -> val plain = await(scenario, "Ready", ::idle); assertEquals(CameraMode.PHOTO, plain.shownMode); assertEquals(SelfTimer.OFF, plain.selfTimer) }
    }
    @Test fun aHeldShutterTakesASeriesAndNamesTheBest() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            await(scenario, "Ready", ::idle)
            scenario.onActivity { controller(it).selectProfile(com.precisioncam.core.processing.PhotoProfile.NATURAL) }
            val instrumentation = InstrumentationRegistry.getInstrumentation(); val label = instrumentation.targetContext.getString(R.string.take_photo); val place = android.graphics.Rect()
            fun find(node: android.view.accessibility.AccessibilityNodeInfo?): Boolean = node != null && (node.contentDescription?.toString() == label && node.isEnabled && run { node.getBoundsInScreen(place); true } || (0 until node.childCount).any { find(node.getChild(it)) })
            val until = SystemClock.elapsedRealtime() + 20_000; while (!find(instrumentation.uiAutomation.rootInActiveWindow)) { assertTrue("No shutter on the screen", SystemClock.elapsedRealtime() < until); Thread.sleep(150) }
            val down = SystemClock.uptimeMillis(); var held = 0
            fun finger(action: Int) { val event = android.view.MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, place.exactCenterX(), place.exactCenterY(), 0); event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN; assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true)); event.recycle() }
            val before = gallery(); finger(android.view.MotionEvent.ACTION_DOWN)
            try { await(scenario, "Photos while the finger stays") { held = maxOf(held, it.exposures?.done ?: 0); held >= 3 } } finally { finger(android.view.MotionEvent.ACTION_UP) }
            // A phone that has just been switched on stores slowly. That is allowed for as long as one photo after the other arrives, and not when they stop.
            val released = SystemClock.elapsedRealtime(); val arrived = mutableListOf<Long>(); var last = released; var s = state(scenario)
            while (s.lastSeries == null || !idle(s) || s.series) {
                val now = SystemClock.elapsedRealtime(); val more = gallery() - before - arrived.size
                if (more > 0) { repeat(more) { arrived += now - released }; last = now }
                assertTrue("Series stored: no photo for 35 s, arrived after $arrived ms, storing=${s.ioBusy} exposing=${s.captureInFlight} exposures=${s.exposures} ${s.notice}, the session: ${session(scenario)}", now - last < 35_000 && now - released < 240_000)
                Thread.sleep(500); s = state(scenario)
            }
            val done = s.lastSeries!!; instrumentation.sendStatus(2, android.os.Bundle().apply { putString("p25_series", "held $held, ${done.photos.size} photos in ${SystemClock.elapsedRealtime() - released} ms, arrived after $arrived ms") })
            assertTrue("${done.photos.size} photos", done.photos.size >= 3); assertEquals("Each is its own photo", done.photos.size, done.photos.toSet().size); assertTrue(done.best in done.photos.indices)
            scenario.onActivity { activity -> done.photos.forEach { uri -> activity.contentResolver.openInputStream(uri).use { assertNotNull("$uri", it) } } }
        }
    }
    @Test fun theTestOfThePhoneEndsWithAReportThatNamesNeitherMakerNorModel() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val before = await(scenario, "Ready", ::idle).lastPublished
            scenario.onActivity { controller(it).testPhone(); assertTrue(controller(it).ui.phoneTest!!.running) }
            val end = await(scenario, "Test of the phone") { it.phoneTest?.running == false && idle(it) }
            assertEquals(com.precisioncam.app.feedback.PhoneTest.Step.DONE, end.phoneTest!!.step); assertTrue(end.phoneTest.shutter!! > 0); assertTrue(end.phoneTest.engine!! > 0)
            assertEquals("No photo is kept", before, end.lastPublished)
            val report = org.json.JSONObject(end.phoneTest.report!!); assertEquals(1, report.getInt("schema")); assertTrue(report.getJSONArray("cameras").length() > 0)
            for (word in listOf(android.os.Build.MODEL, android.os.Build.MANUFACTURER, android.os.Build.FINGERPRINT)) if (word.length > 3) assertFalse("$word is in the report", end.phoneTest.report.contains(word, ignoreCase = true))
            scenario.onActivity { controller(it).closePhoneTest(); assertNull(controller(it).ui.phoneTest) }
        }
    }
    @Test fun aMakersModeIsOnlyOfferedWhereThePhoneHasOneAndNeverStopsAPhoto() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val before = await(scenario, "Ready", ::idle)
            try {
                scenario.onActivity { val c = controller(it); c.selectProfile(com.precisioncam.core.processing.PhotoProfile.NATURAL); c.setMaker(CameraMode.NIGHT, true); assertTrue(CameraMode.NIGHT in c.ui.makers); c.selectMode(CameraMode.NIGHT) }
                await(scenario, "Night") { idle(it) && it.shownMode == CameraMode.NIGHT }
                scenario.onActivity { controller(it).pressShutter() }
                val taken = await(scenario, "Night photo") { idle(it) && it.sensor == null && it.lastPublished != null && it.lastPublished != before.lastPublished }
                assertFalse("${taken.camera.photo.outcome}, ${taken.notice}, the session: ${session(scenario)}", taken.camera.photo.outcome is CaptureOutcome.Failed)
            } finally { scenario.onActivity { controller(it).setMaker(CameraMode.NIGHT, false) } }
        }
    }
}
