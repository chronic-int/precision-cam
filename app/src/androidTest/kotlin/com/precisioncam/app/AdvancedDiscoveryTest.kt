package com.precisioncam.app

import android.Manifest
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdvancedDiscoveryTest {
    @Test fun actualPerCameraQueriesStayDistinctFromSessionAndControlVerification() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val context = instrument.targetContext
        instrument.uiAutomation.executeShellCommand("pm grant ${context.packageName} ${Manifest.permission.CAMERA}").use {
            java.io.FileInputStream(it.fileDescriptor).use { input -> input.readBytes() }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun snapshot(): CameraUiState { var value: CameraUiState? = null; scenario.onActivity { value = ViewModelProvider(it)[CameraViewModel::class.java].camera.ui }; return value!! }
            fun ready(previous: SessionGeneration? = null): CameraUiState {
                val end = android.os.SystemClock.elapsedRealtime() + 40_000
                while (android.os.SystemClock.elapsedRealtime() < end) {
                    val ui = snapshot()
                    if (ui.camera.preview == PreviewLifecycle.ACTIVE && !ui.controlsBusy && ui.extensions?.generation == ui.camera.generation && ui.professional?.generation == ui.camera.generation && ui.camera.generation != previous) return ui
                    Thread.sleep(100)
                }
                throw AssertionError("No current advanced capability inventory")
            }
            fun check(ui: CameraUiState) {
                val generation = ui.camera.generation!!
                assertEquals(OemExtension.entries.toSet(), ui.extensions!!.observations.keys)
                assertFalse(ui.extensions.observations.values.any { it.availability == ExtensionAvailability.QUERY_FAILED })
                assertTrue(ui.extensions.observations.values.all { it.generation == generation && it.origin == EvidenceOrigin.DEVICE_OBSERVATION })
                assertNotNull(ui.capabilities!!.baselineStillSession(OutputFormat.JPEG, generation))
                for (feature in listOf(Feature.NIGHT_EXTENSION, Feature.PORTRAIT_EXTENSION, Feature.HDR_EXTENSION)) assertFalse(ui.capabilities.supports(feature, generation))
                assertNull("A characteristics range is not verified manual execution", ui.capabilities.controls.manualExposure?.availableFor(generation))
                android.util.Log.i("P23Capabilities", org.json.JSONObject().put("oem", org.json.JSONObject(ui.extensions.observations.mapKeys { it.key.name }.mapValues { it.value.availability.name }))
                    .put("manual_exposure_advertised", ui.professional!!.manualExposure != null).put("raw_size_count", ui.professional.rawSizes.size).toString())
            }
            val rear = ready(); check(rear)
            if (rear.choices.size > 1) {
                scenario.onActivity { ViewModelProvider(it)[CameraViewModel::class.java].camera.switchCamera() }
                val other = ready(rear.camera.generation); check(other)
                assertNotEquals(rear.camera.generation!!.cameraId, other.camera.generation!!.cameraId)
                assertNull(rear.extensions!!.observation(OemExtension.NIGHT, other.camera.generation!!))
            }
        }
    }
}
