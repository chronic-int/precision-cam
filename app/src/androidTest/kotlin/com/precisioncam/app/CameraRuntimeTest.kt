package com.precisioncam.app

import android.Manifest
import android.content.pm.ActivityInfo
import android.os.Build
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraNotice
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.PreviewLifecycle
import com.precisioncam.core.device.EvidenceOrigin
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real CameraX adapter execution; an emulator sensor is not physical camera validation. */
@RunWith(AndroidJUnit4::class)
class CameraRuntimeTest {
    @Test fun liveBindingJpegPublicationSwitchAndLifecycleUseFreshEvidence() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.executeShellCommand("pm grant ${instrumentation.targetContext.packageName} ${Manifest.permission.CAMERA}").use {
            it.fileDescriptor.let { descriptor -> java.io.FileInputStream(descriptor).use { stream -> stream.readBytes() } }
        }
        val published = mutableSetOf<android.net.Uri>()
        val retained = mutableSetOf<String>()
        val preexistingRetained = com.precisioncam.app.media.PhotoRepository(instrumentation.targetContext).retained().map { it.token }.toSet()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun snapshot(): CameraUiState {
                    var result: CameraUiState? = null
                    scenario.onActivity { result = ViewModelProvider(it)[CameraViewModel::class.java].camera.ui }
                    return result!!
                }
                fun await(description: String, predicate: (CameraUiState) -> Boolean): CameraUiState {
                    val deadline = android.os.SystemClock.elapsedRealtime() + 35_000
                    var latest = snapshot()
                    while (android.os.SystemClock.elapsedRealtime() < deadline) {
                        latest = snapshot()
                        if (predicate(latest)) return latest
                        Thread.sleep(100)
                    }
                    fail("$description: preview=${latest.camera.preview}, notice=${latest.notice}, exposure=${latest.camera.photo.exposure}, saving=${latest.camera.photo.saving}, recovery=${latest.camera.recoveryError}, controlsBusy=${latest.controlsBusy}, captureInFlight=${latest.captureInFlight}, ioBusy=${latest.ioBusy}")
                    return latest
                }
                val ready = await("Live preview") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy }
                val generation = ready.camera.generation!!
                assertEquals(1, ready.capabilities!!.sessions.size)
                assertEquals(EvidenceOrigin.DEVICE_OBSERVATION, ready.capabilities.sessions.single().verification!!.evidence.origin)
                assertEquals(generation, ready.capabilities.sessions.single().verification!!.evidence.generation)
                scenario.onActivity { ViewModelProvider(it)[CameraViewModel::class.java].camera.takePhoto() }
                val saved = await("JPEG terminal result") { !it.captureInFlight && it.notice in setOf(CameraNotice.SAVED, CameraNotice.RETAINED) }
                assertEquals(PreviewLifecycle.ACTIVE, saved.camera.preview)
                saved.lastPublished?.let { published += it }
                retained += saved.retained.map { it.token }.filterNot { it in preexistingRetained }
                if (Build.VERSION.SDK_INT >= 29) assertEquals(CameraNotice.SAVED, saved.notice)
                assertTrue(saved.lastPublished != null || saved.retained.any { it.decodable })
                assertNotNull(saved.measurements)
                val measured = saved.measurements!!
                assertEquals(95, measured.jpegQualityRequested)
                assertNotNull(measured.saved)
                val fileMeasurement = measured.saved!!
                assertTrue(fileMeasurement.encodedPayloadPreserved)
                assertTrue(fileMeasurement.width > 0)
                assertTrue(measured.shutterToCallbackMillis >= 0)
                assertNotNull(measured.requested)
                assertNotNull(measured.advertised)
                assertTrue(measured.requested!!.pixels <= 16_900_000)
                assertNotNull(measured.jpegCopyMillis)
                assertNotNull(measured.responsiveness)
                assertNotNull(measured.storageTimings)
                android.util.Log.i("P110Performance", com.precisioncam.app.feedback.FeedbackReport.create(saved, "isolated instrumentation sample; not physical quality evidence", true, false))
                if (saved.choices.size > 1) {
                    scenario.onActivity { ViewModelProvider(it)[CameraViewModel::class.java].camera.switchCamera() }
                    val switched = await("Camera switch") { it.camera.preview == PreviewLifecycle.ACTIVE && it.camera.generation?.cameraId != generation.cameraId && !it.controlsBusy }
                    assertNotEquals(generation, switched.camera.generation)
                    assertEquals(switched.camera.generation, switched.capabilities!!.sessions.single().verification!!.evidence.generation)
                }
                val beforeStop = snapshot().camera.generation
                scenario.moveToState(Lifecycle.State.CREATED)
                assertEquals(PreviewLifecycle.SUSPENDED, snapshot().camera.preview)
                assertNull(snapshot().capabilities)
                scenario.moveToState(Lifecycle.State.RESUMED)
                val resumed = await("Lifecycle reopen") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy }
                assertNotEquals(beforeStop, resumed.camera.generation)
                scenario.recreate()
                val recreated = await("Surface recreation") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy }
                assertNotEquals(resumed.camera.generation, recreated.camera.generation)
                scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                awaitLandscape(scenario)
                val landscape = await("Landscape") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy }
                scenario.onActivity { assertEquals(android.content.res.Configuration.ORIENTATION_LANDSCAPE, it.resources.configuration.orientation) }
                assertEquals("Turning the phone keeps the camera open", recreated.camera.generation, landscape.camera.generation)
                scenario.onActivity { ViewModelProvider(it)[CameraViewModel::class.java].camera.takePhoto() }
                val rotatedPhoto = await("Landscape JPEG") { !it.captureInFlight && it.notice in setOf(CameraNotice.SAVED, CameraNotice.RETAINED) }
                rotatedPhoto.lastPublished?.let { published += it }
                retained += rotatedPhoto.retained.map { it.token }.filterNot { it in preexistingRetained }
                if (Build.VERSION.SDK_INT >= 29) assertEquals(CameraNotice.SAVED, rotatedPhoto.notice)
                assertEquals(PreviewLifecycle.ACTIVE, rotatedPhoto.camera.preview)
                android.util.Log.i("P110Performance", com.precisioncam.app.feedback.FeedbackReport.create(rotatedPhoto, "isolated landscape instrumentation sample; not physical quality evidence", true, false))
            }
        } finally {
            published.forEach { instrumentation.targetContext.contentResolver.delete(it, null, null) }
            retained.forEach { token ->
                listOf("captures/$token.jpg", "capture-originals/$token.jpg", "photo-journal/$token.json").forEach {
                    java.io.File(instrumentation.targetContext.filesDir, it).delete()
                }
            }
        }
    }
    private fun awaitLandscape(scenario: ActivityScenario<MainActivity>) {
        val end = android.os.SystemClock.elapsedRealtime() + 15_000; var there = false
        while (!there && android.os.SystemClock.elapsedRealtime() < end) { scenario.onActivity { there = it.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE }; if (!there) Thread.sleep(100) }
        assertTrue("The screen turned", there); Thread.sleep(800)
    }
}
