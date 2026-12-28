package com.precisioncam.app

import android.Manifest
import android.content.pm.ActivityInfo
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.core.camera.PreviewLifecycle
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaboratoryUiTest {
    @Test fun sessionOptInTelemetryAndBlockedCaptureRemainTruthfulInBothOrientations() {
        assumeTrue(BuildConfig.EXPERIMENTAL_BUILD)
        val instrument = InstrumentationRegistry.getInstrumentation(); val context = instrument.targetContext
        instrument.uiAutomation.executeShellCommand("pm grant ${context.packageName} ${Manifest.permission.CAMERA}").use {
            java.io.FileInputStream(it.fileDescriptor).use { input -> input.readBytes() }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var part = "portrait"
            fun nodes(): List<AccessibilityNodeInfo> = instrument.uiAutomation.liveNodes()
            fun awaitNode(label: String, scroll: Boolean = false): AccessibilityNodeInfo {
                val end = android.os.SystemClock.elapsedRealtime() + 10_000
                while (android.os.SystemClock.elapsedRealtime() < end) {
                    val all = nodes()
                    all.firstOrNull { it.isVisibleToUser && (it.contentDescription?.toString() == label || it.text?.toString() == label || it.text?.toString()?.startsWith(label) == true) }?.let { return it }
                    if (scroll) all.lastOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    Thread.sleep(if (scroll) 400 else 150) // Let one animated page settle before inspecting or scrolling again.
                }
                var state: com.precisioncam.app.camera.CameraUiState? = null
                scenario.onActivity { state = ViewModelProvider(it)[CameraViewModel::class.java].camera.ui }
                // The harness keeps only this fixed word, so it says what a missing overlay had been waiting for.
                val gone = if (nodes().any { it.text?.toString() == "JPEG negotiating" }) "negotiating" else state?.camera?.preview.toString().lowercase()
                instrument.sendStatus(2, android.os.Bundle().apply { putString("p24_step", "$part:lab_missing_$gone") })
                val visible = nodes().filter { it.isVisibleToUser && it.packageName?.toString() == context.packageName }.mapNotNull { (it.contentDescription ?: it.text)?.toString() }.take(25)
                throw AssertionError("Missing lab UI state: $label; mode=${state?.camera?.mode}; preview=${state?.camera?.preview}; error=${state?.camera?.recoveryError}; visible=$visible")
            }
            fun click(label: String, scroll: Boolean = false) {
                // Semantics can trail an acknowledged state by a frame; wait for the action, never skip it.
                val end = android.os.SystemClock.elapsedRealtime() + 10_000
                do {
                    val action = generateSequence(awaitNode(label, scroll)) { it.parent }.take(3)
                        .firstOrNull { it.isEnabled && it.actionList.any { action -> action.id == AccessibilityNodeInfo.ACTION_CLICK } }
                    if (action != null) { assertTrue(action.performAction(AccessibilityNodeInfo.ACTION_CLICK)); UiSettle.briefly(); return }
                    Thread.sleep(100)
                } while (android.os.SystemClock.elapsedRealtime() < end)
                fail("Lab control has no action: $label")
            }
            for (orientation in listOf(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)) {
                val direction = if (orientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) "portrait" else "landscape"
                part = direction
                fun step(name: String) = instrument.sendStatus(2, android.os.Bundle().apply { putString("p24_step", "$direction:$name") })
                step("layout")
                scenario.onActivity { it.requestedOrientation = orientation }
                val end = android.os.SystemClock.elapsedRealtime() + 35_000
                var ready = false
                while (!ready && android.os.SystemClock.elapsedRealtime() < end) {
                    scenario.onActivity {
                        val state = ViewModelProvider(it)[CameraViewModel::class.java].camera.ui
                        val expected = if (orientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) android.content.res.Configuration.ORIENTATION_PORTRAIT else android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        ready = it.resources.configuration.orientation == expected && state.camera.preview == PreviewLifecycle.ACTIVE && !state.controlsBusy
                    }
                    if (!ready) Thread.sleep(100)
                }
                assertTrue("Lab preview ready in selected orientation", ready)
                if (direction == "landscape") {
                    // Turning keeps what was chosen. It is switched off here, so that this round begins like the first one.
                    step("lab_kept"); awaitNode("Bound JPEG")
                    click(context.getString(R.string.quick_settings)); click(context.getString(R.string.part_about)); click(context.getString(R.string.lab_settings), scroll = true)
                    click(context.getString(R.string.lab_enable), scroll = true); click(context.getString(R.string.close_panel))
                }
                step("settings")
                click(context.getString(R.string.quick_settings))
                click(context.getString(R.string.part_about))
                click(context.getString(R.string.lab_settings), scroll = true)
                step("lab_open")
                awaitNode(context.getString(R.string.lab_disclosure))
                assertFalse(nodes().any { it.isVisibleToUser && it.text?.toString() == context.getString(R.string.lab_open_cpu) })
                // The dialog body scrolls; in landscape these switches may start below its short viewport.
                step("lab_enable"); click(context.getString(R.string.lab_enable), scroll = true)
                step("lab_telemetry"); click(context.getString(R.string.lab_telemetry), scroll = true)
                // A click that the dialog did not take would otherwise only show later, as a missing overlay.
                step("lab_switched")
                val switched = android.os.SystemClock.elapsedRealtime() + 10_000
                while (!awaitNode(context.getString(R.string.lab_telemetry), scroll = true).isChecked) {
                    assertTrue("Lab telemetry switched on", android.os.SystemClock.elapsedRealtime() < switched); Thread.sleep(100)
                }
                click(context.getString(R.string.close_panel))
                // The overlay belongs to a running viewfinder. The step names its state, the only trace a failure leaves.
                var preview: PreviewLifecycle? = null
                scenario.onActivity { preview = ViewModelProvider(it)[CameraViewModel::class.java].camera.ui.camera.preview }
                step("lab_overlay_${preview.toString().lowercase()}")
                awaitNode("Bound JPEG")
                android.util.Log.i("P112Layout", "Lab opt-in and bound telemetry verified; orientation=$orientation")
            }
        }
    }
}
