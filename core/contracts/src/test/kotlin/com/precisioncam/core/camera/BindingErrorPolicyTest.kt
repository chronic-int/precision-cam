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
    @Test fun aBusyPhoneDoesNotLoseItsLargePhotosForGood() {
        assertEquals(SilentSizes.Answer.TRY_AGAIN, SilentSizes.answer(refused = false, silences = 1, earlierRuns = 0))
        assertEquals(SilentSizes.Answer.TRY_AGAIN, SilentSizes.answer(refused = false, silences = 1, earlierRuns = 5))
        assertEquals(SilentSizes.Answer.SMALLER_FOR_NOW, SilentSizes.answer(refused = false, silences = 2, earlierRuns = 0))
        assertEquals(SilentSizes.Answer.SMALLER_FROM_NOW_ON, SilentSizes.answer(refused = false, silences = 2, earlierRuns = 1))
    }
    @Test fun aRefusedSizeIsRememberedAtOnce() {
        for (silences in 0..3) assertEquals(SilentSizes.Answer.SMALLER_FROM_NOW_ON, SilentSizes.answer(refused = true, silences, earlierRuns = 0))
    }
    @Test fun aLostCameraIsOpenedAgainEverMorePatientlyAndNotForEver() {
        val waits = generateSequence(0) { it + 1 }.map(Reopening::wait).takeWhile { it != null }.map { it!! }.toList()
        assertEquals(waits.sorted(), waits); assertTrue(waits.size in 3..6 && waits.sum() < 20_000)
    }
}
