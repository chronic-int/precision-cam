package com.precisioncam.app

import android.os.Bundle
import android.os.SystemClock
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch
import android.os.Looper
import android.os.Handler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.PreviewLifecycle
import com.precisioncam.core.camera.ZoomRange
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real CameraX controls on an explicitly guarded virtual camera, not a physical smoothness test. */
@RunWith(AndroidJUnit4::class)
class ZoomRuntimeTest {
    private fun controllerDiagnostics(scenario: ActivityScenario<MainActivity>): String { var text = ""; scenario.onActivity { text = ViewModelProvider(it)[CameraViewModel::class.java].camera.zoomDiagnostics() }; return text }
    @Test fun conflatedZoomAcknowledgesLatestIntentWithoutBlockingOtherControlsAndInvalidatesOnSwitch() {
        advancedLabContext()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun controller(activity: MainActivity) = ViewModelProvider(activity)[CameraViewModel::class.java].camera
            fun state(): CameraUiState { var value: CameraUiState? = null; scenario.onActivity { value = controller(it).ui }; return value!! }
            fun await(label: String, predicate: (CameraUiState) -> Boolean): CameraUiState {
                val until = SystemClock.elapsedRealtime() + 35_000
                while (SystemClock.elapsedRealtime() < until) { val s = state(); if (predicate(s)) return s; Thread.sleep(80) }
                throw AssertionError(label)
            }
            val initial = await("Zoom-ready virtual session") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy && it.zoomControl != null }
            val token = initial.camera.generation!!
            val bounds = initial.capabilities!!.controls.zoom!!.availableFor(token)!!
            org.junit.Assume.assumeTrue("Virtual camera has fixed zoom", bounds.maxRatio > bounds.minRatio)
            val range = ZoomRange(bounds.minRatio, bounds.maxRatio)
            val began = SystemClock.elapsedRealtime()
            scenario.onActivity { activity ->
                val c = controller(activity)
                repeat(300) { c.setZoom((if (it % 2 == 0) bounds.minRatio else bounds.maxRatio).toFloat()) }
                c.setZoom(bounds.maxRatio.toFloat())
                assertFalse("Zoom must not set focus/EV controlsBusy", c.ui.controlsBusy)
                c.takePhoto()
                assertFalse("An unsettled zoom cannot start a still exposure", c.ui.captureInFlight)
            }
            await("Latest high ratio acknowledged") { it.zoomControl?.pending == false && kotlin.math.abs(it.zoom - bounds.maxRatio) < 0.005 }
            repeat(12) { index ->
                scenario.onActivity { controller(it).setZoom((if (index % 2 == 0) bounds.maxRatio else bounds.minRatio).toFloat()) }
                Thread.sleep(20)
            }
            scenario.onActivity { controller(it).setLinearZoom(0.5f) }
            await("FOV slider acknowledgement") { it.zoomControl?.pending == false && kotlin.math.abs(it.zoom - range.ratio(0.5)) < 0.005 }
            scenario.onActivity { controller(it).setLinearZoom(0f, true) }
            await("Accessible lower boundary") { it.zoomControl?.pending == false && kotlin.math.abs(it.zoom - bounds.minRatio) < 0.005 }
            // A chosen ratio is travelled to: what CameraX was given on the way rises in small steps, and a press of the shutter ends the way.
            // Watched on the main thread between any two steps. From outside, onActivity waits until the app is idle, which a slow machine is only at the end of the way.
            val way = mutableListOf(bounds.minRatio.toFloat()); val arrived = CountDownLatch(1); val main = Handler(Looper.getMainLooper()); val left = SystemClock.elapsedRealtime()
            scenario.onActivity { activity ->
                val c = controller(activity); c.glideZoom(bounds.maxRatio.toFloat())
                main.post(object : Runnable { override fun run() { if (c.zoomShown != way.last()) way += c.zoomShown; if (c.ui.zoomControl?.pending == true) main.postDelayed(this, 5) else arrived.countDown() } })
            }
            // DIAGNOSIS
            var outside = 0; var before = 0f; while (arrived.count > 0 && SystemClock.elapsedRealtime() < left + 20_000) { scenario.onActivity { val z = controller(it).zoomShown; if (z != before) { outside++; before = z } }; Thread.sleep(5) }
            assertTrue("Glide ends", arrived.await(20, TimeUnit.SECONDS))
            android.util.Log.i("ZoomDiagnosis", "inside=${way.size} outside=$outside ms=${SystemClock.elapsedRealtime() - left} worst_step=${way.zipWithNext { a, b -> b / a }.maxOrNull()} failures=${org.json.JSONObject(controllerDiagnostics(scenario)).getLong("failures")}")
            assertTrue("No step is a jump: $way", way.zipWithNext().all { (a, b) -> b / a < 1.25f })
            assertEquals("Glide arrives", bounds.maxRatio.toFloat(), way.last(), 0.005f); assertEquals("One direction only: $way", way.sorted(), way); assertTrue("Steps on the way: $way", way.size >= 6)
            scenario.onActivity { controller(it).glideZoom(bounds.minRatio.toFloat()) }
            await("Glide back") { it.zoomControl?.pending == false && kotlin.math.abs(it.zoom - bounds.minRatio) < 0.005 }
            scenario.onActivity {
                val json = org.json.JSONObject(controller(it).zoomDiagnostics())
                assertTrue(json.getLong("input_events") >= 315)
                assertTrue("At most one command for a picture", json.getLong("submissions") <= (SystemClock.elapsedRealtime() - began) / 30 + 1)
                assertTrue(json.getLong("coalesced_targets") >= 299)
                assertEquals(0L, json.getLong("failures"))
                InstrumentationRegistry.getInstrumentation().sendStatus(2, Bundle().apply { putString("p25_zoom", json.toString()) })
                if (initial.choices.size > 1) { controller(it).setZoom(bounds.maxRatio.toFloat()); controller(it).switchCamera() }
            }
            if (initial.choices.size > 1) {
                val fresh = await("Switch drops old zoom intent") { it.camera.preview == PreviewLifecycle.ACTIVE && it.camera.generation != token && !it.controlsBusy && it.zoomControl != null }
                assertFalse(fresh.zoomControl!!.pending)
                assertEquals(fresh.zoom.toDouble(), fresh.zoomControl!!.confirmedRatio, 0.00001)
            }
            scenario.moveToState(Lifecycle.State.CREATED)
            assertNull(state().zoomControl)
            scenario.moveToState(Lifecycle.State.RESUMED)
            await("Foreground fresh zoom control") { it.camera.preview == PreviewLifecycle.ACTIVE && !it.controlsBusy && it.zoomControl != null }
        }
    }
}
