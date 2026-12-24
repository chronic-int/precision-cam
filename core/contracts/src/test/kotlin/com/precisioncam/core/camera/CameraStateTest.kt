package com.precisioncam.core.camera

import com.precisioncam.core.media.*
import com.precisioncam.core.ContractFixtures as F
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.*
import org.junit.Assert.*
import org.junit.Test

class CameraStateTest {
    @Test fun `unavailable Video permits explicit return to Photo without granting old session evidence`() {
        val failed = active().copy(mode = CameraMode.VIDEO, preview = PreviewLifecycle.ERROR)
        val photo = step(failed, CameraEvent.ModeRequested(CameraMode.PHOTO))
        assertEquals(PreviewLifecycle.SUSPENDED, photo.preview)
        assertEquals(CameraMode.PHOTO, photo.mode)
        assertNotEquals(failed.generation, photo.generation)
        rejected(photo, CameraEvent.Shutter("not-bound-yet"))
    }
    @Test fun `stop during start rejects late callbacks and repeated actions`() {
        var state = step(active().copy(mode = CameraMode.VIDEO), CameraEvent.VideoStartRequested("race"))
        state = step(state, CameraEvent.VideoStopRequested)
        for (event in listOf(CameraEvent.VideoStarted("race"), CameraEvent.VideoPaused("race"), CameraEvent.VideoResumed("race"),
            CameraEvent.VideoStopRequested, CameraEvent.VideoStartRequested("second"), CameraEvent.ModeRequested(CameraMode.PHOTO))) rejected(state, event)
        state = step(state, CameraEvent.VideoFinalized("race", RecordingResult.Failed(RecordingError.CANCELLED)))
        val photo = step(state, CameraEvent.ModeRequested(CameraMode.PHOTO))
        val reentered = step(photo, CameraEvent.ModeRequested(CameraMode.VIDEO))
        assertEquals(RecordingState.IDLE, reentered.video.phase)
        assertNull(reentered.video.result)
    }
    @Test fun `pause resume ordering cannot revive a finalizing or disconnected clip`() {
        var state = step(step(active().copy(mode = CameraMode.VIDEO), CameraEvent.VideoStartRequested("order")), CameraEvent.VideoStarted("order"))
        rejected(state, CameraEvent.VideoResumed("order"))
        state = step(state, CameraEvent.VideoPaused("order"))
        rejected(state, CameraEvent.VideoPaused("order"))
        state = step(state, CameraEvent.VideoResumed("order"))
        for (failure in listOf(CameraEvent.Backgrounded, CameraEvent.PermissionRevoked, CameraEvent.CameraFailed(CameraError.CAMERA_DISCONNECTED),
            CameraEvent.VideoInterrupted("order", RecordingError.AUDIO_PERMISSION_DENIED), CameraEvent.CameraFailed(CameraError.STORAGE_FULL), CameraEvent.CriticalThermal)) {
            val interrupted = step(state, failure)
            assertEquals(RecordingState.FINALIZING, interrupted.video.phase)
            rejected(interrupted, CameraEvent.VideoPaused("order"))
            rejected(interrupted, CameraEvent.VideoResumed("order"))
        }
    }
    @Test fun `restored preview does not erase a failed photograph before the next shutter`() {
        val failed = step(exposing(), CameraEvent.PhotoFailed("photo-1", CameraError.CAPTURE_FAILED))
        var recovered = step(step(failed, CameraEvent.CameraFailed(CameraError.CAPTURE_FAILED)), CameraEvent.Retry)
        val current = recovered.generation!!
        recovered = step(step(recovered, CameraEvent.ProbeCompleted(current)), CameraEvent.PreviewStarted(current))
        assertEquals(PreviewLifecycle.ACTIVE, recovered.preview)
        assertTrue(recovered.photo.outcome is CaptureOutcome.Failed)
        assertFalse(recovered.photo.busy)
        val next = step(recovered, CameraEvent.Shutter("photo-2"))
        assertEquals(ExposureState.EXPOSING, next.photo.exposure)
        assertNull(next.photo.outcome)
    }
    @Test fun `surface replacement invalidates callbacks but preserves acquired saving`() {
        val state = saving()
        val transition = CameraReducer.reduce(state, CameraEvent.SessionInvalidated(com.precisioncam.core.device.InvalidationReason.SURFACE_RECREATED)) as CameraTransition.Accepted
        assertEquals(PreviewLifecycle.SUSPENDED, transition.state.preview)
        assertTrue(transition.state.foreground)
        assertEquals(MediaSavingState.WRITING, transition.state.photo.saving)
        assertNotEquals(state.generation, transition.state.generation)
        rejected(transition.state, CameraEvent.PreviewStarted(state.generation!!))
    }
    @Test fun `camera switch cannot interrupt an in-flight photograph`() {
        rejected(exposing(), CameraEvent.SessionInvalidated(com.precisioncam.core.device.InvalidationReason.CAMERA_SWITCH))
        rejected(saving(), CameraEvent.SessionInvalidated(com.precisioncam.core.device.InvalidationReason.CAMERA_SWITCH))
    }
    @Test fun `explicit user recovery grants only a fresh bounded attempt`() {
        val failed = step(step(step(active(), CameraEvent.CameraFailed(CameraError.BIND_FAILED)), CameraEvent.Retry), CameraEvent.CameraFailed(CameraError.BIND_FAILED))
        rejected(failed, CameraEvent.Retry)
        val restarted = step(failed, CameraEvent.UserRetry)
        assertEquals(1, restarted.retriesRemaining)
        assertEquals(PreviewLifecycle.DISCOVERING, restarted.preview)
        assertNotEquals(failed.generation, restarted.generation)
    }
    @Test fun `explicit user retry cannot bypass permission or thermal lockout`() {
        rejected(step(active(), CameraEvent.PermissionRevoked), CameraEvent.UserRetry)
        rejected(step(step(active(), CameraEvent.CriticalThermal), CameraEvent.CameraFailed(CameraError.BIND_FAILED)), CameraEvent.UserRetry)
    }
    @Test fun `no accessible camera is a typed recoverable failure not an invented capability`() {
        val opened = step(CameraState(), CameraEvent.Open(true, F.generation))
        val failed = step(opened, CameraEvent.CameraFailed(CameraError.NO_CAMERA))
        assertEquals(CameraError.NO_CAMERA, failed.recoveryError)
        assertEquals(PreviewLifecycle.ERROR, failed.preview)
        rejected(failed, CameraEvent.Shutter("no-camera"))
    }
    private val photo = PublishedMedia(MediaUri("content://media/images/1"), MediaKind.PHOTO)
    private val video = PublishedMedia(MediaUri("content://media/video/1"), MediaKind.VIDEO)
    private fun step(state: CameraState, event: CameraEvent) = (CameraReducer.reduce(state, event) as CameraTransition.Accepted).state
    private fun active(): CameraState = listOf(CameraEvent.Open(true, F.generation), CameraEvent.ProbeCompleted(F.generation), CameraEvent.PreviewStarted(F.generation))
        .fold(CameraState()) { state, event -> step(state, event) }
    private fun exposing() = step(active(), CameraEvent.Shutter("photo-1"))
    private fun acquired(processing: Boolean = false) = step(exposing(), CameraEvent.ExposureCompleted("photo-1", processing))
    private fun saving() = step(acquired(), CameraEvent.SaveStarted("photo-1"))
    private fun recording() = step(step(active().copy(mode = CameraMode.VIDEO), CameraEvent.VideoStartRequested("video-1")), CameraEvent.VideoStarted("video-1"))
    private fun rejected(state: CameraState, event: CameraEvent) = assertTrue(CameraReducer.reduce(state, event) is CameraTransition.Rejected)

