package com.precisioncam.core.performance

import org.junit.Assert.*
import org.junit.Test

class FrameDeliveryTest {
    @Test fun cpuAndDispatchLagStayPairedWithTheWorstWallGap() {
        val d = FrameDelivery()
        d.observe(100, 90, 95, 20); d.observe(600, 570, 590, 30); d.observe(700, 680, 690, 90)
        val s = d.snapshot()
        assertEquals(500L, s.maxCallbackGapNanos); assertEquals(10L, s.cpuDuringMaxGapNanos)
        assertEquals(20L, s.dispatchLagAtMaxGapNanos); assertEquals(20L, s.p95DispatchLagNanos)
    }
    @Test fun rejectsMixedBackwardsClocksAndNeverInventsCpuMeasurement() {
        val d = FrameDelivery(2)
        d.observe(10, 20, 10, 0); assertEquals(1, d.snapshot().rejected)
        d.observe(10, 5, 10, -1); d.observe(20, 10, 20, 3)
        assertNull(d.snapshot().cpuDuringMaxGapNanos)
        d.observe(30, 25, 30, 4); assertEquals(2, d.snapshot().samples)
        d.reset(); assertEquals(0, d.snapshot().samples); assertNull(d.snapshot().maxCallbackGapNanos)
    }
}
