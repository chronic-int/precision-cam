package com.precisioncam.core.camera

import com.precisioncam.core.ContractFixtures as F
import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test

class RuntimeSafetyTest {
    @Test fun `fresh denial and permanent denial have distinct recovery actions`() {
        assertEquals(CameraPermission.DENIED, PermissionPolicy.evaluate(false, false, false))
        assertEquals(CameraPermission.DENIED, PermissionPolicy.evaluate(false, true, true))
        assertEquals(CameraPermission.SETTINGS_REQUIRED, PermissionPolicy.evaluate(false, true, false))
        assertEquals(CameraPermission.GRANTED, PermissionPolicy.evaluate(true, true, false))
    }
    @Test fun `a configured session alone does not prove visible preview readiness`() {
        val gate = BindingObservation(F.generation)
        gate.configured(F.generation)
        assertNull(gate.verified(F.config(OutputFormat.JPEG), F.generation))
        gate.streaming(F.generation)
        assertNotNull(gate.verified(F.config(OutputFormat.JPEG), F.generation))
    }
    @Test fun `streaming alone is not a configured JPEG session`() {
        val gate = BindingObservation(F.generation)
        gate.streaming(F.generation)
        assertNull(gate.verified(F.config(OutputFormat.JPEG), F.generation))
    }
    @Test fun `stale callbacks never qualify another camera or generation`() {
        val gate = BindingObservation(F.generation)
        gate.configured(F.generation.copy(number = 2))
        gate.streaming(F.generation.copy(cameraId = "other"))
        assertNull(gate.verified(F.config(OutputFormat.JPEG), F.generation))
    }
    @Test fun `invalidated observations cannot revive after a late callback`() {
        val gate = BindingObservation(F.generation)
        gate.configured(F.generation)
        gate.invalidate()
        gate.streaming(F.generation)
        assertNull(gate.verified(F.config(OutputFormat.JPEG), F.generation))
    }
    @Test fun `JPEG readiness never verifies an arbitrary added output`() {
        val gate = BindingObservation(F.generation)
        gate.configured(F.generation); gate.streaming(F.generation)
        assertNull(gate.verified(F.config(OutputFormat.YUV_420_888), F.generation))
    }
    @Test fun `unknown or warm readings never clear an existing critical lockout`() {
        val gate = ThermalRecoveryGate(true)
        for (s in ThermalState.entries.filter { it != ThermalState.NOMINAL }) {
            gate.observe(s, 0, true)
            assertFalse(gate.observe(s, 60_000, true))
            assertTrue(gate.blocked)
        }
    }
    @Test fun `recovery needs continuous observed nominal foreground samples`() {
        val gate = ThermalRecoveryGate(true)
        for (t in 0L..29_000L step 1_000) assertFalse(gate.observe(ThermalState.NOMINAL, t, true))
        assertTrue(gate.observe(ThermalState.NOMINAL, 30_000, true))
        assertFalse(gate.blocked)
    }
    @Test fun `a long unobserved interval cannot establish thermal recovery`() {
        val gate = ThermalRecoveryGate(true)
        gate.observe(ThermalState.NOMINAL, 0, true)
        assertFalse(gate.observe(ThermalState.NOMINAL, 60_000, true))
    }
    @Test fun `backgrounding or nonnominal status restarts the cooling observation window`() {
        val gate = ThermalRecoveryGate(true, 3_000)
        gate.observe(ThermalState.NOMINAL, 0, true)
        gate.observe(ThermalState.NOMINAL, 2_000, false)
        assertFalse(gate.observe(ThermalState.NOMINAL, 4_000, true))
        gate.observe(ThermalState.LIGHT, 5_000, true)
        assertFalse(gate.observe(ThermalState.NOMINAL, 6_000, true))
        assertTrue(gate.observe(ThermalState.NOMINAL, 9_000, true))
    }
}
