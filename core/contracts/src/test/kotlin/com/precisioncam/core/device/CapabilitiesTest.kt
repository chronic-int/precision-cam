package com.precisioncam.core.device

import com.precisioncam.core.ContractFixtures as F
import org.junit.Assert.*
import org.junit.Test

class CapabilitiesTest {
    @Test fun `explicit three output verification works only for the exact combination`() {
        val pair = F.config(OutputFormat.JPEG)
        val triple = SessionConfiguration(pair.streams + StreamSpec(OutputFormat.YUV_420_888, 640, 480, StreamRole.ANALYSIS))
        assertFalse(F.bound(pair).copy(configuration = triple).isVerifiedFor(triple, F.generation))
        assertTrue(F.bound(triple).isVerifiedFor(triple, F.generation))
        assertFalse(F.bound(triple).isVerifiedFor(pair, F.generation))
        assertNotNull(F.camera().copy(sessions = listOf(F.bound(triple))).sessionFor(triple, F.generation))
    }
    @Test fun `preview RAW JPEG can be explicitly queried without weakening baseline matching`() {
        val config = SessionConfiguration(F.config(OutputFormat.JPEG).streams + StreamSpec(OutputFormat.RAW_SENSOR, 1920, 1080, StreamRole.STILL))
        val camera = F.camera().copy(sessions = listOf(F.bound(config)))
        assertNotNull(camera.sessionFor(config, F.generation))
        assertNull(camera.baselineStillSession(OutputFormat.JPEG, F.generation))
    }
    @Test fun `size role physical route and settings all participate in exact matching`() {
        val original = F.config(OutputFormat.JPEG)
        val still = original.streams.first { it.role == StreamRole.STILL }
        val alternatives = listOf(
            SessionConfiguration(setOf(F.preview, still.copy(width = 640))),
            SessionConfiguration(setOf(F.preview, still.copy(role = StreamRole.ANALYSIS))),
            SessionConfiguration(setOf(F.preview, still.copy(physicalCameraId = "physical-other"))),
            SessionConfiguration(original.streams, SessionSettings(frameRate = FrameRateRange(30, 60))),
            SessionConfiguration(original.streams, SessionSettings(stabilization = true)),
            SessionConfiguration(original.streams, SessionSettings(extension = ExtensionMode.NIGHT)),
            SessionConfiguration(original.streams, SessionSettings(dynamicRange = DynamicRange.HLG10)),
            SessionConfiguration(original.streams, SessionSettings(highSpeed = true)),
            SessionConfiguration(original.streams, SessionSettings(sensorMode = SensorMode.MAXIMUM_RESOLUTION)),
        )
        for (alternative in alternatives) assertFalse(F.bound(original).copy(configuration = alternative).isVerifiedFor(alternative, F.generation))
    }
    @Test fun `stream ordering is immaterial but mutable input cannot alter a proof`() {
        val source = F.config(OutputFormat.JPEG).streams.toMutableSet()
        val snapshot = SessionConfiguration(source)
        val proof = F.bound(snapshot)
        source.clear()
        assertEquals(2, snapshot.streams.size)
        assertTrue(proof.isVerifiedFor(SessionConfiguration(snapshot.streams.reversed().toSet()), F.generation))
    }
    @Test(expected = UnsupportedOperationException::class)
    fun `exposed configuration streams cannot be mutated`() {
        (F.config(OutputFormat.JPEG).streams as MutableSet).clear()
    }
    @Test fun `every invalidation reason makes old operational evidence stale`() {
        for (reason in InvalidationReason.entries) {
            val invalidated = F.generation.invalidate(reason)
            assertEquals(reason, invalidated.reason)
            assertFalse(F.bound(F.config(OutputFormat.JPEG)).isVerifiedFor(F.config(OutputFormat.JPEG), invalidated.current))
        }
    }
    @Test fun `process restart invalidates even an equal generation number`() {
        assertFalse(F.evidence().isVerifiedFor(F.generation.copy(processNonce = "new-process")))
    }
    @Test(expected = IllegalStateException::class)
    fun `generation counter never wraps`() { F.generation.copy(number = Long.MAX_VALUE).invalidate(InvalidationReason.BIND_FAILED) }
    @Test fun `VERIFIED without live provenance or generation is not operational proof`() {
        assertFalse(CapabilityEvidence(Support.VERIFIED, "fixture").isVerifiedFor(F.generation))
        assertFalse(F.evidence().copy(generation = null).isVerifiedFor(F.generation))
    }
    @Test fun `typed zoom exposes no physical route by implication`() {
        val controls = ControlCapabilities(zoom = VerifiedControl(ZoomCapability(0.5, 10.0), F.evidence()))
        assertNotNull(controls.zoom?.availableFor(F.generation))
        assertTrue(controls.physicalRoutes.isEmpty())
    }
    @Test fun `control observation is scoped to the selected camera generation`() {
        val control = VerifiedControl(ExposureCompensation(-6, 6, EvStep(1, 3)), F.evidence())
        assertEquals(2.0, control.availableFor(F.generation)!!.evAt(6), 0.0001)
        assertNull(control.availableFor(F.generation.copy(cameraId = "front")))
    }
    @Test fun `fixed focus can meter exposure without implying autofocus`() {
        val focus = FocusCapability(FocusType.FIXED, 0.0, false, true)
        assertFalse(focus.supportsTapAf)
        assertTrue(focus.supportsTapAe)
    }
    @Test fun `copied control bounds cannot borrow the old observation`() {
        val observed = VerifiedControl(ZoomCapability(1.0, 2.0), F.evidence())
        assertNull(observed.copy(descriptor = ZoomCapability(0.5, 10.0)).availableFor(F.generation))
    }
    @Test fun `physical route requires its own current observation`() {
        val observed = VerifiedControl(PhysicalLensRoute("physical-1", 4.2), F.evidence())
        assertNotNull(observed.availableFor(F.generation))
        assertNull(observed.copy(descriptor = PhysicalLensRoute("physical-2", 7.0)).availableFor(F.generation))
    }
    @Test(expected = IllegalArgumentException::class)
    fun `fixed focus cannot advertise tap autofocus`() { FocusCapability(FocusType.FIXED, 0.0, true, true) }
    @Test(expected = IllegalArgumentException::class)
    fun `nonfinite zoom is rejected`() { ZoomCapability(1.0, Double.NaN) }
    @Test(expected = IllegalArgumentException::class)
    fun `invalid dimensions are rejected`() { StreamSpec(OutputFormat.JPEG, 0, 100, StreamRole.STILL) }
    @Test(expected = IllegalArgumentException::class)
    fun `zero EV denominator is rejected`() { EvStep(1, 0) }
    @Test(expected = IllegalArgumentException::class)
    fun `invalid manual range is rejected`() { ManualExposure(100, 50, 1, 2) }
}