    @Test fun `denial blocks preview and shutter until a granted open`() {
        val denied = step(CameraState(), CameraEvent.Open(false, F.generation))
        assertEquals(PreviewLifecycle.AWAITING_PERMISSION, denied.preview)
        rejected(denied, CameraEvent.Shutter("p"))
        rejected(denied, CameraEvent.PreviewStarted(F.generation))
        assertEquals(PreviewLifecycle.DISCOVERING, step(denied, CameraEvent.Open(true, F.generation)).preview)
    }
    @Test fun `exposure completion preserves preview and does not publish media`() {
        val state = acquired(true)
        assertEquals(PreviewLifecycle.ACTIVE, state.preview)
        assertEquals(ExposureState.COMPLETE, state.photo.exposure)
        assertEquals(ProcessingState.RUNNING, state.photo.processing)
        assertNull(state.photo.outcome)
    }
    @Test fun `processing and saving are distinct and preserve live preview`() {
        val processed = step(acquired(true), CameraEvent.ProcessingCompleted("photo-1", AppliedProcessing(PhotoProfile.PRECISION_ADAPTIVE, "fixture", 1)))
        val state = step(processed, CameraEvent.SaveStarted("photo-1"))
        assertEquals(PreviewLifecycle.ACTIVE, state.preview)
        assertEquals(MediaSavingState.WRITING, state.photo.saving)
        assertNull(state.photo.outcome)
    }
    @Test fun `publication is emitted only after save begins`() {
        rejected(acquired(), CameraEvent.MediaPublished("photo-1", photo))
        val state = step(saving(), CameraEvent.MediaPublished("photo-1", photo))
        assertTrue(state.photo.outcome is CaptureOutcome.Published)
        assertFalse(state.photo.busy)
        assertEquals(PreviewLifecycle.ACTIVE, state.preview)
    }
    @Test fun `stale and out of order capture callbacks are rejected`() {
        rejected(exposing(), CameraEvent.ExposureCompleted("old-photo", true))
        rejected(exposing(), CameraEvent.SaveStarted("photo-1"))
        rejected(acquired(true), CameraEvent.SaveStarted("photo-1"))
        rejected(saving(), CameraEvent.MediaPublished("old-photo", photo))
    }
    @Test fun `duplicate shutter and reused completed operation ID are rejected`() {
        rejected(exposing(), CameraEvent.Shutter("another-photo"))
        val completed = step(saving(), CameraEvent.MediaPublished("photo-1", photo))
        rejected(completed, CameraEvent.Shutter("photo-1"))
        assertEquals(ExposureState.EXPOSING, step(completed, CameraEvent.Shutter("photo-2")).photo.exposure)
    }
    @Test fun `private retention is visible but never gallery publication`() {
        val retained = RecoverableMedia("private-photo", MediaKind.PHOTO, RetentionLocation.APP_PRIVATE_DURABLE, true)
        val state = step(saving(), CameraEvent.MediaRetained("photo-1", retained))
        assertTrue(state.photo.outcome is CaptureOutcome.Retained)
        assertEquals(MediaSavingState.RECOVERABLE, state.photo.saving)
        assertFalse(state.photo.busy)
    }
    @Test fun `backgrounding cancels exposure but preserves independent saving`() {
        val interrupted = CameraReducer.reduce(exposing(), CameraEvent.Backgrounded) as CameraTransition.Accepted
        assertTrue(interrupted.effects.contains(CameraEffect.CANCEL_EXPOSURE))
        assertEquals(ExposureState.FAILED, interrupted.state.photo.exposure)
        val backgroundSave = step(saving(), CameraEvent.Backgrounded)
        assertEquals(PreviewLifecycle.SUSPENDED, backgroundSave.preview)
        assertEquals(MediaSavingState.WRITING, backgroundSave.photo.saving)
        assertTrue(step(backgroundSave, CameraEvent.MediaPublished("photo-1", photo)).photo.outcome is CaptureOutcome.Published)
    }
    @Test fun `background processing can complete without claiming a live preview`() {
        val state = step(acquired(true), CameraEvent.Backgrounded)
        val processed = step(state, CameraEvent.ProcessingCompleted("photo-1", AppliedProcessing(PhotoProfile.NATURAL)))
        assertEquals(PreviewLifecycle.SUSPENDED, processed.preview)
        assertEquals(MediaSavingState.WRITING, step(processed, CameraEvent.SaveStarted("photo-1")).photo.saving)
    }
    @Test fun `video cannot begin during an in-flight photo operation`() {
        for (state in listOf(exposing(), acquired(true), saving())) rejected(state.copy(mode = CameraMode.VIDEO), CameraEvent.VideoStartRequested("video-1"))
    }
    @Test fun `photo is blocked throughout video start recording and finalization`() {
        val starting = step(active().copy(mode = CameraMode.VIDEO), CameraEvent.VideoStartRequested("video-1"))
        for (state in listOf(starting, recording(), step(recording(), CameraEvent.VideoStopRequested))) rejected(state, CameraEvent.Shutter("photo-1"))
    }
    @Test fun `video stop enters finalization before publication`() {
        val state = step(recording(), CameraEvent.VideoStopRequested)
        assertEquals(RecordingState.FINALIZING, state.video.phase)
        assertNull(state.video.result)
        assertEquals(PreviewLifecycle.ACTIVE, state.preview)
        rejected(state, CameraEvent.VideoStarted("video-1"))
    }
    @Test fun `background video finalizes before camera release`() {
        val interrupted = CameraReducer.reduce(recording(), CameraEvent.Backgrounded) as CameraTransition.Accepted
        assertEquals(setOf(CameraEffect.INVALIDATE_CAPABILITIES, CameraEffect.FINALIZE_VIDEO), interrupted.effects)
        assertEquals(RecordingError.LIFECYCLE_INTERRUPTED, interrupted.state.video.interruption)
        val finalized = CameraReducer.reduce(interrupted.state, CameraEvent.VideoFinalized("video-1", RecordingResult.Published(video, false))) as CameraTransition.Accepted
        assertEquals(setOf(CameraEffect.RELEASE_CAMERA), finalized.effects)
        assertEquals(PreviewLifecycle.SUSPENDED, finalized.state.preview)
    }
    @Test fun `repeated background while finalizing never requests a second finalization`() {
        val interrupted = step(recording(), CameraEvent.Backgrounded)
        val repeated = CameraReducer.reduce(interrupted, CameraEvent.Backgrounded) as CameraTransition.Accepted
        assertFalse(repeated.effects.contains(CameraEffect.FINALIZE_VIDEO))
        assertFalse(repeated.effects.contains(CameraEffect.RELEASE_CAMERA))
    }
    @Test fun `permission revocation invalidates capabilities and still access`() {
        val revoked = CameraReducer.reduce(active(), CameraEvent.PermissionRevoked) as CameraTransition.Accepted
        assertTrue(revoked.effects.contains(CameraEffect.INVALIDATE_CAPABILITIES))
        assertFalse(revoked.state.permissionGranted)
        assertEquals(PreviewLifecycle.AWAITING_PERMISSION, revoked.state.preview)
        rejected(revoked.state, CameraEvent.Shutter("p"))
    }
    @Test fun `permission loss during recording uses typed interruption and defers release`() {
        val revoked = CameraReducer.reduce(recording(), CameraEvent.PermissionRevoked) as CameraTransition.Accepted
        assertEquals(RecordingError.CAMERA_PERMISSION_REVOKED, revoked.state.video.interruption)
        assertTrue(revoked.effects.contains(CameraEffect.FINALIZE_VIDEO))
        assertFalse(revoked.effects.contains(CameraEffect.RELEASE_CAMERA))
    }
    @Test fun `critical thermal stops optional work and blocks reopening until recovery`() {
        val interrupted = CameraReducer.reduce(acquired(true), CameraEvent.CriticalThermal) as CameraTransition.Accepted
        assertTrue(interrupted.effects.contains(CameraEffect.CANCEL_OPTIONAL_PROCESSING))
        rejected(interrupted.state, CameraEvent.Open(true, interrupted.state.generation!!))
        val recovered = step(interrupted.state, CameraEvent.ThermalRecovered)
        assertEquals(PreviewLifecycle.DISCOVERING, step(recovered, CameraEvent.Open(true, recovered.generation!!)).preview)
    }
    @Test fun `camera retry is bounded and never races video finalization`() {
        val failed = step(active(), CameraEvent.CameraFailed(CameraError.BIND_FAILED))
        val retried = step(failed, CameraEvent.Retry)
        val failedAgain = step(retried, CameraEvent.CameraFailed(CameraError.BIND_FAILED))
        assertEquals(RecoveryState.USER_ACTION_REQUIRED, failedAgain.recovery)
        rejected(failedAgain, CameraEvent.Retry)
        rejected(step(recording(), CameraEvent.CameraFailed(CameraError.CAMERA_BUSY)), CameraEvent.Retry)
    }
    @Test fun `stale recorder finalization cannot release another session`() {
        rejected(step(recording(), CameraEvent.VideoStopRequested), CameraEvent.VideoFinalized("old-video", RecordingResult.Published(video, true)))
    }
    @Test fun `permission events do not erase a critical thermal block`() {
        val hot = step(active(), CameraEvent.CriticalThermal)
        val revoked = step(hot, CameraEvent.PermissionRevoked)
        assertTrue(revoked.thermalBlocked)
        rejected(revoked, CameraEvent.Open(true, revoked.generation!!))
        assertEquals(PreviewLifecycle.DISCOVERING, step(step(revoked, CameraEvent.ThermalRecovered), CameraEvent.Open(true, revoked.generation)).preview)
    }
    @Test fun `photo failures do not imply stopped preview`() {
        val failed = step(saving(), CameraEvent.PhotoFailed("photo-1", CameraError.STORAGE_FULL))
        assertEquals(PreviewLifecycle.ACTIVE, failed.preview)
        assertEquals(CaptureOutcome.Failed(CameraError.STORAGE_FULL), failed.photo.outcome)
    }
    @Test fun `preview callbacks cannot activate a stale bind generation`() {
        val suspended = step(active(), CameraEvent.Backgrounded)
        val resumed = step(suspended, CameraEvent.Open(true, suspended.generation!!))
        rejected(resumed, CameraEvent.ProbeCompleted(F.generation))
        val binding = step(resumed, CameraEvent.ProbeCompleted(resumed.generation!!))
        rejected(binding, CameraEvent.PreviewStarted(F.generation))
        assertEquals(PreviewLifecycle.ACTIVE, step(binding, CameraEvent.PreviewStarted(binding.generation!!)).preview)
    }
    @Test fun `a revoked generation cannot be revived by reopening it`() {
        val revoked = step(active(), CameraEvent.PermissionRevoked)
        rejected(revoked, CameraEvent.Open(true, F.generation))
        assertEquals(CameraError.PERMISSION_REVOKED, revoked.recoveryError)
    }
    @Test fun `process nonces cannot be replaced inside a live coordinator`() {
        val suspended = step(active(), CameraEvent.Backgrounded)
        rejected(suspended, CameraEvent.Open(true, F.generation.copy(processNonce = "old-process", number = 100)))
    }
    @Test fun `switching camera requires a new process-wide generation number`() {
        val suspended = step(active(), CameraEvent.Backgrounded)
        val current = suspended.generation!!
        rejected(suspended, CameraEvent.Open(true, current.copy(cameraId = "unit-front")))
        val next = current.copy(cameraId = "unit-front", number = current.number + 1)
        assertEquals(next, step(suspended, CameraEvent.Open(true, next)).generation)
    }
    @Test fun `generic permission failure cannot enable a camera retry without a grant`() {
        val failed = step(active(), CameraEvent.CameraFailed(CameraError.PERMISSION_REVOKED))
        assertFalse(failed.permissionGranted)
        assertEquals(PreviewLifecycle.AWAITING_PERMISSION, failed.preview)
        rejected(failed, CameraEvent.Retry)
    }
    @Test fun `generic thermal failure takes the same conservative shutdown path`() {
        val failed = step(recording(), CameraEvent.CameraFailed(CameraError.THERMAL_LIMIT))
        assertTrue(failed.thermalBlocked)
        assertEquals(RecordingError.THERMAL_CRITICAL, failed.video.interruption)
        assertEquals(RecordingState.FINALIZING, failed.video.phase)
        rejected(failed, CameraEvent.Retry)
    }

