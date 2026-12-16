package com.precisioncam.app.camera

import com.precisioncam.core.camera.CameraError
import com.precisioncam.core.camera.CameraEvent
import com.precisioncam.core.camera.CameraReducer
import com.precisioncam.core.camera.CameraState
import com.precisioncam.core.camera.CameraTransition
import com.precisioncam.core.camera.PhotoDecision
import com.precisioncam.core.camera.PreviewLifecycle
import com.precisioncam.core.camera.StillOutput
import com.precisioncam.core.camera.UnavailableReason
import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.device.CapabilityEvidence
import com.precisioncam.core.device.DynamicRange
import com.precisioncam.core.device.EvidenceOrigin
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature
import com.precisioncam.core.device.HardwareLevel
import com.precisioncam.core.device.OutputFormat
import com.precisioncam.core.device.SessionConfiguration
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.device.SessionSettings
import com.precisioncam.core.device.SessionVerification
import com.precisioncam.core.device.StreamRole
import com.precisioncam.core.device.StreamSpec
import com.precisioncam.core.device.Support
import com.precisioncam.core.device.VideoProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityLogicTest {

    private val gen1 = SessionGeneration(cameraId = "0", processNonce = "nonce-1", number = 1L)
    private val gen2 = SessionGeneration(cameraId = "0", processNonce = "nonce-1", number = 2L)

    @Test
    fun `resolveEffectiveVideoHeight returns null when no video profiles exist`() {
        val caps = baseCapabilities(videoHeights = emptyList())
        assertNull(CapabilityLogic.resolveEffectiveVideoHeight(caps, preferredHeight = 1080))
    }

    @Test
    fun `resolveEffectiveVideoHeight chooses exact match or nearest lower supported height`() {
        val caps = baseCapabilities(videoHeights = listOf(1080, 720, 480))
        assertEquals(1080, CapabilityLogic.resolveEffectiveVideoHeight(caps, preferredHeight = 2160))
        assertEquals(720, CapabilityLogic.resolveEffectiveVideoHeight(caps, preferredHeight = 720))
        assertEquals(480, CapabilityLogic.resolveEffectiveVideoHeight(caps, preferredHeight = 360))
    }

    @Test
    fun `resolveCapabilityNotice warns in video mode when no encoder profiles exist`() {
        val caps = baseCapabilities(videoHeights = emptyList())
        val notice = CapabilityLogic.resolveCapabilityNotice(
            captureMode = CaptureMode.VIDEO,
            stillOutput = StillOutput.JPEG,
            capabilities = caps,
            generation = gen1,
            photoDecision = null,
        )
        assertNotNull(notice)
        assertTrue(notice!!.isWarning)
        assertTrue(notice.message.contains("encoder profiles", ignoreCase = true))
    }

    @Test
    fun `resolveCapabilityNotice offers JPEG fallback action when RAW is unverified`() {
        val caps = baseCapabilities(videoHeights = listOf(1080))
        val notice = CapabilityLogic.resolveCapabilityNotice(
            captureMode = CaptureMode.PHOTO,
            stillOutput = StillOutput.RAW_DNG,
            capabilities = caps,
            generation = gen1,
            photoDecision = PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
        )
        assertNotNull(notice)
        assertEquals("USE JPEG", notice!!.actionLabel)
    }

    @Test
    fun `resolveCapabilityNotice explains missing manual controls in PRO mode`() {
        val noManual = baseCapabilities(manualExp = false, manualFocus = false)
        val noticeBoth = CapabilityLogic.resolveCapabilityNotice(
            captureMode = CaptureMode.PRO,
            stillOutput = StillOutput.JPEG,
            capabilities = noManual,
            generation = gen1,
            photoDecision = null,
        )
        assertNotNull(noticeBoth)
        assertTrue(noticeBoth!!.message.contains("ISO"))

        val fullManual = baseCapabilities(manualExp = true, manualFocus = true)
        val noticeNone = CapabilityLogic.resolveCapabilityNotice(
            captureMode = CaptureMode.PRO,
            stillOutput = StillOutput.JPEG,
            capabilities = fullManual,
            generation = gen1,
            photoDecision = null,
        )
        assertNull(noticeNone)
    }

    @Test
    fun `buildRecoveryEvents recovers cleanly from ERROR even after retries are exhausted`() {
        // Drive reducer into ERROR with 0 retries remaining
        var state = CameraState()
        state = (CameraReducer.reduce(state, CameraEvent.Open(true, gen1)) as CameraTransition.Accepted).state
        state = (CameraReducer.reduce(state, CameraEvent.CameraFailed(CameraError.BIND_FAILED)) as CameraTransition.Accepted).state
        // First retry consumes retriesRemaining (1 -> 0)
        val firstEvents = CapabilityLogic.buildRecoveryEvents(state, permissionGranted = true, nextGeneration = gen2)
        assertEquals(listOf(CameraEvent.Retry), firstEvents)
        state = (CameraReducer.reduce(state, firstEvents.first()) as CameraTransition.Accepted).state
        assertEquals(0, state.retriesRemaining)

        // Fail again -> now in ERROR with retriesRemaining == 0
        state = (CameraReducer.reduce(state, CameraEvent.CameraFailed(CameraError.BIND_FAILED)) as CameraTransition.Accepted).state
        assertEquals(PreviewLifecycle.ERROR, state.preview)
        assertEquals(0, state.retriesRemaining)

        // User taps Try Again -> must transition cleanly to DISCOVERING via Backgrounded + Open
        val nextGen = SessionGeneration(cameraId = "0", processNonce = "nonce-1", number = (state.generation?.number ?: 1L) + 1L)
        val exhaustedEvents = CapabilityLogic.buildRecoveryEvents(state, permissionGranted = true, nextGeneration = nextGen)
        assertEquals(2, exhaustedEvents.size)
        var current = state
        for (evt in exhaustedEvents) {
            val transition = CameraReducer.reduce(current, evt)
            assertTrue("Expected Accepted for $evt but got $transition", transition is CameraTransition.Accepted)
            current = (transition as CameraTransition.Accepted).state
        }
        assertEquals(PreviewLifecycle.DISCOVERING, current.preview)
        assertEquals(nextGen, current.generation)
    }

    private fun baseCapabilities(
        videoHeights: List<Int> = listOf(1080),
        manualExp: Boolean = false,
        manualFocus: Boolean = false,
    ): CameraCapabilities {
        fun evidence(supported: Boolean) = CapabilityEvidence(
            support = if (supported) Support.VERIFIED else Support.UNSUPPORTED,
            source = "unit_test",
            origin = EvidenceOrigin.DEVICE_OBSERVATION,
            generation = gen1,
        )

        val profiles = videoHeights.map { h ->
            val w = (h * 16) / 9
            val config = SessionConfiguration(
                streams = setOf(
                    StreamSpec(OutputFormat.PRIVATE_PREVIEW, 1280, 720, StreamRole.PREVIEW),
                    StreamSpec(OutputFormat.PRIVATE_ENCODER, w, h, StreamRole.VIDEO),
                ),
                settings = SessionSettings(dynamicRange = DynamicRange.SDR, stabilization = false),
            )
            VideoProfile(
                configuration = config,
                framesPerSecond = 30,
                mimeType = "video/avc",
                verification = SessionVerification(config, evidence(true)),
            )
        }

        return CameraCapabilities(
            cameraId = gen1.cameraId,
            facing = Facing.BACK,
            hardwareLevel = HardwareLevel.FULL,
            generation = gen1,
            features = mapOf(
                Feature.MANUAL_EXPOSURE to evidence(manualExp),
                Feature.MANUAL_FOCUS to evidence(manualFocus),
            ),
            videoProfiles = profiles,
        )
    }
}
