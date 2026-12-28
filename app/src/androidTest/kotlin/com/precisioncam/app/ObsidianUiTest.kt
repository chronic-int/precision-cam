package com.precisioncam.app

import android.Manifest
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.core.camera.*
import com.precisioncam.core.video.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Actual Compose semantics, bounds, input and native Recorder; only the guarded test emulator. */
@RunWith(AndroidJUnit4::class)
class ObsidianUiTest {
    private var probe: RuntimeThreadProbe? = null
    @JvmField @org.junit.Rule val threadProbe = object : org.junit.rules.TestWatcher() {
        override fun starting(description: org.junit.runner.Description) { probe = RuntimeThreadProbe(description.methodName) }
        override fun finished(description: org.junit.runner.Description) { probe?.close(); probe = null }
    }
    private var activeScenario: ActivityScenario<MainActivity>? = null
    private val instrument = InstrumentationRegistry.getInstrumentation()
    private val context = instrument.targetContext
    /** The recording itself is judged here. What the app makes of it later has its own test. */
    @org.junit.Before fun recordingsStayAsTheyAre() { context.getSharedPreferences("video", android.content.Context.MODE_PRIVATE).edit().putInt("steady_choice", com.precisioncam.core.video.SteadyChoice.OFF.ordinal).commit() }
    private fun progress(direction: String, step: String) {
        // Fixed test phases only. No UI labels, media locators or device identifiers.
        instrument.sendStatus(2, android.os.Bundle().apply { putString("p24_step", "$direction:$step") })
    }
    private fun assertReleaseProvenance(raw: String) {
        val trace = org.json.JSONArray(raw)
        var release: org.json.JSONObject? = null
        for (index in 0 until trace.length()) {
            val event = trace.getJSONObject(index)
            when (event.getString("point")) {
                "RELEASE_BEGIN" -> release = event
                "UNBIND_RETURN", "UNBIND_FAILED" -> {
                    release?.let { begin ->
                        for (field in listOf("generation", "attempt", "camera_ordinal", "mode"))
                            assertEquals("Logical release must retain original $field", begin.get(field), event.get(field))
                    }
                    release = null
                }
            }
        }
    }
    private fun failureState(value: CameraUiState, captureFailure: Boolean = true) {
        activeScenario?.onActivity { activity -> instrument.sendStatus(2, android.os.Bundle().apply { putString("p25_binding_trace", camera(activity).bindingTrace()) }) }
        val issues = org.json.JSONArray()
        activeScenario?.onActivity { activity -> camera(activity).bindingDiagnostics().forEach { issue ->
            issues.put(org.json.JSONObject().put("point", issue.point.name).put("mode", issue.mode.name)
                .put("preview", issue.preview.name).put("native_error_code", issue.nativeErrorCode ?: org.json.JSONObject.NULL))
        } }
        val json = org.json.JSONObject().put("mode", value.camera.mode.name).put("preview", value.camera.preview.name)
            .put("video_phase", value.camera.video.phase.name).put("capture_in_flight", value.captureInFlight)
            .put("io_busy", value.ioBusy).put("controls_busy", value.controlsBusy).put("video_storage_busy", value.recording.storageBusy)
            .put("foreground", value.camera.foreground).put("permission_granted", value.camera.permissionGranted)
            .put("video_error", value.recording.error?.name ?: "NONE")
            .put("video_elapsed_ms", value.recording.elapsedNanos / 1_000_000)
            .put("video_result", when (value.camera.video.result) { is RecordingResult.Published -> "PUBLISHED"; is RecordingResult.Failed -> "FAILED"; else -> "NONE" })
            .put("binding_issues", issues)
        instrument.sendStatus(2, android.os.Bundle().apply { putString("p24_runtime", json.toString()) })
        if (captureFailure) runCatching { EmulatedUiEvidence.capture("stability-failure", failureOnly = true) }
    }
    private fun shell(command: String) = instrument.uiAutomation.executeShellCommand(command).use {
        java.io.FileInputStream(it.fileDescriptor).use { stream -> stream.readBytes().toString(Charsets.UTF_8).trim() }
    }
    private fun camera(activity: MainActivity) = ViewModelProvider(activity)[CameraViewModel::class.java].camera
    private fun snapshot(scenario: ActivityScenario<MainActivity>): CameraUiState {
        var value: CameraUiState? = null; scenario.onActivity { value = camera(it).ui }; return value!!
    }
    private fun await(scenario: ActivityScenario<MainActivity>, check: (CameraUiState) -> Boolean): CameraUiState {
        val end = android.os.SystemClock.elapsedRealtime() + 40_000
        while (android.os.SystemClock.elapsedRealtime() < end) { val value = snapshot(scenario); if (check(value)) return value; Thread.sleep(100) }
        val final = snapshot(scenario); failureState(final)
        throw AssertionError("UI/runtime did not reach expected state: ${final.camera}")
    }
    private fun nodes(): List<AccessibilityNodeInfo> = instrument.uiAutomation.liveNodes()
    private fun find(label: String): AccessibilityNodeInfo {
        val end = android.os.SystemClock.elapsedRealtime() + 10_000
        while (android.os.SystemClock.elapsedRealtime() < end) {
            nodes().firstOrNull { it.isVisibleToUser && (it.contentDescription?.toString() == label || it.text?.toString() == label) }?.let { return it }
            Thread.sleep(100)
        }
        val state = activeScenario?.let(::snapshot)
        state?.let(::failureState)
        val labels = nodes().filter { it.isVisibleToUser && it.packageName?.toString() == context.packageName }
            .mapNotNull { (it.contentDescription ?: it.text)?.toString() }.take(30)
        throw AssertionError("Missing visible Compose control: $label; root=${instrument.uiAutomation.rootInActiveWindow?.packageName}; preview=${state?.camera?.preview}; video=${state?.camera?.video?.phase}; error=${state?.camera?.video?.interruption}; visible=$labels")
    }
    /** Runtime state can be acknowledged one frame before its semantics are published. A control must
     * still become actionable within the same limit as [find]; one stale frame is not a verdict. */
    private fun <T : Any> eventually(failure: String, query: () -> T?): T {
        val end = android.os.SystemClock.elapsedRealtime() + 10_000
        while (true) {
            query()?.let { return it }
            if (android.os.SystemClock.elapsedRealtime() >= end) throw AssertionError(failure)
            Thread.sleep(100)
        }
    }
    private fun click(label: String) {
        val node = eventually("No enabled action: $label") {
            generateSequence(find(label)) { it.parent }.take(3)
                .firstOrNull { it.isEnabled && it.actionList.any { action -> action.id == AccessibilityNodeInfo.ACTION_CLICK } }
        }
        assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK)); UiSettle.briefly()
    }
    private fun scrollSheetTo(label: String) {
        repeat(8) {
            val all = nodes()
            if (all.any { it.isVisibleToUser && (it.contentDescription?.toString() == label || it.text?.toString() == label) }) return
            // The sheet's body is the tallest scrolling area; the mode rail behind it is a low strip.
            all.filter { it.isScrollable && it.isVisibleToUser }.maxByOrNull { node -> Rect().also(node::getBoundsInScreen).height() }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            Thread.sleep(400)
        }
    }
    private fun modeAction(label: String) {
        val (carousel, action) = eventually("Accessible mode alternative $label") {
            find("Camera mode carousel").let { node -> node.actionList.firstOrNull { it.label?.toString() == label }?.let { node to it } }
        }
        assertTrue(carousel.performAction(action.id)); UiSettle.briefly()
    }
    private fun target(label: String): Rect {
        val minimum = (48 * context.resources.displayMetrics.density).toInt() - 2
        val deadline = android.os.SystemClock.elapsedRealtime() + 5_000
        var bounds: Rect
        do {
            bounds = Rect().also(find(label)::getBoundsInScreen)
            if (bounds.width() >= minimum && bounds.height() >= minimum && instrument.uiAutomation.rootInActiveWindow?.let { Rect().also(it::getBoundsInScreen).contains(bounds) } == true) break
            // A sheet still sliding in is cut by the window edge. Only its resting place is judged.
            Thread.sleep(50)
        } while (android.os.SystemClock.elapsedRealtime() < deadline)
        assertTrue("$label minimum target", bounds.width() >= minimum && bounds.height() >= minimum)
        val root = Rect().also(instrument.uiAutomation.rootInActiveWindow!!::getBoundsInScreen)
        assertTrue("$label clipped by window", root.contains(bounds)); return bounds
    }
    private fun actionEnabled(label: String): Boolean {
        val labelNode = find(label)
        // A static label can remain enabled inside a disabled clickable tab.
        // Test the actual action ancestor, as the click helper does.
        return generateSequence(labelNode) { it.parent }.take(4)
            .firstOrNull { it.isClickable || it.actionList.any { action -> action.id == AccessibilityNodeInfo.ACTION_CLICK } }?.isEnabled ?: false
    }
    private fun ready(value: CameraUiState) = value.camera.preview == PreviewLifecycle.ACTIVE && !value.controlsBusy
    private fun orient(scenario: ActivityScenario<MainActivity>, orientation: Int) {
        scenario.onActivity { it.requestedOrientation = orientation }
        val expected = if (orientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) android.content.res.Configuration.ORIENTATION_PORTRAIT else android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val end = android.os.SystemClock.elapsedRealtime() + 10_000
        while (android.os.SystemClock.elapsedRealtime() < end) {
            var actual = 0; scenario.onActivity { actual = it.resources.configuration.orientation }
            if (actual == expected) return
            Thread.sleep(100)
        }
        fail("Requested orientation was not applied")
    }

    @Test fun carouselCapsuleRecordingAndSheetsStayTruthfulInBothOrientations() {
        shell("pm grant ${context.packageName} ${Manifest.permission.CAMERA}")
        val generated = mutableSetOf<android.net.Uri>()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                activeScenario = scenario
                // This test follows the live session itself; processed photos have their own test and leave extra files.
                scenario.onActivity { camera(it).selectProfile(com.precisioncam.core.processing.PhotoProfile.NATURAL) }
                for (orientation in listOf(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)) {
                    val direction = if (orientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) "portrait" else "landscape"
                    progress(direction, "layout")
                    orient(scenario, orientation)
                    val first = await(scenario, ::ready)
                    // All primary destinations must have a complete pointer target;
                    // custom TalkBack actions alone do not fix a clipped landscape rail.
                    target("Photo"); target("Video"); target("Modes")
                    assertTrue("A failed Video bind must retain explicit Photo navigation", com.precisioncam.app.ui.navigationEnabled(first.copy(camera = first.camera.copy(mode = CameraMode.VIDEO, preview = PreviewLifecycle.ERROR))))
                    val preview = Rect().also(find(context.getString(R.string.live_viewfinder))::getBoundsInScreen)
                    val shutter = target(context.getString(R.string.take_photo))
                    val capsule = target(context.getString(R.string.quick_settings))
                    // An upright picture reaches both sides of the screen; on a short one the controls may stand on it, but never on each other.
                    if (orientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                        val window = Rect().also(instrument.uiAutomation.rootInActiveWindow!!::getBoundsInScreen)
                        assertTrue("No borders beside the picture: $preview in $window", kotlin.math.abs(preview.width() - window.width()) <= 2)
                    } else {
                        assertFalse("Static shutter must not occlude preview", Rect.intersects(preview, shutter))
                        assertFalse("Capsule must not occlude preview", Rect.intersects(preview, capsule))
                    }
                    assertFalse("Shutter and capsule must stay apart", Rect.intersects(shutter, capsule))
                    val quick = target(context.getString(R.string.quick_options))
                    assertFalse("Options must not cover the shutter", Rect.intersects(quick, shutter)); assertFalse("Options must not cover the capsule", Rect.intersects(quick, capsule))
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        progress(direction, "photo")
                        val previousPhoto = snapshot(scenario).lastPublished
                        click(context.getString(R.string.take_photo))
                        val photo = await(scenario) { !it.captureInFlight && !it.ioBusy && it.lastPublished != previousPhoto && it.lastPublished != null }
                        generated += photo.lastPublished!!
                    }
                    EmulatedUiEvidence.capture("photo-$direction")
                    progress(direction, "settings")
                    click(context.getString(R.string.quick_settings))
                    target(context.getString(R.string.close_panel))
                    click(context.getString(R.string.grid_label)); click(context.getString(R.string.close_panel))
                    assertEquals("Decorative settings must not rebind", first.camera.generation, snapshot(scenario).camera.generation)
                    progress(direction, "video_bind")
                    modeAction("Switch to Video")
                    val videoReady = await(scenario) { ready(it) && it.camera.mode == CameraMode.VIDEO }
                    assertNotEquals("An automatic rebind is not an explicit preference", QualitySelectionReason.EXPLICIT, videoReady.recording.qualityReason)
                    click("Record silent video")
                    progress(direction, "recording")
                    await(scenario) { it.camera.video.phase == RecordingState.RECORDING && it.recording.elapsedNanos > 500_000_000 }
                    assertFalse("Mode navigation must be disabled while recording", find("Camera mode carousel").actionList.any { it.label?.toString()?.startsWith("Switch to") == true })
                    val semanticsDeadline = android.os.SystemClock.elapsedRealtime() + 3_000
                    while (actionEnabled("Photo") && android.os.SystemClock.elapsedRealtime() < semanticsDeadline) Thread.sleep(50)
                    assertFalse("Photo tab action must describe its disabled state", actionEnabled("Photo"))
                    assertFalse("Settings must not cover Stop", find(context.getString(R.string.quick_settings)).isEnabled)
                    EmulatedUiEvidence.capture("video-recording-$direction")
                    progress(direction, "pause")
                    target("Stop recording"); click("Pause")
                    await(scenario) { it.camera.video.phase == RecordingState.PAUSED }
                    EmulatedUiEvidence.capture("video-paused-$direction")
                    progress(direction, "resume")
                    click("Resume"); await(scenario) { it.camera.video.phase == RecordingState.RECORDING }
                    click("Stop recording")
                    progress(direction, "finalize")
                    val finalized = await(scenario) { !it.camera.video.busy && !it.recording.storageBusy }
                    assertTrue(finalized.camera.video.result.toString(), finalized.camera.video.result is RecordingResult.Published)
                    generated += android.net.Uri.parse((finalized.camera.video.result as RecordingResult.Published).media.uri.value)
                    target("Review video")
                    EmulatedUiEvidence.capture("video-finalized-$direction")
                    progress(direction, "photo_return")
                    modeAction("Switch to Photo"); await(scenario) { ready(it) && it.camera.mode == CameraMode.PHOTO }
                    target(context.getString(R.string.take_photo))
                    progress(direction, "catalog")
                    modeAction("Open camera modes")
                    find("Camera modes"); find(context.getString(R.string.mode_active)); find(context.getString(R.string.mode_switch))
                    assertFalse("Route implementation is not session evidence", nodes().any { it.text?.toString() == "Session required" })
                    EmulatedUiEvidence.capture("mode-library-$direction")
                    progress(direction, "every_mode")
                    // Everything in the catalogue leads to a working mode, also what starts below the fold of a low screen.
                    scrollSheetTo(context.getString(R.string.mode_document)); click(context.getString(R.string.mode_document))
                    val document = await(scenario) { ready(it) && it.shownMode == CameraMode.DOCUMENT }
                    assertEquals("A photo mode needs no other session", CameraMode.PHOTO, document.camera.mode)
                    target(context.getString(R.string.take_photo)); target("Photo"); target("Video"); target("Modes")
                    modeAction("Switch to Photo"); await(scenario) { ready(it) && it.shownMode == CameraMode.PHOTO }
                }
                scenario.onActivity { assertReleaseProvenance(camera(it).bindingTrace()) }
                failureState(snapshot(scenario), captureFailure = false)
            }
        } finally { generated.forEach { context.contentResolver.delete(it, null, null) } }
    }

    @Test fun quickOptionsChangeTheShapeOfTheStoredPhoto() {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        shell("pm grant ${context.packageName} ${Manifest.permission.CAMERA}")
        val generated = mutableSetOf<android.net.Uri>()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                activeScenario = scenario
                scenario.onActivity { camera(it).selectProfile(com.precisioncam.core.processing.PhotoProfile.NATURAL); camera(it).selectFormat(PhotoFormat.CLASSIC) }
                orient(scenario, ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
                val first = await(scenario, ::ready)
                for ((name, ratio) in listOf("1:1" to 1.0, "16:9" to 16.0 / 9)) {
                    click(context.getString(R.string.quick_options)); target(name); click(name)
                    assertEquals("A format needs no other session", first.camera.generation, snapshot(scenario).camera.generation)
                    EmulatedUiEvidence.capture(if (name == "1:1") "quick-options-square" else "quick-options-wide")
                    click(context.getString(R.string.quick_close))
                    val preview = Rect().also(find(context.getString(R.string.live_viewfinder))::getBoundsInScreen)
                    if (name == "1:1") assertEquals("Square viewfinder", preview.width().toDouble(), preview.height().toDouble(), 3.0)
                    val before = snapshot(scenario).lastPublished
                    click(context.getString(R.string.take_photo))
                    val uri = await(scenario) { !it.captureInFlight && !it.ioBusy && it.lastPublished != before && it.lastPublished != null }.lastPublished!!.also { generated += it }
                    val size = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri).use { android.graphics.BitmapFactory.decodeStream(it, null, size) }
                    assertEquals("$name in the stored photo ${size.outWidth} x ${size.outHeight}", ratio, maxOf(size.outWidth, size.outHeight).toDouble() / minOf(size.outWidth, size.outHeight), 0.02)
                }
            }
        } finally {
            activeScenario = null
            ActivityScenario.launch(MainActivity::class.java).use { scenario -> scenario.onActivity { camera(it).selectFormat(PhotoFormat.CLASSIC) } }
            generated.forEach { context.contentResolver.delete(it, null, null) }
        }
    }

    @Test fun doubleFontScaleKeepsShutterAndSheetDismissAccessible() {
        val original = shell("settings get system font_scale").takeIf { it.matches(Regex("[0-9.]+")) } ?: "1.0"
        shell("pm grant ${context.packageName} ${Manifest.permission.CAMERA}")
        try {
            shell("settings put system font_scale 2.0")
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                activeScenario = scenario
                for (orientation in listOf(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)) {
                    orient(scenario, orientation)
                    await(scenario, ::ready)
                    target("Photo"); target("Video"); target("Modes")
                    target(context.getString(R.string.take_photo)); target(context.getString(R.string.quick_settings))
                    click(context.getString(R.string.quick_settings)); target(context.getString(R.string.close_panel))
                    click(context.getString(R.string.close_panel))
                }
            }
        } finally { shell("settings put system font_scale $original") }
    }
}