    @Test fun `camera error after critical thermal cannot reopen through retry`() {
        val hot = step(active(), CameraEvent.CriticalThermal)
        val failed = step(hot, CameraEvent.CameraFailed(CameraError.BIND_FAILED))
        assertTrue(failed.thermalBlocked)
        assertEquals(RecoveryState.COOLING_DOWN, failed.recovery)
        rejected(failed, CameraEvent.Retry)
        rejected(failed, CameraEvent.Open(true, failed.generation!!))
        rejected(failed, CameraEvent.Shutter("blocked-photo"))
        rejected(failed, CameraEvent.VideoStartRequested("blocked-video"))

        val cooled = step(failed, CameraEvent.ThermalRecovered)
        assertEquals(RecoveryState.RETRY_AVAILABLE, cooled.recovery)
        val retried = step(cooled, CameraEvent.Retry)
        val binding = step(retried, CameraEvent.ProbeCompleted(retried.generation!!))
        assertEquals(PreviewLifecycle.ACTIVE, step(binding, CameraEvent.PreviewStarted(binding.generation!!)).preview)
    }

    @Test fun `thermal recovery does not replenish an exhausted retry allowance`() {
        val retried = step(step(active(), CameraEvent.CameraFailed(CameraError.BIND_FAILED)), CameraEvent.Retry)
        val hot = step(retried, CameraEvent.CriticalThermal)
        val failed = step(hot, CameraEvent.CameraFailed(CameraError.CAMERA_DISCONNECTED))
        assertEquals(RecoveryState.COOLING_DOWN, failed.recovery)
        rejected(failed, CameraEvent.Retry)
        val cooled = step(failed, CameraEvent.ThermalRecovered)
        assertEquals(RecoveryState.USER_ACTION_REQUIRED, cooled.recovery)
        assertEquals(0, cooled.retriesRemaining)
        rejected(cooled, CameraEvent.Retry)
    }
}
