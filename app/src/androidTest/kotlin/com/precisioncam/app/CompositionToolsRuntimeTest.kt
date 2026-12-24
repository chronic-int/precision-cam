package com.precisioncam.app

import android.Manifest
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraUiState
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
    private fun state(scenario: ActivityScenario<MainActivity>): CameraUiState { var value: CameraUiState? = null; scenario.onActivity { value = controller(it).ui }; return value!! }
    private fun await(scenario: ActivityScenario<MainActivity>, label: String, predicate: (CameraUiState) -> Boolean): CameraUiState {
        val until = SystemClock.elapsedRealtime() + 35_000
        while (SystemClock.elapsedRealtime() < until) { val s = state(scenario); if (predicate(s)) return s; Thread.sleep(80) }
        throw AssertionError("$label: ${state(scenario).notice}")
    }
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
            scenario.onActivity { controller(it).pressShutter() }
            scenario.moveToState(Lifecycle.State.CREATED)
            assertNull(state(scenario).countdown)
            scenario.moveToState(Lifecycle.State.RESUMED)
            val back = await(scenario, "Foreground", ::idle)
            Thread.sleep(3_500)
            assertEquals("A backgrounded countdown never exposes later", photo, state(scenario).camera.photo.id)
            assertEquals(SelfTimer.THREE, back.selfTimer)
        }
    }
    @Test fun completedCountdownTakesExactlyOnePhoto() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val before = await(scenario, "Ready", ::idle).camera.photo.id
            val pressed = SystemClock.elapsedRealtime()
            scenario.onActivity { val c = controller(it); c.selectProfile(com.precisioncam.core.processing.PhotoProfile.NATURAL); c.setSelfTimer(SelfTimer.THREE); c.pressShutter() }
            val first = await(scenario, "Timed exposure") { it.camera.photo.id != before }
            assertTrue(SystemClock.elapsedRealtime() - pressed >= 3_000)
            await(scenario, "Timed photo stored") { idle(it) && it.camera.photo.outcome != null && it.camera.photo.outcome !is CaptureOutcome.Failed }
            Thread.sleep(3_500)
            assertEquals(first.camera.photo.id, state(scenario).camera.photo.id)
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
}
