package com.precisioncam.core.video

import com.precisioncam.core.processing.PersonMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln

class VideoLightTest {
    @Test fun onlyADarkFaceIsOpenedMuch() {
        assertEquals(1.0, LightPath.need(100, 120), 0.0); assertEquals(1.0, LightPath.need(null, 120), 0.0)
        assertTrue(LightPath.need(20, 120) > 2.8); assertEquals(LightPath.MOST, LightPath.need(3, 10), 0.0)
        assertTrue(LightPath.need(null, 10) <= 1.3); assertTrue(LightPath.need(40, 90) < LightPath.need(20, 90))
    }
    @Test fun lightChangesGentlyAndBeforeItIsNeeded() {
        val times = LongArray(120) { it * 33_333L }; val needs = DoubleArray(120) { if (it < 60) 1.0 else 3.0 }; val path = LightPath.smooth(needs, times)
        assertTrue("It rises before the person is dark: ${path[50]}", path[50] > 1.05); assertEquals(1.0, path[5], 0.01); assertEquals(3.0, path[115], 0.01)
        assertTrue(path.toList().zipWithNext { a, b -> ln(b) - ln(a) }.all { it in -1e-9..0.05 })
    }
    @Test fun aSingleWrongLookDoesNotFlash() {
        val times = LongArray(90) { it * 33_333L }; val path = LightPath.smooth(DoubleArray(90) { if (it in 44..46) 3.0 else 1.0 }, times)
        assertTrue("${path.max()}", path.max() < 1.16)
    }
    /** Left half a dark person with texture, right half a bright window. */
    private fun backlit() = GreyFrame(180, 320, ByteArray(180 * 320) { val x = it % 180; val y = it / 180; (if (x < 90) 20 + (x * 7 + y * 13) % 5 else 245).toByte() })
    @Test fun aDarkSideOpensAndTheBrightOneStays() {
        val field = LightField(180, 320).apply { measure(backlit()) }; fun at(x: Int) = 160 * 180 + x
        assertTrue(field.gain(at(40), 22 / 255f, 3f) > 2.4f); assertEquals(1f, field.gain(at(140), 245 / 255f, 3f), 0.001f)
        // Next to the edge both sides are treated as they are in their middle, so no bright rim appears.
        assertTrue(abs(field.gain(at(88), 22 / 255f, 3f) / field.gain(at(40), 22 / 255f, 3f) - 1) < 0.12); assertTrue(field.gain(at(92), 245 / 255f, 3f) < 1.03f)
    }
    @Test fun theSlopeAndOffsetFitIntoATexture() {
        val field = LightField(180, 320); val random = java.util.Random(3); repeat(3) { field.measure(GreyFrame(180, 320, ByteArray(180 * 320).also(random::nextBytes))) }
        assertTrue(field.slope.all { it in -0.001f..1.001f } && field.offset.all { it in -0.001f..1.001f })
    }
    @Test fun theFaceIsFoundInAFrameThatLiesOnItsSide() {
        // Upright the person stands in the middle, with the head in the upper half.
        val side = 100; val person = PersonMap(side, 16 / 9.0, FloatArray(side * side) { val x = it % side; val y = it / side; if (x in 35..65 && y > 20) 1f else 0f }, null, null)
        fun frame(turn: Int): GreyFrame { val w = if (turn % 180 == 0) 180 else 320; val h = if (turn % 180 == 0) 320 else 180; val data = ByteArray(w * h) { 200.toByte() }
            for (v in 60 until 300) for (u in 55 until 125) { val (x, y) = when (turn) { 90 -> v to 179 - u; 180 -> 179 - u to 319 - v; 270 -> 319 - v to u; else -> u to v }; data[y * w + x] = 30 }
            return GreyFrame(w, h, data) }
        for (turn in listOf(0, 90, 180, 270)) assertEquals("Turned by $turn", 30, LightPath.face(person, frame(turn), turn))
    }
}
