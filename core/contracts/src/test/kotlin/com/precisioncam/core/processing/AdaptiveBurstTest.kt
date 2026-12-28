package com.precisioncam.core.processing

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveBurstTest {
    @Test fun daylightTakesOnePhotoAndARoomSeveral() {
        assertEquals(1, AdaptiveBurst.frames(50, 1_000_000, burnt = false, moving = false)); assertEquals(1, AdaptiveBurst.frames(200, 20_000_000, burnt = false, moving = false))
        assertEquals(3, AdaptiveBurst.frames(400, 20_000_000, burnt = false, moving = false)); assertEquals(4, AdaptiveBurst.frames(400, 66_000_000, burnt = false, moving = false)); assertEquals(4, AdaptiveBurst.frames(1_600, 40_000_000, burnt = false, moving = false))
    }
    @Test fun burntLightNeedsADarkerPhotoAndMovementASingleOne() {
        assertEquals(3, AdaptiveBurst.frames(50, 1_000_000, burnt = true, moving = false)); assertEquals(3, AdaptiveBurst.frames(null, null, burnt = true, moving = false))
        assertEquals(1, AdaptiveBurst.frames(3_200, 66_000_000, burnt = true, moving = true)); assertEquals("Unknown light", 1, AdaptiveBurst.frames(null, null, burnt = false, moving = false))
    }
}
