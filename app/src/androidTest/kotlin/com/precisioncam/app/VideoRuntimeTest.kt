package com.precisioncam.app

import android.Manifest
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.VideoRepository
import com.precisioncam.core.camera.*
import com.precisioncam.core.media.MediaOutput
import com.precisioncam.core.video.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.FixMethodOrder
import org.junit.runners.MethodSorters
import org.junit.runner.RunWith

/** Execute with the guarded disposable-emulator harness, never an unsolicited owner-phone install. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class VideoRuntimeTest {
    private var probe: RuntimeThreadProbe? = null
    @JvmField @org.junit.Rule val threadProbe = object : org.junit.rules.TestWatcher() {
        override fun starting(description: org.junit.runner.Description) { probe = RuntimeThreadProbe(description.methodName) }
        override fun finished(description: org.junit.runner.Description) { probe?.close(); probe = null }
    }
    @Test fun immediateStopAndRepeatedTapsNeverStartAfterCancellation() {
        permission(Manifest.permission.CAMERA, true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            await(scenario, "Initial preview", ::ready)
            scenario.onActivity { controller(it).selectMode(CameraMode.VIDEO) }
            await(scenario, "Video preview") { ready(it) && it.camera.mode == CameraMode.VIDEO }
            repeat(3) {
                val previous = snapshot(scenario).recording.lastPublished
                scenario.onActivity { activity ->
                    val c = controller(activity)
                    c.startVideo(); c.startVideo(); c.stopVideo(); c.stopVideo(); c.pauseVideo(); c.resumeVideo()
                    assertEquals(RecordingState.FINALIZING, c.state.video.phase)
                }
                val final = await(scenario, "Cancelled preparation") { !it.camera.video.busy && !it.recording.storageBusy }
                assertTrue(final.camera.video.result is RecordingResult.Failed)
                assertEquals(previous, final.recording.lastPublished)
                assertTrue(final.camera.video.result.toString(), (final.camera.video.result as RecordingResult.Failed).error == RecordingError.CANCELLED)
                assertEquals(PreviewLifecycle.ACTIVE, final.camera.preview)
            }
        }
    }
    /** S-04: a stalled camera once left Video with no profile to bind until the process restarted. */
    @Test fun failedVideoBindsNeverLeaveVideoPermanentlyUnavailable() {
        permission(Manifest.permission.CAMERA, true)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            await(scenario, "Initial preview", ::ready)
            scenario.onActivity { controller(it).selectMode(CameraMode.VIDEO) }
            val first = await(scenario, "Video preview") { ready(it) && it.camera.mode == CameraMode.VIDEO }
            // Every profile fails with its extras and without them, and once more.
            repeat(first.recording.eligibleQualities.size * 2 + 1) { index ->
                scenario.onActivity { controller(it).run { video.bindingFailed(ui.selected!!); selectMode(CameraMode.PHOTO) } }
                await(scenario, "Photo after failure $index") { ready(it) && it.camera.mode == CameraMode.PHOTO }
                scenario.onActivity { controller(it).selectMode(CameraMode.VIDEO) }
                val again = await(scenario, "Video after failure $index") { ready(it) && it.camera.mode == CameraMode.VIDEO }
                assertNotNull("A real profile must be bound", again.recording.selectedQuality)
            }
        }
    }
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    /** The recording itself is judged here. What the app makes of it later has its own test. */
    @org.junit.Before fun recordingsStayAsTheyAre() { context.getSharedPreferences("video", android.content.Context.MODE_PRIVATE).edit().putInt("steady_choice", com.precisioncam.core.video.SteadyChoice.OFF.ordinal).commit() }
    private fun shell(command: String) = instrumentation.uiAutomation.executeShellCommand(command).use {
        java.io.FileInputStream(it.fileDescriptor).use { input -> input.readBytes().toString(Charsets.UTF_8) }
    }
    private fun permission(name: String, grant: Boolean) { shell("pm ${if (grant) "grant" else "revoke"} ${context.packageName} $name") }
    private fun controller(activity: MainActivity) = ViewModelProvider(activity)[CameraViewModel::class.java].camera
    private fun snapshot(scenario: ActivityScenario<MainActivity>): CameraUiState {
        var ui: CameraUiState? = null; scenario.onActivity { ui = controller(it).ui }; return ui!!
    }
    private fun await(scenario: ActivityScenario<MainActivity>, label: String, predicate: (CameraUiState) -> Boolean): CameraUiState {
        val end = android.os.SystemClock.elapsedRealtime() + 45_000
        var state = snapshot(scenario)
        while (android.os.SystemClock.elapsedRealtime() < end) {
            state = snapshot(scenario); if (predicate(state)) return state; Thread.sleep(100)
        }
        val runtime = Runtime.getRuntime(); var facts = ""; scenario.onActivity { facts = controller(it).zoomDiagnostics() }
        instrumentation.sendStatus(2, android.os.Bundle().apply { putString("p25_zoom", facts) })
        fail("$label zoom=${state.zoom} asked=${state.zoomControl} busy=${state.controlsBusy} notice=${state.notice} commands=$facts mode=${state.camera.mode} preview=${state.camera.preview} recovery=${state.camera.recoveryError} recording=${state.camera.video.phase} error=${state.recording.error} blockers=${state.recording.blockers} maxHeap=${runtime.maxMemory()} usedHeap=${runtime.totalMemory() - runtime.freeMemory()}"); return state
    }
    private fun ready(state: CameraUiState) = state.camera.preview == PreviewLifecycle.ACTIVE && !state.controlsBusy
    private fun clean(tokens: Set<String>, uris: Set<Uri>) {
        uris.forEach { context.contentResolver.delete(it, null, null) }
        tokens.forEach { token -> listOf("videos/$token.mp4", "video-journal/$token.json").forEach { java.io.File(context.filesDir, it).delete() } }
    }
    @Test fun silentVideoPauseResumeFinalizeAndPhotoReturnUseSeparateSessions() {
        probe?.step("ENTRY")
        permission(Manifest.permission.CAMERA, true)
        assertEquals("Harness must reset microphone permission outside instrumentation", android.content.pm.PackageManager.PERMISSION_DENIED,
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO))
        val before = java.io.File(context.filesDir, "video-journal").listFiles().orEmpty().map { it.name }.toSet()
        val uris = mutableSetOf<Uri>()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                probe?.step("PHOTO_BASELINE")
                val photo = await(scenario, "Photo baseline", ::ready)
                probe?.step("VIDEO_BIND")
                scenario.onActivity { controller(it).selectMode(CameraMode.VIDEO) }
                val video = await(scenario, "Video binding") { ready(it) && it.camera.mode == CameraMode.VIDEO }
                assertNotEquals(photo.camera.generation, video.camera.generation)
                assertNull(video.capabilities!!.baselineStillSession(com.precisioncam.core.device.OutputFormat.JPEG, video.camera.generation!!))
                assertTrue(video.capabilities.sessions.single().configuration.isBaselineVideo())
                assertFalse(video.recording.audioRequested); assertTrue(video.recording.qualities.isNotEmpty())
                assertTrue("${video.recording.stream}", video.recording.stream!!.bitRate >= 2_000_000)
                probe?.step("START")
                scenario.onActivity { controller(it).startVideo() }
                await(scenario, "Actual Recorder start") { it.camera.video.phase == RecordingState.RECORDING && it.recording.elapsedNanos > 500_000_000 }
                val generation = snapshot(scenario).camera.generation
                val current = snapshot(scenario)
                current.capabilities?.controls?.zoom?.availableFor(generation!!)?.let { range ->
                    probe?.step("ZOOM")
                    val ratio = minOf(range.maxRatio, range.minRatio + 0.25).toFloat()
                    // The screen offers the zoom only while no other control is being set, and the light may be corrected at any time.
                    var asked = false; await(scenario, "Zoom offered during recording") { asked || !it.controlsBusy && run { scenario.onActivity { activity -> controller(activity).run { if (!ui.controlsBusy) { setZoom(ratio); asked = true } } }; asked } }
                    val adjusted = await(scenario, "Zoom during recording") { !it.controlsBusy && kotlin.math.abs(it.zoom - ratio) < 0.02f }
                    assertEquals(RecordingState.RECORDING, adjusted.camera.video.phase)
                }
                if (current.capabilities?.controls?.focus?.availableFor(generation!!)?.let { it.supportsTapAf || it.supportsTapAe } == true) {
                    probe?.step("FOCUS")
                    scenario.onActivity { controller(it).centerFocus() }
                    val metered = await(scenario, "Metering during recording") { !it.controlsBusy && it.focusFeedback != FocusFeedback.WORKING }
                    assertEquals(RecordingState.RECORDING, metered.camera.video.phase)
                }
                probe?.step("TURN")
                scenario.onActivity { it.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                val before90 = snapshot(scenario).recording.elapsedNanos
                val sideways = await(scenario, "Recording goes on while the phone turns") { it.camera.video.phase == RecordingState.RECORDING && it.recording.elapsedNanos > before90 + 1_500_000_000 }
                assertEquals("Turning the phone keeps the session", generation, sideways.camera.generation)
                scenario.onActivity { assertEquals(android.content.res.Configuration.ORIENTATION_LANDSCAPE, it.resources.configuration.orientation); it.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
                probe?.step("PAUSE")
                scenario.onActivity { val c = controller(it); c.selectMode(CameraMode.PHOTO); c.switchCamera(); c.takePhoto(); c.pauseVideo() }
                val paused = await(scenario, "Native Pause") { it.camera.video.phase == RecordingState.PAUSED }
                assertEquals(CameraMode.VIDEO, paused.camera.mode); assertEquals(generation, paused.camera.generation)
                assertNull(paused.camera.photo.id)
                probe?.step("RESUME")
                scenario.onActivity { controller(it).resumeVideo() }
                await(scenario, "Native Resume") { it.camera.video.phase == RecordingState.RECORDING }
                Thread.sleep(900)
                probe?.step("STOP")
                scenario.onActivity { controller(it).stopVideo() }
                val final = await(scenario, "MP4 publication") { !it.camera.video.busy && !it.recording.storageBusy }
                assertTrue(final.camera.video.result.toString(), final.camera.video.result is RecordingResult.Published)
                val uri = (final.camera.video.result as RecordingResult.Published).media.uri.value.let(Uri::parse); uris += uri
                probe?.step("INSPECT")
                val measured = VideoRepository(context).inspect(uri)
                assertFalse(measured.hasAudio); assertTrue(measured.durationMillis > 0); assertTrue(measured.bytes > 0)
                assertNotNull(final.recording.timings!!.requestToStartMillis)
                assertNotNull(final.recording.timings!!.stopToFinalizeMillis)
                assertNotNull(final.recording.timings!!.requestToPublicationMillis)
                probe?.step("COMPOSITION")
                val profiled = await(scenario, "Saved result composition") { it.recording.timings?.savedCompositionNanos != null }
                val stages = profiled.recording.storageProfile!!.stages
                assertEquals(1, stages.getValue(VideoStorageStage.PRIVATE_INSPECTION).calls)
                for (stage in listOf(VideoStorageStage.SOURCE_HASH, VideoStorageStage.READBACK_HASH, VideoStorageStage.PROVIDER_COMMIT, VideoStorageStage.JOURNAL_ACK)) assertEquals(1, stages.getValue(stage).calls)
                // Until Android 9 the film becomes public by its name alone, and the comparison of every byte is the whole inspection.
                if (android.os.Build.VERSION.SDK_INT >= 29) assertEquals(1, stages.getValue(VideoStorageStage.DESTINATION_INSPECTION).calls)
                assertNotNull(profiled.recording.timings!!.storageQueueMillis)
                assertNotNull(profiled.recording.timings!!.acknowledgementToCompositionMillis)
                probe?.step("FRAME_DECODE")
                val decoder = MediaMetadataRetriever()
                try {
                    decoder.setDataSource(context, uri)
                    val frame = decoder.getFrameAtTime(0); assertNotNull("MP4 must actually decode", frame); frame?.recycle()
                } finally { decoder.release() }
                probe?.step("PENDING_QUERY")
                if (android.os.Build.VERSION.SDK_INT < 29) context.contentResolver.query(uri, arrayOf(android.provider.MediaStore.Video.Media.SIZE), null, null, null).use {
                    assertNotNull(it); assertTrue(it!!.moveToFirst()); assertEquals(measured.bytes, it.getLong(0))
                } else context.contentResolver.query(uri, arrayOf(android.provider.MediaStore.Video.Media.IS_PENDING), null, null, null).use {
                    assertNotNull(it); assertTrue(it!!.moveToFirst()); assertEquals(0, it.getInt(0))
                }
                android.util.Log.i("P21Video", org.json.JSONObject().put("test", "silent_publish_decode")
                    .put("duration_ms", measured.durationMillis).put("width", measured.width).put("height", measured.height)
                    .put("rotation", measured.rotation).put("bytes", measured.bytes).put("has_audio", measured.hasAudio)
                    .put("start_callback_ms", final.recording.timings!!.requestToStartMillis)
                    .put("stop_finalize_ms", final.recording.timings!!.stopToFinalizeMillis)
                    .put("finalize_storage_ms", final.recording.timings!!.finalizeToStorageResultMillis)
                    .put("publication_profile", com.precisioncam.app.feedback.VideoDiagnostics.create(profiled.recording)).toString())
                val recordedElapsed = final.recording.elapsedNanos
                probe?.step("REOPEN")
                scenario.recreate()
                val reopened = await(scenario, "Recreated Video") { ready(it) && it.camera.mode == CameraMode.VIDEO }
                assertEquals("Rebinding must not erase actual saved clip duration", recordedElapsed, reopened.recording.elapsedNanos)
                probe?.step("PHOTO_RETURN")
                scenario.onActivity { controller(it).selectMode(CameraMode.PHOTO) }
                await(scenario, "Return Photo") { ready(it) && it.camera.mode == CameraMode.PHOTO }
                scenario.onActivity { controller(it).takePhoto() }
                val saved = await(scenario, "Natural JPEG regression") { !it.captureInFlight && it.camera.photo.saving == MediaSavingState.PUBLISHED }
                saved.lastPublished?.let { uris += it }; assertTrue(saved.measurements!!.saved!!.encodedPayloadPreserved)
                probe?.step("SECOND_VIDEO")
                scenario.onActivity { controller(it).selectMode(CameraMode.VIDEO) }
                val reentered = await(scenario, "Second Video entry") { ready(it) && it.camera.mode == CameraMode.VIDEO }
                assertEquals(RecordingState.IDLE, reentered.camera.video.phase)
                assertNull(reentered.camera.video.result)
            }
        } finally {
            val added = java.io.File(context.filesDir, "video-journal").listFiles().orEmpty().filterNot { it.name in before }.map { it.name.removeSuffix(".json") }.toSet()
            clean(added, uris)
        }
    }
    @Test fun lifecycleInterruptsRecordingAndPreservesRecoverableOutputWithoutFalseSuccess() {
        permission(Manifest.permission.CAMERA, true)
        val before = java.io.File(context.filesDir, "video-journal").listFiles().orEmpty().map { it.name }.toSet()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                await(scenario, "Initial preview", ::ready)
                scenario.onActivity { controller(it).selectMode(CameraMode.VIDEO) }
                val beforeRecording = await(scenario, "Video preview") { ready(it) && it.camera.mode == CameraMode.VIDEO }
                scenario.onActivity { controller(it).startVideo() }
                await(scenario, "Recording") { it.camera.video.phase == RecordingState.RECORDING && it.recording.elapsedNanos > 1_000_000_000 }
                scenario.moveToState(Lifecycle.State.CREATED)
                val final = await(scenario, "Interrupted finalization") { !it.camera.video.busy && !it.recording.storageBusy }
                val result = final.camera.video.result as RecordingResult.Failed
                assertEquals(RecordingError.LIFECYCLE_INTERRUPTED, result.error)
                assertTrue(result.output is MediaOutput.Recoverable)
                assertTrue(final.recording.retained.isNotEmpty())
                assertEquals("Interruption must preserve previous gallery history without publishing this clip", beforeRecording.recording.lastPublished, final.recording.lastPublished)
                scenario.moveToState(Lifecycle.State.RESUMED)
                await(scenario, "Resume preview", ::ready)
                EmulatedUiEvidence.capture("video-lifecycle-recovery")
            }
        } finally {
            val added = java.io.File(context.filesDir, "video-journal").listFiles().orEmpty().filterNot { it.name in before }.map { it.name.removeSuffix(".json") }.toSet()
            clean(added, emptySet())
        }
    }
    @Test fun deniedMicrophoneDoesNotActivateAudioOrStartRecording() {
        permission(Manifest.permission.CAMERA, true)
        assertEquals("Harness must reset microphone permission outside instrumentation", android.content.pm.PackageManager.PERMISSION_DENIED,
            androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            await(scenario, "Initial preview", ::ready)
            scenario.onActivity { controller(it).setVideoAudio(true) }
            val state = snapshot(scenario)
            assertFalse(state.recording.audioRequested); assertEquals(RecordingError.AUDIO_PERMISSION_DENIED, state.recording.error)
            assertEquals(RecordingState.IDLE, state.camera.video.phase)
        }
    }
    @Test fun zzExplicitAudioOptInRecordsAnActualAudioTrack() {
        permission(Manifest.permission.CAMERA, true); permission(Manifest.permission.RECORD_AUDIO, true)
        val before = java.io.File(context.filesDir, "video-journal").listFiles().orEmpty().map { it.name }.toSet()
        val uris = mutableSetOf<Uri>()
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                await(scenario, "Initial preview", ::ready)
                scenario.onActivity { controller(it).selectMode(CameraMode.VIDEO) }
                await(scenario, "Video preview") { ready(it) && it.camera.mode == CameraMode.VIDEO }
                scenario.onActivity { controller(it).setVideoAudio(true); controller(it).startVideo() }
                await(scenario, "Audio recording") { it.camera.video.phase == RecordingState.RECORDING && it.recording.elapsedNanos > 1_000_000_000 }
                scenario.onActivity { controller(it).stopVideo() }
                val final = await(scenario, "Audio MP4") { !it.camera.video.busy && !it.recording.storageBusy }
                assertTrue(final.camera.video.result.toString(), final.camera.video.result is RecordingResult.Published)
                val result = final.camera.video.result as RecordingResult.Published
                assertTrue(result.hasAudio)
                val uri = Uri.parse(result.media.uri.value); uris += uri
                assertTrue(VideoRepository(context).inspect(uri).hasAudio)
                scenario.onActivity { controller(it).setVideoAudio(false) } // The choice is remembered, and other tests expect silence.
            }
        } finally {
            val added = java.io.File(context.filesDir, "video-journal").listFiles().orEmpty().filterNot { it.name in before }.map { it.name.removeSuffix(".json") }.toSet()
            clean(added, uris)
        }
    }
}
