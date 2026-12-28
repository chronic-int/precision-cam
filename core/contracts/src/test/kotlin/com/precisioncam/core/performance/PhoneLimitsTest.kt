package com.precisioncam.core.performance

import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.FrameRate
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneLimitsTest {
    private val strong = PhoneMeasures(30.0, 250, 1_800, true)
    @Test fun `a strong phone starts with everything`() { assertEquals(FrameRate.SMOOTH, PhoneLimits.rate(strong)); assertEquals(PhotoProfile.MAXIMUM_QUALITY, PhoneLimits.profile(strong)) }
    @Test fun `a phone that stutters is slow or gives no sixty starts with less`() {
        for (weak in listOf(strong.copy(flow = 18.0), strong.copy(engineMillis = 9_000), strong.copy(flow = null), strong.copy(engineMillis = null))) { assertEquals("$weak", FrameRate.STEADY, PhoneLimits.rate(weak)); assertEquals("$weak", PhotoProfile.PRECISION_ADAPTIVE, PhoneLimits.profile(weak)) }
        assertEquals("Calculated pictures are never the start", FrameRate.STEADY, PhoneLimits.rate(strong.copy(sixty = false)))
        assertEquals(PhotoProfile.PRECISION_ADAPTIVE, PhoneLimits.profile(strong.copy(betweenMillis = 1_100))); assertEquals(PhotoProfile.PRECISION_ADAPTIVE, PhoneLimits.profile(strong.copy(betweenMillis = null)))
    }
}
