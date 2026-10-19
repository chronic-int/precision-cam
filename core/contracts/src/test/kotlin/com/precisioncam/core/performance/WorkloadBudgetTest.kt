package com.precisioncam.core.performance

import com.precisioncam.core.ContractFixtures as F
import org.junit.Assert.*
import org.junit.Test

class WorkloadBudgetTest {
    private val cost = ProcessingCost(4, 100, 200, 500)
    private val nominal = setOf(ThermalState.NOMINAL)
    @Test fun `exact fixed plus per-frame memory boundary is admitted`() {
        assertTrue(F.budget.copy(processingMemoryBytes = 900, maxProcessingMillis = 500).assess(cost, nominal).isEmpty())
        assertEquals(setOf(ResourceLimit.MEMORY), F.budget.copy(processingMemoryBytes = 899).assess(cost, nominal))
    }
    @Test fun `fixed overhead larger than available memory cannot subtract into admission`() {
        assertTrue(F.budget.copy(processingMemoryBytes = 0).assess(cost, nominal).contains(ResourceLimit.MEMORY))
    }
    @Test fun `multiplication overflow cannot admit an enormous workload`() {
        val huge = ProcessingCost(Int.MAX_VALUE, Long.MAX_VALUE - 1, Long.MAX_VALUE, 1)
        assertTrue(F.budget.copy(processingMemoryBytes = Long.MAX_VALUE, maxPhotoFrames = Int.MAX_VALUE).assess(huge, nominal).contains(ResourceLimit.MEMORY))
    }
    @Test fun `time and frame thresholds are independent and inclusive`() {
        assertTrue(F.budget.copy(maxPhotoFrames = 4, maxProcessingMillis = 500).assess(cost, nominal).isEmpty())
        assertEquals(setOf(ResourceLimit.TIME, ResourceLimit.FRAME_COUNT), F.budget.copy(maxPhotoFrames = 3, maxProcessingMillis = 499).assess(cost, nominal))
    }
    @Test fun `LIGHT and MODERATE require explicit thermal coverage`() {
        for (state in listOf(ThermalState.LIGHT, ThermalState.MODERATE)) {
            assertEquals(setOf(ResourceLimit.THERMAL_UNQUALIFIED), F.budget.copy(thermalState = state).assess(cost, nominal))
            assertTrue(F.budget.copy(thermalState = state).assess(cost, setOf(state)).isEmpty())
        }
    }
    @Test fun `recording rejects additional processing independently of resources`() {
        assertEquals(setOf(ResourceLimit.RECORDING), F.budget.copy(recordingActive = true).assess(cost, nominal))
    }
    @Test(expected = IllegalArgumentException::class)
    fun `negative memory is rejected`() { F.budget.copy(processingMemoryBytes = -1) }
    @Test(expected = IllegalArgumentException::class)
    fun `negative fixed overhead is rejected`() { cost.copy(fixedMemoryBytes = -1) }
    @Test(expected = IllegalArgumentException::class)
    fun `single frame cannot masquerade as a measured burst`() { cost.copy(frames = 1) }
}
