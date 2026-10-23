package com.precisioncam.core.camera

import com.precisioncam.core.ContractFixtures as F
import org.junit.Assert.*
import org.junit.Test

class ConflatedZoomTest {
    private fun engine() = ConflatedZoom(F.generation, ZoomRange(0.5, 8.0), 1.0)
    @Test fun aThousandInputsConflateToOneLatestCommandWithoutWaitingForAnOldFuture() {
        val zoom = engine()
        zoom.request(2.0, ZoomInput.PINCH, 0); val old = zoom.take(0, true)!!
        repeat(1000) { zoom.request(1.0 + it / 200.0, ZoomInput.PINCH, 1_000_000) }
        assertNull(zoom.take(16_000_000, true))
        val next = zoom.take(32_000_000, true)!!
        assertEquals(5.995, next.ratio, 0.000001)
        assertFalse(zoom.complete(old, ZoomCompletion.CANCELLED, 33_000_000))
        assertEquals(1.0, zoom.snapshot().confirmedRatio, 0.0)
        assertTrue(zoom.complete(next, ZoomCompletion.ACKNOWLEDGED, 50_000_000))
        assertEquals(next.ratio, zoom.snapshot().confirmedRatio, 0.0)
        assertEquals(2L, zoom.diagnostics().submissions)
        assertEquals(999L, zoom.diagnostics().coalescedTargets)
        assertEquals(1L, zoom.diagnostics().expectedCancellations)
    }
    @Test fun rapidReversalUsesLatestTargetAndObservationDoesNotPretendToBeSensorConfirmation() {
        val zoom = engine()
        zoom.request(8.0, ZoomInput.PINCH, 0); val old = zoom.take(0, true)!!
        zoom.observe(F.generation, 8.0, 1)
        assertEquals(1.0, zoom.snapshot().confirmedRatio, 0.0)
        zoom.request(0.5, ZoomInput.PINCH, 2); val next = zoom.take(32_000_000, true)!!
        zoom.complete(old, ZoomCompletion.ACKNOWLEDGED, 33_000_000)
        assertEquals(0.5, zoom.snapshot().requestedRatio, 0.0)
        zoom.complete(next, ZoomCompletion.ACKNOWLEDGED, 40_000_000)
        assertEquals(0.5, zoom.snapshot().confirmedRatio, 0.0)
    }
    @Test fun boundariesInvalidNumbersAndFovMappingAreExplicit() {
        val zoom = engine(); assertFalse(zoom.request(Double.NaN, ZoomInput.PINCH, 0))
        zoom.request(-3.0, ZoomInput.PINCH, 0); assertEquals(0.5, zoom.take(0, true)!!.ratio, 0.0)
        zoom.request(99.0, ZoomInput.LINEAR_SLIDER, 1); assertEquals(8.0, zoom.take(32_000_000, true)!!.ratio, 0.0)
        val range = ZoomRange(1.0, 8.0)
        assertNotEquals(4.5, range.ratio(0.5), 0.001)
        repeat(101) { val p = it / 100.0; assertEquals(p, range.linear(range.ratio(p)), 0.000001) }
        assertEquals(0.0, ZoomRange(1.0, 1.0).linear(1.0), 0.0)
    }
    @Test fun generationInvalidationRejectsOldResultsAndCannotCarryTargetsAcrossCameraSwitch() {
        val old = engine(); old.request(3.0, ZoomInput.PINCH, 0); val command = old.take(0, true)!!
        old.invalidate(); assertFalse(old.complete(command, ZoomCompletion.ACKNOWLEDGED, 5))
        assertFalse(old.request(2.0, ZoomInput.PINCH, 6)); assertNull(old.take(100_000_000, true))
        val fresh = ConflatedZoom(F.generation.copy(number = 99), ZoomRange(1.0, 2.0), 1.0)
        fresh.observe(F.generation, 2.0, 5); assertEquals(1.0, fresh.snapshot().observedRatio, 0.0)
        assertFalse(fresh.complete(command, ZoomCompletion.ACKNOWLEDGED, 6))
    }
    @Test fun readinessGuardsAndTimeoutDoNotDisableOtherControlsOrAutomaticallyRetry() {
        val zoom = engine(); zoom.request(2.0, ZoomInput.PINCH, 0)
        assertNull(zoom.take(0, false)); val command = zoom.take(1, true)!!
        assertFalse(zoom.expire(4_000_000_000)); assertTrue(zoom.expire(4_000_000_001))
        assertEquals(ZoomFailure.TIMEOUT, zoom.snapshot().failure); assertFalse(zoom.hasWork)
        assertFalse(zoom.complete(command, ZoomCompletion.ACKNOWLEDGED, 5_000_000_000))
        assertEquals(1.0, zoom.snapshot().confirmedRatio, 0.0)
    }
    @Test fun sliderAndAccessibilityHaveSameFovMappingAndDiagnosticsAreBounded() {
        for (source in listOf(ZoomInput.LINEAR_SLIDER, ZoomInput.ACCESSIBILITY)) {
            val zoom = engine(); zoom.request(0.75, source, 0)
            val command = zoom.take(0, true)!!; assertEquals(0.75, command.linear!!, 0.0)
            assertEquals(ZoomRange(0.5, 8.0).ratio(0.75), command.ratio, 0.0)
        }
        val zoom = engine()
        repeat(200) { i ->
            val t = i * 200_000_000L
            zoom.request(if (i % 2 == 0) 2.0 else 1.0, ZoomInput.RATIO_ACTION, t)
            val c = zoom.take(t, true)!!; zoom.observe(F.generation, c.ratio, t + 2); zoom.complete(c, ZoomCompletion.ACKNOWLEDGED, t + 3)
        }
        assertEquals(64, zoom.diagnostics().inputToCommand.samples)
        assertEquals(64, zoom.diagnostics().commandToAcknowledgement.samples)
        assertNull(engine().diagnostics().inputToCommand.medianMillis)
    }
    @Test fun duplicatePendingIntentSettlesWithoutASecondHardwareCommandAndCurrentFailureIsDistinct() {
        val zoom = engine(); zoom.request(2.0, ZoomInput.PINCH, 0); val c = zoom.take(0, true)!!
        zoom.request(2.0, ZoomInput.PINCH, 1); zoom.complete(c, ZoomCompletion.ACKNOWLEDGED, 2)
        assertTrue(zoom.snapshot().pending)
        assertNull(zoom.take(32_000_000, true)); assertFalse(zoom.snapshot().pending)
        zoom.request(3.0, ZoomInput.PINCH, 33_000_000); val next = zoom.take(64_000_000, true)!!
        assertTrue(zoom.complete(next, ZoomCompletion.CANCELLED, 65_000_000))
        assertEquals(ZoomFailure.INTERRUPTED, zoom.snapshot().failure)
        assertEquals(0L, zoom.diagnostics().expectedCancellations)
        assertEquals(1L, zoom.diagnostics().failures)
    }
    @Test fun acknowledgementPastDeadlineCannotBeAcceptedWhenTheMainTimerWasDelayed() {
        val zoom = engine(); zoom.request(2.0, ZoomInput.PINCH, 0); val command = zoom.take(0, true)!!
        assertTrue(zoom.complete(command, ZoomCompletion.ACKNOWLEDGED, 4_000_000_000))
        assertEquals(ZoomFailure.TIMEOUT, zoom.snapshot().failure)
        assertEquals(1.0, zoom.snapshot().confirmedRatio, 0.0)
        assertFalse(zoom.hasWork)
    }
}
