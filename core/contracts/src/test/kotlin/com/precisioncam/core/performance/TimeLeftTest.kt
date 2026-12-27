package com.precisioncam.core.performance

import org.junit.Assert.*
import org.junit.Test

class TimeLeftTest {
    @Test fun aSteadyPaceGivesTheRightTime() {
        val left = TimeLeft(); assertNull(left.next(0, 0f)); assertNull(left.next(1_000, 0.01f)); var last: Long? = null
        for (second in 2..50) last = left.next(second * 1_000L, second / 100f)
        assertEquals(50_000.0, checkNotNull(last).toDouble(), 3_000.0)
    }
    @Test fun aSlowerPhoneIsNoticedAndNewWorkStartsAfresh() {
        val left = TimeLeft(); for (second in 0..30) left.next(second * 1_000L, second / 100f)
        var last: Long? = null; for (second in 1..60) last = left.next(30_000 + second * 1_000L, 0.3f + second * 0.002f)
        assertEquals(290_000.0, checkNotNull(last).toDouble(), 30_000.0)
        assertNull(left.next(100_000, 0f))
    }
}
