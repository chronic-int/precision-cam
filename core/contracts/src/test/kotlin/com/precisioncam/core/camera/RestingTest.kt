package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class RestingTest {
    private fun held(tremor: Double, seconds: Double = 2.0): Resting { val random = Random(3); return Resting().also { phone ->
        for (i in 0 until (seconds * 60).toInt()) phone.add(i * 16_666_667L, (random.nextGaussian() * tremor).toFloat(), (9.81 + random.nextGaussian() * tremor).toFloat(), (random.nextGaussian() * tremor).toFloat()) } }
    @Test fun aTableIsStillAndAHandIsNot() {
        assertTrue(held(0.015).still); assertFalse(held(0.06).still); assertFalse("Too short", held(0.01, 0.4).still); assertFalse(Resting().still)
    }
    @Test fun aPhoneThatWasJustPutDownCountsAfterAMoment() {
        val phone = Resting(); val random = Random(1); fun add(i: Int, tremor: Double) = phone.add(i * 20_000_000L, (random.nextGaussian() * tremor).toFloat(), 0f, 9.8f)
        for (i in 0 until 100) add(i, 0.4); assertFalse(phone.still)
        for (i in 100 until 130) add(i, 0.01); assertFalse(phone.still)
        for (i in 130 until 180) add(i, 0.01); assertTrue(phone.still)
    }
    @Test fun aLongerExposureKeepsTheLightAndLosesTheSensitivity() {
        val (iso, nanos) = checkNotNull(Resting.exposure(1_600, 100_000_000, 100..3_200, 30_000_000_000)); assertEquals(600_000_000, nanos); assertEquals(266, iso)
        assertEquals("Nobody waits longer", 800_000_000L, Resting.exposure(3_200, 300_000_000, 100..3_200, 30_000_000_000)?.second)
        assertEquals(250_000_000L, Resting.exposure(1_600, 100_000_000, 100..3_200, 250_000_000)?.second)
        assertNull("Already the lowest", Resting.exposure(100, 20_000_000, 100..3_200, 1_000_000_000)); assertNull(Resting.exposure(1_600, 100_000_000, 100..3_200, 120_000_000))
    }
}
