package com.precisioncam.core.camera

import com.precisioncam.core.ContractFixtures as F
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.video.*
import org.junit.Assert.*
import org.junit.Test

class CameraModeTest {
    @Test fun `typed video interruption finalizes without mislabelling preview or releasing early`() {
        val recording = step(step(active(CameraMode.VIDEO), CameraEvent.VideoStartRequested("v")), CameraEvent.VideoStarted("v"))
        val result = CameraReducer.reduce(recording, CameraEvent.VideoInterrupted("v", RecordingError.THERMAL_THROTTLED)) as CameraTransition.Accepted
        assertEquals(PreviewLifecycle.ACTIVE, result.state.preview)
        assertEquals(RecordingState.FINALIZING, result.state.video.phase)
        assertEquals(RecordingError.THERMAL_THROTTLED, result.state.video.interruption)
        assertTrue(CameraEffect.FINALIZE_VIDEO in result.effects)
        assertFalse(CameraEffect.RELEASE_CAMERA in result.effects)
        assertTrue(CameraReducer.reduce(result.state, CameraEvent.VideoStarted("v")) is CameraTransition.Rejected)
        assertEquals(RecordingError.THERMAL_THROTTLED, step(result.state, CameraEvent.Backgrounded).video.interruption)
    }
    private fun step(s: CameraState, e: CameraEvent) = (CameraReducer.reduce(s, e) as CameraTransition.Accepted).state
    private fun active(mode: CameraMode = CameraMode.PHOTO) = CameraState(mode = mode, foreground = true, permissionGranted = true, preview = PreviewLifecycle.ACTIVE, generation = F.generation)
    private fun rejects(s: CameraState, mode: CameraMode) = assertTrue(CameraReducer.reduce(s, CameraEvent.ModeRequested(mode)) is CameraTransition.Rejected)
    @Test fun `all thirteen identities are real and only sessions are transitions`() {
        assertEquals(13, ModeCatalog.modes.size)
        assertEquals(setOf(CameraMode.PHOTO, CameraMode.VIDEO), CameraMode.entries.map { it.session }.toSet())
        val camera = F.camera().copy(features = emptyMap())
        assertEquals("Only what a maker keeps is missing", listOf(CameraMode.RAW_DNG), CameraMode.entries.filterNot { ModeCatalog.offered(it, camera) })
        assertTrue(ModeBlock.NOT_OFFERED in ModePolicy.blockers(CameraMode.RAW_DNG, active(), camera, ThermalState.NOMINAL))
        val raw = camera.copy(features = mapOf(Feature.RAW to CapabilityEvidence(Support.ADVERTISED, "fixture")))
        assertTrue(ModeCatalog.offered(CameraMode.RAW_DNG, raw)); assertFalse(ModeCatalog.offered(CameraMode.RAW_DNG, raw.copy(features = mapOf(Feature.RAW to CapabilityEvidence(Support.UNSUPPORTED, "fixture")))))
        // Scenes use the photo session; only a change of session is a transition.
        rejects(active(), CameraMode.NIGHT); rejects(active(CameraMode.VIDEO), CameraMode.PORTRAIT); rejects(active(), CameraMode.RAW_DNG); rejects(active(), CameraMode.SLOW_MOTION)
    }
    @Test fun `mode transition invalidates evidence and cannot manufacture ready state`() {
        val transition = CameraReducer.reduce(active(), CameraEvent.ModeRequested(CameraMode.VIDEO)) as CameraTransition.Accepted
        assertEquals(CameraMode.VIDEO, transition.state.mode)
        assertEquals(PreviewLifecycle.SUSPENDED, transition.state.preview)
        assertNotEquals(F.generation, transition.state.generation)
        assertTrue(CameraEffect.RELEASE_CAMERA in transition.effects)
        assertTrue(CameraReducer.reduce(transition.state, CameraEvent.VideoStartRequested("v")) is CameraTransition.Rejected)
    }
    @Test fun `busy exposure saving and video reject mode switches`() {
        for (s in listOf(step(active(), CameraEvent.Shutter("p")), active().copy(photo = PhotoState("p", saving = MediaSavingState.WRITING)))) rejects(s, CameraMode.VIDEO)
        var s = step(active(CameraMode.VIDEO), CameraEvent.VideoStartRequested("v"))
        rejects(s, CameraMode.PHOTO)
        s = step(s, CameraEvent.VideoStarted("v")); s = step(s, CameraEvent.VideoPaused("v"))
        assertTrue(s.video.busy); rejects(s, CameraMode.PHOTO)
        assertTrue(CameraReducer.reduce(s, CameraEvent.SessionInvalidated(InvalidationReason.CAMERA_SWITCH)) is CameraTransition.Rejected)
        s = step(s, CameraEvent.VideoResumed("v")); s = step(s, CameraEvent.VideoStopRequested); rejects(s, CameraMode.PHOTO)
    }
    @Test fun `permission background hardware failure invalidate recording with typed cause`() {
        for ((event, error) in listOf(CameraEvent.PermissionRevoked to RecordingError.CAMERA_PERMISSION_REVOKED,
            CameraEvent.Backgrounded to RecordingError.LIFECYCLE_INTERRUPTED, CameraEvent.CameraFailed(CameraError.CAMERA_DISCONNECTED) to RecordingError.CAMERA_DISCONNECTED)) {
            val recording = step(step(active(CameraMode.VIDEO), CameraEvent.VideoStartRequested("v")), CameraEvent.VideoStarted("v"))
            val interrupted = step(recording, event)
            assertEquals(error, interrupted.video.interruption)
            assertEquals(RecordingState.FINALIZING, interrupted.video.phase)
            rejects(interrupted, CameraMode.PHOTO)
        }
        rejects(active().copy(permissionGranted = false), CameraMode.VIDEO)
        rejects(active().copy(foreground = false), CameraMode.VIDEO)
    }
    @Test fun `record and still actions are mode specific`() {
        assertTrue(CameraReducer.reduce(active(), CameraEvent.VideoStartRequested("v")) is CameraTransition.Rejected)
        assertTrue(CameraReducer.reduce(active(CameraMode.VIDEO), CameraEvent.Shutter("p")) is CameraTransition.Rejected)
    }
    @Test fun `video cannot borrow JPEG evidence or evidence from another camera or generation`() {
        val config = SessionConfiguration(setOf(F.preview, StreamSpec(OutputFormat.PRIVATE_ENCODER, 640, 480, StreamRole.VIDEO)))
        val observation = BindingObservation(F.generation)
        assertNull(observation.verifiedVideo(config, F.generation))
        observation.configured(F.generation); observation.streaming(F.generation)
        val verified = observation.verifiedVideo(config, F.generation)!!
        assertNull(observation.verifiedVideo(F.config(OutputFormat.JPEG), F.generation))
        assertNull(observation.verified(config, F.generation))
        val camera = F.camera().copy(sessions = listOf(verified))
        assertTrue(ModePolicy.blockers(CameraMode.VIDEO, active(CameraMode.VIDEO), camera, ThermalState.NOMINAL).isEmpty())
        assertTrue(ModeBlock.SESSION_UNVERIFIED in ModePolicy.blockers(CameraMode.VIDEO, active(CameraMode.VIDEO), F.camera(), ThermalState.NOMINAL))
        assertTrue(ModeBlock.STALE_GENERATION in ModePolicy.blockers(CameraMode.VIDEO, active(CameraMode.VIDEO).copy(generation = F.generation.copy(number = 2)), camera, ThermalState.NOMINAL))
        assertNull(observation.verifiedVideo(config, F.generation.copy(cameraId = "other-camera")))
        observation.invalidate(); assertNull(observation.verifiedVideo(config, F.generation))
    }
}
