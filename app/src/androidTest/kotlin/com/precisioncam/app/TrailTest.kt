package com.precisioncam.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.feedback.Trail
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** What the app remembers about its own failures: a place and a kind, and never what a message says. */
@RunWith(AndroidJUnit4::class)
class TrailTest {
    @Test fun aFailureLeavesItsPlaceAndKindButNotItsWords() {
        Trail.start(InstrumentationRegistry.getInstrumentation().targetContext); Trail.forget()
        try {
            repeat(3) { Trail.note("STORE", IllegalStateException("content://media/private/holiday|7", java.io.IOException("/sdcard/secret name.jpg"))) }
            Trail.note("CAMERA_LOST", detail = "BINDING 4")
            val report = Trail.report(); assertEquals("The same thing is counted, not repeated", 2, report.length())
            val first = report.getJSONObject(0); assertEquals("STORE", first.getString("place")); assertEquals("IOException", first.getString("error")); assertEquals(3, first.getInt("times")); assertTrue(first.getString("at"), first.getString("at").startsWith("TrailTest.kt:"))
            assertEquals("BINDING 4", report.getJSONObject(1).getString("detail"))
            assertFalse(report.toString().contains("secret")); assertFalse(report.toString().contains("holiday"))
            repeat(60) { Trail.note("PLACE_$it") }; assertEquals("Old entries make room", 40, Trail.report().length())
        } finally { Trail.forget() }
        assertEquals(0, Trail.report().length())
    }
    /** If this is handled wrongly, the app ends here and the whole run with it. */
    @Test fun aLeftoverOfAClosedCameraDoesNotEndTheApp() {
        Trail.start(InstrumentationRegistry.getInstrumentation().targetContext); Trail.forget()
        val frames = listOf("android.hardware.camera2.impl.CameraDeviceImpl" to "configureStreamsChecked", "android.hardware.camera2.impl.CameraCaptureSessionImpl\$IdleDrainListener" to "onDrained", "java.util.concurrent.ThreadPoolExecutor" to "runWorker", "java.lang.Thread" to "run")
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            pool.execute { throw SecurityException("refused").apply { stackTrace = frames.map { StackTraceElement(it.first, it.second, null, 1) }.toTypedArray() } }
            assertEquals("The pool goes on", 7, pool.submit(java.util.concurrent.Callable { 7 }).get(10, java.util.concurrent.TimeUnit.SECONDS))
            // The pool replaces its thread before the old one has reported.
            val end = System.currentTimeMillis() + 10_000; while (Trail.report().length() == 0 && System.currentTimeMillis() < end) Thread.sleep(20)
            assertEquals("CAMERA_LEFTOVER", Trail.report().getJSONObject(0).getString("place"))
        } finally { pool.shutdown(); Trail.forget() }
    }
}
