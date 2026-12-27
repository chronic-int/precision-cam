package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test

class WindowPulseTest {
    @Test fun aWindowThatDrawsOrRestsIsLeftAlone() {
        val busy = WindowPulse(); repeat(50) { assertFalse(busy.beat(waits = true, draws = it.toLong())) }
        val still = WindowPulse(); repeat(50) { assertFalse(still.beat(waits = false, draws = 7)) }
    }
    @Test fun oneSlowDrawingIsNoReasonToActButTwoLostBeatsAre() {
        val pulse = WindowPulse()
        assertFalse(pulse.beat(true, 714)); assertFalse(pulse.beat(true, 714)); assertTrue(pulse.beat(true, 714))
        // The attempt gets as much time before the next one.
        assertFalse(pulse.beat(true, 714)); assertTrue(pulse.beat(true, 714))
        assertFalse(pulse.beat(true, 715)); assertFalse(pulse.beat(true, 715)); assertTrue(pulse.beat(true, 715))
    }
    @Test fun timeSpentOutOfSightDoesNotCount() {
        val pulse = WindowPulse(); pulse.beat(true, 3); pulse.beat(true, 3); pulse.reset()
        assertFalse(pulse.beat(true, 3)); assertFalse(pulse.beat(true, 3)); assertTrue(pulse.beat(true, 3))
    }
}
