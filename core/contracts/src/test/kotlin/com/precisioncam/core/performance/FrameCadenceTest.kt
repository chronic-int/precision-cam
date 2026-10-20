package com.precisioncam.core.performance

import org.junit.Assert.*
import org.junit.Test

class FrameCadenceTest {
    @Test fun emptyAndFirstFrameAreUnknownRatherThanZeroLatency() {
        val values = FrameCadence()
        assertNull(values.snapshot().p95Nanos)
        values.observe(1)
        assertEquals(0, values.snapshot().intervals)
    }
    @Test fun boundedWindowReportsGapsAndResetsWithoutSortingOnEveryFrame() {
        val values = FrameCadence(3)
        listOf(1L, 11, 31, 61, 101).forEach(values::observe)
        assertEquals(CadenceSnapshot(3, 0, 30, 40, 40), values.snapshot())
        values.reset()
        assertNull(values.snapshot().maxNanos)
    }
    @Test fun duplicateReorderedAndInvalidTimesNeverBecomeFastFrames() {
        val values = FrameCadence()
        listOf(100L, 0, -1, 100, 99, Long.MAX_VALUE).forEach(values::observe)
        assertEquals(4, values.snapshot().rejectedTimestamps)
        assertEquals(Long.MAX_VALUE - 100, values.snapshot().p95Nanos)
    }
}
