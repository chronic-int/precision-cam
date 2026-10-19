package com.precisioncam.core.processing

import com.precisioncam.core.ContractFixtures as F
import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test

class RecipeQualificationTest {
    @Test fun `measured thermal coverage is immutable after qualification`() {
        val source = mutableSetOf(ThermalState.NOMINAL)
        val q = F.qualify(thermal = source)
        source += ThermalState.MODERATE
        assertEquals(setOf(ThermalState.NOMINAL), q.measuredThermalStates)
    }
    @Test fun `different performance estimates alone do not create another execution recipe`() {
        val a = F.spec()
        val other = a.copy(id = "renamed", profile = PhotoProfile.MAXIMUM_QUALITY, cost = a.cost.copy(p95Millis = 999), qualityRank = 100)
        assertTrue(a.sameExecutionAs(other))
    }
    @Test(expected = IllegalArgumentException::class)
    fun `neural model identity requires a full content hash`() { F.spec().copy(modelSha256 = "model-name") }
    @Test(expected = IllegalArgumentException::class)
    fun `Natural is not a custom engine recipe`() { F.spec().copy(profile = PhotoProfile.NATURAL) }
}
