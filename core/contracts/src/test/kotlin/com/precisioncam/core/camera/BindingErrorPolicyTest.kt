package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test

class BindingErrorPolicyTest {
    @Test fun criticalErrorsCannotBlindlyRetryAndStreamFallbackRequiresAnAlternative() {
        assertFalse(BindingErrorPolicy.automaticRetry(true, false, true))
        assertFalse(BindingErrorPolicy.automaticRetry(true, true, false))
        assertTrue(BindingErrorPolicy.automaticRetry(true, true, true))
        assertTrue(BindingErrorPolicy.automaticRetry(false, false, false))
    }

    @Test fun rejectedStreamConfigurationCanUseTheExistingScopedQualityFallback() {
        assertEquals(CameraError.BIND_FAILED, BindingErrorPolicy.failure(true))
        assertEquals(CameraError.CAMERA_DISCONNECTED, BindingErrorPolicy.failure(false))
    }
    @Test fun onlyUnverifiedBindingMayWaitForAnExplicitlyRecoverableFrameworkError() {
        for (preview in PreviewLifecycle.entries) {
            assertFalse(BindingErrorPolicy.awaitExistingDeadline(preview, false))
            assertEquals(preview == PreviewLifecycle.BINDING, BindingErrorPolicy.awaitExistingDeadline(preview, true))
        }
    }
}
