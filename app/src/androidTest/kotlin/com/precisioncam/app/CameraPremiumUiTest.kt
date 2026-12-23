package com.precisioncam.app

import android.Manifest
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.PreviewLifecycle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real Compose/accessibility geometry and CameraX on the selected Android target; no screenshots. */
@RunWith(AndroidJUnit4::class)
class CameraPremiumUiTest {
    @Test fun compactControlsAndSettingsRemainAccessibleInPortraitAndLandscape() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} ${Manifest.permission.CAMERA}").use {
            java.io.FileInputStream(it.fileDescriptor).use { stream -> stream.readBytes() }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun snapshot(): CameraUiState {
                var state: CameraUiState? = null
                scenario.onActivity { state = ViewModelProvider(it)[CameraViewModel::class.java].camera.ui }
                return state!!
            }
            fun ready() {
                val end = android.os.SystemClock.elapsedRealtime() + 35_000
                while (android.os.SystemClock.elapsedRealtime() < end) {
                    val state = snapshot()
                    if (state.camera.preview == PreviewLifecycle.ACTIVE && !state.controlsBusy) return
                    Thread.sleep(100)
                }
                fail("Camera not ready: ${snapshot().notice}")
            }
            fun find(label: String, progress: Boolean = false, clickable: Boolean = false): AccessibilityNodeInfo {
                val end = android.os.SystemClock.elapsedRealtime() + 10_000
                while (android.os.SystemClock.elapsedRealtime() < end) {
                    val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
                    instrumentation.uiAutomation.rootInActiveWindow?.let(queue::add)
                    while (queue.isNotEmpty()) {
                        val node = queue.removeFirst()
                        if (!node.refresh()) continue
                        if ((node.contentDescription?.toString() == label || node.text?.toString() == label) && node.isVisibleToUser && (!progress || node.rangeInfo != null)) {
                            if (!clickable) return node
                            // Material text buttons expose their label as a child of the action node.
                            // Follow only the containing button, never an unrelated screen action.
                            var actionNode: AccessibilityNodeInfo? = node
                            repeat(3) {
                                actionNode?.let { candidate ->
                                    if (candidate.isVisibleToUser && candidate.isEnabled && candidate.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }) return candidate
                                    actionNode = candidate.parent
                                }
                            }
                        }
                        repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
                    }
                    Thread.sleep(100)
                }
                throw AssertionError("Missing visible UI node: $label")
            }
            fun target(label: String) {
                val minimum = (48 * context.resources.displayMetrics.density).toInt() - 2
                val deadline = android.os.SystemClock.elapsedRealtime() + 5_000
                var bounds: Rect
                do {
                    bounds = Rect().also(find(label, clickable = true)::getBoundsInScreen)
                    if (bounds.width() >= minimum && bounds.height() >= minimum) break
                    // Native idle is not the end of a Compose sheet's enter animation.
                    Thread.sleep(50)
                } while (android.os.SystemClock.elapsedRealtime() < deadline)
                assertTrue("$label width ${bounds.width()} minimum $minimum", bounds.width() >= minimum)
                assertTrue("$label height ${bounds.height()} minimum $minimum", bounds.height() >= minimum)
                val root = Rect().also { instrumentation.uiAutomation.rootInActiveWindow!!.getBoundsInScreen(it) }
                assertTrue("$label outside window", root.contains(bounds))
                android.util.Log.i("P19Layout", "$label target=${bounds.width()}x${bounds.height()}px; minimum=${minimum}px")
            }
            fun click(label: String) {
                assertTrue("$label clickable", find(label, clickable = true).performAction(AccessibilityNodeInfo.ACTION_CLICK))
                // Accessibility actions are queued to main. Observe completed dispatch before the next action.
                instrumentation.waitForIdleSync()
            }
            fun scrollSettingsTo(label: String) {
                val deadline = android.os.SystemClock.elapsedRealtime() + 8_000
                while (android.os.SystemClock.elapsedRealtime() < deadline) {
                    // Expansion and accessible scrolling are asynchronous. Inspect the actual
                    // destination after each movement rather than assuming one page reaches it.
                    Thread.sleep(400)
                    val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
                    instrumentation.uiAutomation.rootInActiveWindow?.let(queue::add)
                    var scroller: AccessibilityNodeInfo? = null
                    while (queue.isNotEmpty()) {
                        val node = queue.removeFirst()
                        if ((node.text?.toString() == label || node.contentDescription?.toString() == label) && node.isVisibleToUser) return
                        if (node.isScrollable) scroller = node
                        repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
                    }
                    scroller?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                }
                fail("Settings tray must expose its lower options by accessible scrolling")
            }
            fun partiallyScrollSheet() {
                val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
                instrumentation.uiAutomation.rootInActiveWindow?.let(queue::add)
                var body: AccessibilityNodeInfo? = null
                while (queue.isNotEmpty()) {
                    val node = queue.removeFirst()
                    if (!node.refresh()) continue
                    if (node.isScrollable && node.isVisibleToUser) { body = node; break }
                    repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
                }
                assertNotNull("The selected sheet fixture must expose its overflowing scroll body", body)
                val bounds = Rect().also(body!!::getBoundsInScreen)
                val density = context.resources.displayMetrics.density
                val start = minOf(bounds.bottom - 24 * density, bounds.top + 180 * density)
                val end = maxOf(bounds.top + 16 * density, start - 120 * density)
                val down = android.os.SystemClock.uptimeMillis()
                fun inject(action: Int, y: Float) {
                    val motion = android.view.MotionEvent.obtain(down, android.os.SystemClock.uptimeMillis(), action, bounds.exactCenterX(), y, 0)
                        .apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
                    try { assertTrue(instrumentation.uiAutomation.injectInputEvent(motion, true)) } finally { motion.recycle() }
                }
                inject(android.view.MotionEvent.ACTION_DOWN, start)
                for (step in 1..8) { Thread.sleep(25); inject(android.view.MotionEvent.ACTION_MOVE, start + (end - start) * step / 8) }
                inject(android.view.MotionEvent.ACTION_UP, end)
                instrumentation.waitForIdleSync()
            }
            for (orientation in listOf(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)) {
                scenario.onActivity { it.requestedOrientation = orientation }
                val expectedConfiguration = if (orientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) android.content.res.Configuration.ORIENTATION_PORTRAIT else android.content.res.Configuration.ORIENTATION_LANDSCAPE
                val orientationDeadline = android.os.SystemClock.elapsedRealtime() + 10_000
                var actual = 0
                while (android.os.SystemClock.elapsedRealtime() < orientationDeadline) {
                    scenario.onActivity { actual = it.resources.configuration.orientation }
                    if (actual == expectedConfiguration) break
                    Thread.sleep(100)
                }
                assertEquals(expectedConfiguration, actual)
                ready()
                target(context.getString(R.string.take_photo))
                target(context.getString(R.string.quick_settings))
                if (snapshot().choices.size > 1) target(context.getString(R.string.switch_camera))
                val previewBounds = Rect().also { find(context.getString(R.string.live_viewfinder)).getBoundsInScreen(it) }
                assertEquals(orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, previewBounds.width() > previewBounds.height())
                android.util.Log.i("P19Layout", "orientation=$expectedConfiguration; preview=${previewBounds.width()}x${previewBounds.height()}px")
                click(context.getString(R.string.quick_settings))
                val grid = find(context.getString(R.string.grid_label), clickable = true)
                assertTrue(grid.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                if (orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
                    target(context.getString(R.string.close_panel))
                    if (BuildConfig.EXPERIMENTAL_BUILD) {
                        partiallyScrollSheet()
                        target(context.getString(R.string.close_panel))
                        EmulatedUiEvidence.capture("settings-landscape-scrolled")
                    }
                }
                click(context.getString(R.string.close_panel))
                ready()
                if (orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
                    // Normal settings can fit without scrolling; Lab settings contain more
                    // options. Exercise the shared TacticalSheet header against the always-
                    // overflowing 13-mode library in both build variants, without skipping
                    // the partial-scroll or 48dp regression when settings happen to fit.
                    click("Modes")
                    find("Camera modes")
                    target(context.getString(R.string.close_panel))
                    partiallyScrollSheet()
                    target(context.getString(R.string.close_panel))
                    EmulatedUiEvidence.capture("mode-library-landscape-scrolled")
                    click(context.getString(R.string.close_panel))
                    ready()
                }
            }
            click(context.getString(R.string.quick_settings))
            scrollSettingsTo(context.getString(R.string.feedback_title))
            target(context.getString(R.string.close_panel)) // dismiss remains outside the scrolled settings body
            click(context.getString(R.string.feedback_title))
            find(context.getString(R.string.feedback_privacy))
            // Opening the draft does not launch a chooser or transmit anything.
            find(context.getString(R.string.feedback_share))
            click(context.getString(R.string.close_panel))
            val state = snapshot()
            val token = state.camera.generation!!
            val ev = state.capabilities?.controls?.exposureCompensation?.availableFor(token)
            if (ev != null && android.os.Build.VERSION.SDK_INT >= 24) {
                val focus = state.capabilities.controls.focus?.availableFor(token)
                if (focus?.let { it.supportsTapAf || it.supportsTapAe } == true) {
                    // Regression for P1.10 audit: a stationary finger must keep the
                    // contextual EV/reticle alive, then inactivity dismisses it.
                    val meteringStarted = android.os.SystemClock.elapsedRealtime()
                    click(context.getString(R.string.live_viewfinder))
                    ready()
                    android.util.Log.i("P110Layout", "Accessible metering feedback=${snapshot().focusFeedback}; notice=${snapshot().notice}; elapsedMs=${android.os.SystemClock.elapsedRealtime() - meteringStarted}")
                    val label = context.getString(R.string.ev_control)
                    val bounds = Rect().also { find(label, true).getBoundsInScreen(it) }
                    val downTime = android.os.SystemClock.uptimeMillis()
                    fun touch(action: Int) {
                        val event = android.view.MotionEvent.obtain(downTime, android.os.SystemClock.uptimeMillis(), action,
                            bounds.exactCenterX(), bounds.exactCenterY(), 0).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
                        try { assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
                    }
                    touch(android.view.MotionEvent.ACTION_DOWN)
                    try {
                        Thread.sleep(5_000)
                        find(label, true)
                    } finally { touch(android.view.MotionEvent.ACTION_UP) }
                    fun contextualEvVisible(): Boolean {
                        val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
                        instrumentation.uiAutomation.rootInActiveWindow?.let(queue::add)
                        while (queue.isNotEmpty()) {
                            val node = queue.removeFirst()
                            if (node.contentDescription?.toString() == label && node.rangeInfo != null && node.isVisibleToUser) return true
                            repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
                        }
                        return false
                    }
                    val dismissedBy = android.os.SystemClock.elapsedRealtime() + 6_500
                    while (contextualEvVisible() && android.os.SystemClock.elapsedRealtime() < dismissedBy) Thread.sleep(100)
                    assertFalse("EV must dismiss after release and inactivity", contextualEvVisible())
                    android.util.Log.i("P110Layout", "Reticle retained during 5s touch, dismissed after release/inactivity")
                }
                click(context.getString(R.string.quick_settings))
                click(context.getString(R.string.ev_control))
                val progress = find(context.getString(R.string.ev_control), true)
                assertTrue(progress.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
                    Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, ev.maxIndex.toFloat()) }))
                val acknowledgedBy = android.os.SystemClock.elapsedRealtime() + 8_000
                while (snapshot().ev != ev.maxIndex && android.os.SystemClock.elapsedRealtime() < acknowledgedBy) Thread.sleep(100)
                assertEquals("CameraX must acknowledge the UI EV command", ev.maxIndex, snapshot().ev)
                click(context.getString(R.string.ev_reset))
                val resetBy = android.os.SystemClock.elapsedRealtime() + 8_000
                while (snapshot().ev != 0 && android.os.SystemClock.elapsedRealtime() < resetBy) Thread.sleep(100)
                assertEquals(0, snapshot().ev)
            }
        }
    }
}
