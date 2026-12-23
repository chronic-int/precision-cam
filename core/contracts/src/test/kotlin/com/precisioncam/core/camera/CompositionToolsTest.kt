package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CompositionToolsTest {
    private val g = 9.81
    /** Gravity reading of an upright device turned clockwise, as seen by the photographer. */
    private fun reading(clockwise: Double, level: HorizonLevel = HorizonLevel()): Float? {
        val a = Math.toRadians(clockwise)
        return level.update((-g * sin(a)).toFloat(), (g * cos(a)).toFloat(), 0f)
    }
    @Test fun uprightAndLandscapeHoldsAreLevel() {
        for (hold in listOf(0.0, 90.0, 180.0, 270.0)) {
            val tilt = reading(hold)!!
            assertEquals(0f, tilt, 0.05f); assertTrue(HorizonLevel.isLevel(tilt))
        }
    }
    @Test fun horizonIsDrawnAgainstTheDeviceRotationInEveryHold() {
        for (hold in listOf(0.0, 90.0, 180.0, 270.0)) {
            assertEquals(-10f, reading(hold + 10)!!, 0.05f)
            assertEquals(10f, reading(hold - 10)!!, 0.05f)
        }
    }
    @Test fun toleranceIsOneDegree() {
        assertTrue(HorizonLevel.isLevel(reading(0.9)!!)); assertFalse(HorizonLevel.isLevel(reading(1.5)!!))
    }
    @Test fun rollIsUndefinedWhenPointingUpOrDownOrWithoutAReading() {
        assertNull(HorizonLevel().update(0.2f, 0.3f, 9.8f)); assertNull(HorizonLevel().update(0.2f, 0.3f, -9.8f))
        assertNull(HorizonLevel().update(0f, 0f, 0f)); assertNull(HorizonLevel().update(Float.NaN, 9.8f, 0f))
    }
    @Test fun invalidReadingDoesNotPoisonLaterOnes() {
        val level = HorizonLevel(); reading(0.0, level)
        level.update(Float.NaN, 0f, 0f)
        assertEquals(0f, reading(0.0, level)!!, 0.05f)
    }
    @Test fun turningPastTheAxisBoundaryConvergesWithoutAveragingOppositeAngles() {
        val level = HorizonLevel(); reading(44.0, level)
        repeat(60) { reading(46.0, level) }
        assertEquals(44f, reading(46.0, level)!!, 0.2f)
    }
    @Test fun timerOffersOffThreeAndTenSeconds() = assertEquals(listOf(0, 3, 10), SelfTimer.entries.map { it.seconds })
}
