package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test

class ViewfinderPaceTest {
    private fun ms(value: Int) = value * 1_000_000L
    private fun reading(gap: Int, late: Int = gap + 4, exposure: Int? = 10, iso: Int? = 400, screen: Int = 17) = PaceReading(ms(gap), ms(late), exposure?.let(::ms), iso, 3200, ms(screen))
    private fun ViewfinderPace.over(seconds: Int, reading: PaceReading) = (0 until seconds).mapNotNull { next(reading) }
    @Test fun aFlowingViewfinderKeepsEverything() { val pace = ViewfinderPace()
        assertEquals(emptyList<PaceRelief>(), pace.over(60, reading(33))); assertEquals(emptyList<PaceRelief>(), pace.over(60, reading(42, 60)))
        repeat(20) { assertNull("One bad second is not a slow phone", pace.next(reading(33, 200))); assertNull(pace.next(reading(33))) }
        assertNull("Nothing measured", pace.next(PaceReading(null, null, null, null, null, null)))
    }
    @Test fun aRoomWithLittleLightGetsMoreSensitivityAndNightKeepsItsTime() {
        assertEquals(listOf(PaceRelief.QUICK_LIGHT), ViewfinderPace().over(30, reading(66, exposure = 60, iso = 800)))
        val night = ViewfinderPace(); night.over(30, reading(66, exposure = 60, iso = 800)); val full = reading(33, exposure = 33, iso = 3200)
        assertFalse(night.darkened(full)); assertFalse(night.darkened(full)); assertTrue("It got darker", night.darkened(full)); assertTrue(night.given.isEmpty())
        assertEquals("No wavering", emptyList<PaceRelief>(), night.over(30, reading(66, exposure = 60, iso = 1760)))
        assertEquals("There is none left", emptyList<PaceRelief>(), ViewfinderPace().over(30, reading(100, exposure = 98, iso = 3200)))
        assertEquals(emptyList<PaceRelief>(), ViewfinderPace().over(30, reading(66, exposure = 60, iso = null)))
    }
    @Test fun aSlowSessionIsMadeLighterStepByStep() { val pace = ViewfinderPace()
        assertEquals(listOf(PaceRelief.LIGHT_SESSION, PaceRelief.SMALL_SESSION), pace.over(60, reading(90)))
        val jerky = ViewfinderPace(); assertEquals(PaceRelief.LIGHT_SESSION, jerky.over(4, reading(33, 180)).single())
        assertEquals("Without its own times the session is to blame", PaceRelief.LIGHT_SESSION, ViewfinderPace().over(4, reading(90, exposure = null)).single())
        val known = ViewfinderPace(); known.reset(setOf(PaceRelief.LIGHT_SESSION)); assertEquals(listOf(PaceRelief.SMALL_SESSION), known.over(30, reading(90))); assertEquals(2, known.given.size)
    }
    @Test fun aScreenThatCannotKeepUpShowsThePlainPicture() { assertEquals(listOf(PaceRelief.PLAIN_SCREEN), ViewfinderPace().over(30, reading(33, screen = 80))) }
    @Test fun slowOnPurposeIsNotSlow() { assertEquals(emptyList<PaceRelief>(), ViewfinderPace().over(30, reading(42, 70)))
        val restarted = ViewfinderPace(); repeat(10) { assertNull(restarted.next(reading(90))); assertNull(restarted.next(reading(90))); restarted.restart() } }
}
