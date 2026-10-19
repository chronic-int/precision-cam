package com.precisioncam.core.camera

import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.device.CapabilityEvidence
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.Feature
import com.precisioncam.core.device.HardwareLevel
import com.precisioncam.core.device.OutputFormat
import com.precisioncam.core.device.SessionCombination
import com.precisioncam.core.device.StreamSpec
import com.precisioncam.core.device.Support
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.performance.WorkloadBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoPolicyTest {
    private val budget = WorkloadBudget(128L * 1024 * 1024, 4, 1500, ThermalState.NOMINAL, false)
    private val burst = BurstCandidate(4, 16L * 1024 * 1024, 1000)

    private fun session(format: OutputFormat, support: Support = Support.VERIFIED) = SessionCombination(
        setOf(StreamSpec(OutputFormat.PRIVATE_PREVIEW, 1280, 720), StreamSpec(format, 1920, 1080)),
        CapabilityEvidence(support, "synthetic unit-test evidence; not a device result"),
    )

    private fun camera(
        level: HardwareLevel = HardwareLevel.LEGACY,
        formats: List<OutputFormat> = listOf(OutputFormat.JPEG),
        rawSupport: Support = Support.UNKNOWN,
    ) = CameraCapabilities(
        "synthetic-camera", Facing.BACK, level,
        features = mapOf(Feature.RAW to CapabilityEvidence(rawSupport, "synthetic")),
        sessions = formats.map { session(it) },
    )

    private fun decide(
        camera: CameraCapabilities = camera(),
        profile: PhotoProfile = PhotoProfile.PRECISION_ADAPTIVE,
        output: StillOutput = StillOutput.JPEG,
        permission: Boolean = true,
        budget: WorkloadBudget = this.budget,
        burst: BurstCandidate? = null,
    ) = PhotoPolicy.select(camera, permission, output, profile, budget, burst)

    @Test fun `permission denial blocks every profile and format`() {
        for (profile in PhotoProfile.entries) for (format in StillOutput.entries) {
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.CAMERA_PERMISSION),
                decide(profile = profile, output = format, permission = false))
        }
    }

    @Test fun `hardware level never invents a stream or raw feature`() {
        for (level in HardwareLevel.entries) {
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
                decide(camera(level, emptyList())))
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
                decide(camera(level, listOf(OutputFormat.RAW_SENSOR)), output = StillOutput.RAW_DNG))
        }
    }

    @Test fun `advertised and unknown sessions cannot enable capture`() {
        for (support in Support.entries.filter { it != Support.VERIFIED }) {
            val unverified = camera().copy(sessions = listOf(session(OutputFormat.JPEG, support)))
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED), decide(unverified))
        }
    }

    @Test fun `natural profile keeps baseline even with a qualified burst`() {
        val result = decide(camera(formats = listOf(OutputFormat.JPEG, OutputFormat.YUV_420_888)),
            profile = PhotoProfile.NATURAL, burst = burst) as PhotoDecision.Available
        assertEquals(PhotoPipeline.BASELINE_JPEG, result.pipeline)
        assertEquals(null, result.fallback)
    }

    @Test fun `advanced profiles fall back when engine is absent`() {
        for (profile in listOf(PhotoProfile.PRECISION_ADAPTIVE, PhotoProfile.MAXIMUM_QUALITY)) {
            val result = decide(profile = profile) as PhotoDecision.Available
            assertEquals(PhotoPipeline.BASELINE_JPEG, result.pipeline)
            assertEquals(FallbackReason.ENGINE_NOT_VALIDATED, result.fallback)
        }
    }

    @Test fun `individual jpeg support does not imply yuv session support`() {
        val result = decide(burst = burst) as PhotoDecision.Available
        assertEquals(FallbackReason.YUV_SESSION_NOT_VERIFIED, result.fallback)
    }

    @Test fun `verified yuv session plus measured budget enables burst`() {
        val result = decide(camera(formats = listOf(OutputFormat.JPEG, OutputFormat.YUV_420_888)),
            burst = burst) as PhotoDecision.Available
        assertEquals(PhotoPipeline.MULTI_FRAME, result.pipeline)
        assertEquals(4, result.frames)
        assertTrue(result.session.isVerifiedStillSession(OutputFormat.YUV_420_888))
    }

    @Test fun `a third output invalidates the assumed two stream route`() {
        val triple = session(OutputFormat.JPEG).let {
            it.copy(streams = it.streams + StreamSpec(OutputFormat.RAW_SENSOR, 1920, 1080))
        }
        assertFalse(triple.isVerifiedStillSession(OutputFormat.JPEG))
    }

    @Test fun `raw never silently becomes jpeg and requires both evidence kinds`() {
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
            decide(output = StillOutput.RAW_DNG))
        for (support in Support.entries.filter { it != Support.VERIFIED }) {
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
                decide(camera(formats = listOf(OutputFormat.RAW_SENSOR), rawSupport = support), output = StillOutput.RAW_DNG))
        }
        val result = decide(camera(formats = listOf(OutputFormat.RAW_SENSOR), rawSupport = Support.VERIFIED),
            output = StillOutput.RAW_DNG) as PhotoDecision.Available
        assertEquals(PhotoPipeline.BASELINE_RAW, result.pipeline)
    }

    @Test fun `front camera cannot borrow rear evidence`() {
        val rear = camera(formats = listOf(OutputFormat.RAW_SENSOR), rawSupport = Support.VERIFIED)
        val front = CameraCapabilities("front", Facing.FRONT, rear.hardwareLevel)
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.OUTPUT_NOT_VERIFIED),
            decide(front, output = StillOutput.RAW_DNG))
    }

    @Test fun `non nominal thermal states keep baseline and critical blocks camera`() {
        for (thermal in listOf(ThermalState.UNKNOWN, ThermalState.MODERATE, ThermalState.SEVERE)) {
            val result = decide(camera(formats = listOf(OutputFormat.JPEG, OutputFormat.YUV_420_888)),
                budget = budget.copy(thermalState = thermal), burst = burst) as PhotoDecision.Available
            assertEquals(FallbackReason.BUDGET_LIMIT, result.fallback)
        }
        assertEquals(PhotoDecision.Unavailable(UnavailableReason.CRITICAL_THERMAL),
            decide(budget = budget.copy(thermalState = ThermalState.CRITICAL)))
    }

    @Test fun `recording refuses still rebind for all profiles`() {
        for (profile in PhotoProfile.entries) {
            assertEquals(PhotoDecision.Unavailable(UnavailableReason.RECORDING_ACTIVE),
                decide(profile = profile, budget = budget.copy(recordingActive = true)))
        }
    }

    @Test fun `memory frame count and time limits independently fall back`() {
        val limitedBudgets = listOf(budget.copy(processingMemoryBytes = 0),
            budget.copy(maxPhotoFrames = 2), budget.copy(maxProcessingMillis = 999))
        for (limit in limitedBudgets) {
            val result = decide(camera(formats = listOf(OutputFormat.JPEG, OutputFormat.YUV_420_888)),
                budget = limit, burst = burst) as PhotoDecision.Available
            assertEquals(FallbackReason.BUDGET_LIMIT, result.fallback)
        }
    }

    @Test fun `budget rejects multiplication overflow and accepts exact boundary`() {
        assertFalse(budget.copy(processingMemoryBytes = Long.MAX_VALUE, maxPhotoFrames = Int.MAX_VALUE)
            .permitsBurst(Int.MAX_VALUE, Long.MAX_VALUE, 1))
        assertTrue(budget.copy(processingMemoryBytes = burst.frames * burst.peakBytesPerFrame,
            maxProcessingMillis = burst.estimatedMillis)
            .permitsBurst(burst.frames, burst.peakBytesPerFrame, burst.estimatedMillis))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `invalid dimensions fail before camera work`() { StreamSpec(OutputFormat.JPEG, 0, 1080) }

    @Test(expected = IllegalArgumentException::class)
    fun `negative processing budget is rejected`() { budget.copy(processingMemoryBytes = -1) }
}
