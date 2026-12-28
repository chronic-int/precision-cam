package com.precisioncam.core.release

import org.junit.Assert.*
import org.junit.Test

class ReleaseNumberTest {
    @Test fun numbersAreComparedAsNumbers() {
        assertTrue(ReleaseNumber.of("0.10.0")!! > ReleaseNumber.of("0.9.9")!!); assertTrue(ReleaseNumber.of("1.0.0")!! > ReleaseNumber.of("0.99.99")!!)
        assertTrue(ReleaseNumber.of("0.7.1")!! > ReleaseNumber.of("0.7.0")!!); assertEquals(0, ReleaseNumber.of("0.7.0")!!.compareTo(ReleaseNumber(0, 7, 0)))
    }
    @Test fun anythingElseIsNoVersion() { for (text in listOf(null, "", "0.7", "v0.7.0", "0.7.0-beta", "0.7.0 ", "99999.0.0", "<script>", "0.7.0\n1.0.0")) assertNull(text, ReleaseNumber.of(text)) }
    @Test fun onlyPublishedBuildsAskForNewOnes() { assertEquals(ReleaseNumber(0, 6, 0), ReleaseNumber.installed("0.6.0-lab-dev")); assertNull(ReleaseNumber.installed("0.2.3-p2-lab-dev")); assertNull(ReleaseNumber.installed("0.2.3-f386433-lab-dev")) }
    @Test fun theSiteIsAskedOnceADay() {
        val day = ReleaseClock.EVERY_MILLIS; val now = 100 * day
        assertTrue(ReleaseClock.due(0, now)); assertFalse(ReleaseClock.due(now - day + 1, now)); assertTrue(ReleaseClock.due(now - day, now)); assertTrue(ReleaseClock.due(now + 1, now))
    }
}
