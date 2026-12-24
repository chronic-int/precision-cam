package com.precisioncam.app

import android.Manifest
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.feedback.FeedbackReport
import com.precisioncam.app.camera.PreviewResponsiveness
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreviewResponsivenessTest {
    @Test fun observePreviewWithoutTakingAPhotographOrWritingPerFrameComposeState() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.executeShellCommand("pm grant ${instrumentation.targetContext.packageName} ${Manifest.permission.CAMERA}").use {
            java.io.FileInputStream(it.fileDescriptor).use { stream -> stream.readBytes() }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val deadline = android.os.SystemClock.elapsedRealtime() + 35_000
            var metrics: PreviewResponsiveness? = null
            while (metrics == null && android.os.SystemClock.elapsedRealtime() < deadline) {
                scenario.onActivity { metrics = ViewModelProvider(it)[CameraViewModel::class.java].camera.previewResponsiveness() }
                Thread.sleep(100)
            }
            assertNotNull("Live preview performance must be observable before a shutter command", metrics)
            Thread.sleep(1_500)
            scenario.onActivity {
                val camera = ViewModelProvider(it)[CameraViewModel::class.java].camera
                assertFalse(camera.ui.captureInFlight)
                metrics = camera.previewResponsiveness()
            }
            assertNotNull(metrics)
            assertTrue(metrics!!.uiCallbackGaps.intervals > 0)
            android.util.Log.i("P110Preview", FeedbackReport.previewCadence(metrics!!).put("phase", "preview-without-shutter").toString())
        }
    }
}
