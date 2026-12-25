package com.precisioncam.core.video

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class EvenColourTest {
    private val side = EvenMeter.SIDE; private val random = java.util.Random(5)
    /** Broad patches of many colours, wider than the picture, over which it can move. */
    private val scene = Array(200 * side) { i -> val x = i % 200 / 7; val y = i / 200 / 6; val r = java.util.Random(x * 91L + y * 7_919L).apply { nextInt() }; FloatArray(3) { 0.2f + 0.5f * r.nextFloat() } }
    private fun seen(left: Int, gains: FloatArray) = ByteArray(side * side * 3) { val at = it / 3; val v = EvenPath.apply(scene[at / side * 200 + at % side + left][it % 3], gains[it % 3]); (v * 255 + random.nextFloat() * 2 - 1).toInt().coerceIn(0, 255).toByte() }
    private fun times(n: Int) = LongArray(n) { it * 33_333L }

    @Test fun aCameraThatPumpsIsTakenBackWhileThePictureMoves() {
        // Halfway the camera reacts to a lamp within a third of a second: brighter, and warmer.
        val own = List(120) { val f = ((it - 60) / 10f).coerceIn(0f, 1f); floatArrayOf(1 + 0.7f * f, 1 + 0.5f * f, 1 + 0.35f * f) }
        val meter = EvenMeter(); val changes = own.mapIndexed { i, g -> meter.next(seen(i, g), if (i == 0) FrameMotion.NONE else FrameMotion(-1.0 / side, 0.0), 1.0) }
        val gains = EvenPath.plan(changes, times(120)); val shown = List(120) { FloatArray(3) { c -> own[it][c] * gains[it][c] } }
        fun quickest(of: List<FloatArray>, c: Int) = of.zipWithNext { a, b -> abs(kotlin.math.ln(b[c] / a[c])) }.max()
        assertTrue("${quickest(own, 1)} and then ${quickest(shown, 1)}", quickest(shown, 1) < quickest(own, 1) * 0.35f)
        fun warmth(of: List<FloatArray>) = of.map { it[0] / it[2] }.zipWithNext { a, b -> abs(b - a) }.max()
        assertTrue("${warmth(own)} and then ${warmth(shown)}", warmth(shown) < warmth(own) * 0.25f)
        assertTrue("Far from the change nothing happens", gains.take(8).all { g -> g.all { abs(it - 1) < 0.05f } })
    }
    @Test fun aNewSceneIsNoChangeOfTheCamera() {
        val same = floatArrayOf(1f, 1f, 1f); val meter = EvenMeter(); val changes = List(100) { meter.next(seen(it, same), if (it == 0) FrameMotion.NONE else FrameMotion(-1.0 / side, 0.0), 1.0) }
        assertTrue(EvenPath.plan(changes, times(100)).all { g -> g.all { abs(it - 1) < 0.02f } })
    }
    @Test fun aBlurredFrameSaysNothing() { val meter = EvenMeter(); val g = floatArrayOf(1f, 1f, 1f); meter.next(seen(0, g), FrameMotion.NONE, 1.0); assertNull(meter.next(seen(9, g), FrameMotion.NONE, 1.0))
        assertEquals(1f, EvenPath.plan(List(5) { null }, times(5))[3][0], 1e-6f) }
    @Test fun whiteStaysWhite() { assertEquals(1f, EvenPath.apply(1f, 1.8f), 1e-6f); assertEquals(1f, EvenPath.apply(1f, 0.6f), 1e-6f); assertEquals(0f, EvenPath.apply(0f, 1.8f), 1e-6f) }
    @Test fun sixtyFramesComeFromThirty() {
        val times = longArrayOf(1_000, 34_333, 67_666, 1_067_666, 1_084_332); val frames = VideoFinishPolicy.steady(times, smooth = true)
        assertEquals("Nothing is made up over a pause or where the phone was fast enough", 7, frames.size); assertEquals(listOf(1f, 0.5f, 1f, 0.5f, 1f, 1f, 1f), frames.map { it.part }); assertEquals(16_666L, frames[1].timeMicros)
        assertTrue(frames.zipWithNext { a, b -> b.timeMicros > a.timeMicros && b.sources.last >= a.sources.last }.all { it }); assertEquals(5, VideoFinishPolicy.steady(times).size)
    }
    @Test fun aBlurInAPanIsNoStop() {
        val motions = List(90) { if (it == 0 || it in 40..44) FrameMotion.NONE else FrameMotion(0.02, 0.0) }; val plan = SteadyPath.plan(motions, 0.5625, 0.12)
        assertTrue("${plan.before}", plan.before < SteadyPath.STILL)
    }
}
