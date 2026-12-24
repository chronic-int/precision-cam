package com.precisioncam.core.camera

import com.precisioncam.core.ContractFixtures as F
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test

/** Simulated trusted inputs only. This suite qualifies NO physical camera or workload. */
class HighResolutionPolicyTest {
    private val size = PhotoDimensions(5184, 3888)
    private val inventory = JpegResolutionInventory(F.generation, listOf(PhotoDimensions(4000, 3000)), listOf(size), listOf(PhotoDimensions(16000, 12000)), true)
    private val candidate = HighResolutionPolicy.candidate(inventory, F.generation)!!
    private val config = SessionConfiguration(setOf(F.preview, StreamSpec(OutputFormat.JPEG, size.width, size.height, StreamRole.STILL)))
    private val camera = F.camera().copy(sessions = F.camera().sessions + F.bound(config))
    private val budget = HighResolutionBudget(128L * 1024 * 1024, 1024L * 1024 * 1024, 5000, ThermalState.NOMINAL)
    private fun qual(origin: EvidenceOrigin = EvidenceOrigin.DEVICE_OBSERVATION, measured: Boolean = true,
        cameraId: String = F.generation.cameraId, bytes: Long = 64L * 1024 * 1024, peak: Long = budget.availableMemoryBytes,
        thermal: Set<ThermalState> = setOf(ThermalState.NOMINAL)) = HighResolutionQualification(cameraId, size,
            HighResolutionPolicy.ROUTE_VERSION, origin, measured, peak, bytes, 1000, thermal)
    private fun assess(budget: HighResolutionBudget = this.budget, qualification: HighResolutionQualification? = qual(),
        camera: CameraCapabilities = this.camera, session: SessionConfiguration? = config, implemented: Boolean = true,
        permission: Boolean = true, cancelled: Boolean = false) = HighResolutionPolicy.assess(candidate, F.generation, camera,
            session, budget, qualification, implemented, permission, cancelled)
    @Test fun absentCandidateIsNotFalselyReportedAsStaleWhenTheCameraIsCurrent() {
        val denied = HighResolutionPolicy.assess(null, F.generation, camera, null, budget, null, false, true)
        assertTrue(HighResolutionBlock.NO_CANDIDATE in denied.blockers)
        assertFalse(HighResolutionBlock.STALE_GENERATION in denied.blockers)
        val stale = HighResolutionPolicy.assess(null, F.generation.copy(number = 2), camera, null, budget, null, false, true)
        assertTrue(HighResolutionBlock.STALE_GENERATION in stale.blockers)
    }
    @Test fun onlyRealAdvertisedCameraXDimensionsAboveBoundaryAreCandidates() {
        assertEquals(size, candidate.dimensions)
        assertEquals(HighResolutionSource.SLOW_CAMERA2, candidate.source)
        assertNull(HighResolutionPolicy.candidate(inventory, F.generation.copy(number = 2)))
        assertNull(HighResolutionPolicy.candidate(JpegResolutionInventory(F.generation, listOf(PhotoDimensions(4300, 3000)), null,
            listOf(PhotoDimensions(16000, 12000)), true), F.generation)) // exactly 12.9 MP stays ordinary
        assertEquals(PhotoDimensions(1, 16_900_001), HighResolutionPolicy.candidate(JpegResolutionInventory(F.generation,
            listOf(PhotoDimensions(1, 16_900_001)), null, null, false), F.generation)!!.dimensions)
    }
    @Test fun maximumSensorMapNeverLeaksIntoTheCameraXRouteAndOrdinaryStaysIndependent() {
        assertEquals(PhotoDimensions(4000, 3000), inventory.ordinaryRequest(F.generation))
        assertTrue(candidate.dimensions.pixels < 192_000_000)
        assertTrue(assess().admitted)
        assertFalse(assess(implemented = false).admitted)
        assertTrue(HighResolutionBlock.NO_FILE_CAPTURE_ADAPTER in assess(implemented = false).blockers)
    }
    @Test fun exactSessionCameraAndGenerationCannotBeBorrowed() {
        assertTrue(HighResolutionBlock.SESSION_UNVERIFIED in assess(camera = F.camera()).blockers)
        assertTrue(HighResolutionBlock.SESSION_UNVERIFIED in assess(session = F.config(OutputFormat.JPEG)).blockers)
        assertTrue(HighResolutionBlock.STALE_GENERATION in assess(camera = camera.copy(generation = F.generation.copy(number = 2))).blockers)
        assertTrue(HighResolutionBlock.SESSION_UNVERIFIED in assess(session = SessionConfiguration(config.streams + F.config(OutputFormat.YUV_420_888).streams)).blockers)
    }
    @Test fun syntheticDiagnosticsAndUnknownCostsCannotAdmitCapture() {
        assertFalse(assess(qualification = null).admitted)
        assertFalse(assess(qualification = qual(origin = EvidenceOrigin.SYNTHETIC)).admitted)
        assertFalse(assess(qualification = qual(measured = false)).admitted)
        assertFalse(assess(qualification = qual(cameraId = "other-camera")).admitted)
    }
    @Test fun memoryDiskTimeAndFileBoundsAreIndependentAndOverflowSafe() {
        assertTrue(HighResolutionBlock.MEMORY in assess(budget.copy(availableMemoryBytes = budget.availableMemoryBytes - 1)).blockers)
        val exactDisk = HighResolutionPolicy.DISK_RESERVE_BYTES + 4 * 64L * 1024 * 1024
        assertTrue(assess(budget.copy(availableDiskBytes = exactDisk)).admitted)
        assertTrue(HighResolutionBlock.DISK in assess(budget.copy(availableDiskBytes = exactDisk - 1)).blockers)
        assertTrue(HighResolutionBlock.DEADLINE in assess(budget.copy(remainingMillis = 999)).blockers)
        val impossible = assess(qualification = qual(bytes = Long.MAX_VALUE, peak = Long.MAX_VALUE))
        assertTrue(impossible.blockers.containsAll(setOf(HighResolutionBlock.FILE_LIMIT, HighResolutionBlock.DISK, HighResolutionBlock.MEMORY)))
    }
    @Test fun moderateNeedsItsOwnMeasurementsUnknownAndSevereNeverAssumeSafety() {
        for (state in listOf(ThermalState.UNKNOWN, ThermalState.MODERATE, ThermalState.SEVERE, ThermalState.CRITICAL)) assertFalse(assess(budget.copy(thermal = state)).admitted)
        assertTrue(assess(budget.copy(thermal = ThermalState.MODERATE), qual(thermal = setOf(ThermalState.MODERATE))).admitted)
    }
    @Test fun cancellationPermissionAndRecordingBlockIndependently() {
        assertTrue(HighResolutionBlock.CANCELLED in assess(cancelled = true).blockers)
        assertTrue(HighResolutionBlock.PERMISSION in assess(permission = false).blockers)
        assertTrue(HighResolutionBlock.RECORDING in assess(budget.copy(recording = true)).blockers)
    }
}
