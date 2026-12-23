package com.precisioncam.core.camera

import com.precisioncam.core.ContractFixtures as F
import com.precisioncam.core.device.*
import org.junit.Assert.*
import org.junit.Test

class AdvancedCameraCapabilitiesTest {
    @Test fun extensionAdvertisementCannotCrossCameraGenerationOrOrigin() {
        val current = F.generation
        val advertised = ExtensionObservation(current, OemExtension.BOKEH, ExtensionAvailability.ADVERTISED_BIND_REQUIRED, EvidenceOrigin.DEVICE_OBSERVATION)
        assertTrue(advertised.canPlan(current))
        assertFalse(advertised.copy(origin = EvidenceOrigin.SYNTHETIC).canPlan(current))
        assertFalse(advertised.canPlan(current.copy(cameraId = "other")))
        assertFalse(advertised.canPlan(current.copy(number = current.number + 1)))
        for (status in ExtensionAvailability.entries.filter { it != ExtensionAvailability.ADVERTISED_BIND_REQUIRED }) assertFalse(advertised.copy(availability = status).canPlan(current))
    }
    @Test fun plansRequireIdlePermissionAndANewGenerationWithoutInventingSessionProof() {
        val current = F.generation
        for (kind in OemExtension.entries) {
            val observation = ExtensionObservation(current, kind, ExtensionAvailability.ADVERTISED_BIND_REQUIRED, EvidenceOrigin.DEVICE_OBSERVATION)
            val plan = ExtensionRoutePolicy.plan(observation, current, false, true, true)!!
            assertEquals(current.number + 1, plan.generation.number)
            assertNotEquals(ExtensionMode.NONE, plan.settings.extension)
            assertNull(ExtensionRoutePolicy.plan(observation, current, true, true, true))
            assertNull(ExtensionRoutePolicy.plan(observation, current, false, false, true))
            assertNull(ExtensionRoutePolicy.plan(observation, current, false, true, false))
            val maximum = current.copy(number = Long.MAX_VALUE)
            assertNull(ExtensionRoutePolicy.plan(observation.copy(generation = maximum), maximum, false, true, true))
        }
    }
    @Test fun inventoriesRejectMixedCameraEvidenceAndNeverProvideAnOrdinaryJpegFallback() {
        val current = F.generation
        assertThrows(IllegalArgumentException::class.java) { ExtensionInventory(current, mapOf(OemExtension.NIGHT to ExtensionObservation(current.copy(cameraId = "other"), OemExtension.NIGHT, ExtensionAvailability.UNSUPPORTED))) }
        assertNull(ExtensionRoutePolicy.plan(null, current, false, true, true))
        assertEquals(ModeImplementation.PLANNED, ModeCatalog.modes.single { it.identity == CameraMode.PORTRAIT }.implementation)
    }
    @Test fun manualBoundsAndFrameDurationAreIndependentlyRequired() {
        val inventory = ProfessionalCameraInventory(F.generation, ManualExposure(100, 800, 1_000, 1_000_000), true, true,
            2_000_000, true, 10.0, FocusCalibration.APPROXIMATE, setOf(WhiteBalancePreset.AUTO), false, false, false, emptyList(), EvidenceOrigin.DEVICE_OBSERVATION)
        val state = CameraState(generation = F.generation, permissionGranted = true, foreground = true, preview = PreviewLifecycle.ACTIVE)
        val valid = ManualExposureProposal(100, 1_000, 2_000)
        assertTrue(ProControlPolicy.blockers(valid, inventory, state, F.camera(), true).isEmpty())
        assertTrue(ProControlBlock.WRONG_MODE in ProControlPolicy.blockers(valid, inventory, state.copy(mode = CameraMode.VIDEO), F.camera(), true))
        val reasons = ProControlPolicy.blockers(valid, inventory, state, null, true)
        assertEquals(setOf(ProControlBlock.STALE_GENERATION, ProControlBlock.SESSION), reasons)
        for (request in listOf(valid.copy(iso = 99), valid.copy(iso = 801), valid.copy(exposureNanos = Long.MAX_VALUE)))
            assertTrue(ProControlBlock.RANGE in ProControlPolicy.blockers(request, inventory, state, null, true))
        for (duration in listOf(Long.MIN_VALUE, 0, 999, Long.MAX_VALUE))
            assertTrue(ProControlBlock.FRAME_DURATION in ProControlPolicy.blockers(valid.copy(frameDurationNanos = duration), inventory, state, null, true))
        assertTrue(ProControlBlock.UNTRUSTED in ProControlPolicy.blockers(valid, inventory.copy(origin = EvidenceOrigin.SYNTHETIC), state, null, true))
        assertTrue(ProControlBlock.NOT_ADVERTISED in ProControlPolicy.blockers(valid, inventory.copy(aeOff = false), state, null, true))
        assertTrue(ProControlBlock.INTERNAL_OPT_IN in ProControlPolicy.blockers(valid, inventory, state, null, false))
    }
}
