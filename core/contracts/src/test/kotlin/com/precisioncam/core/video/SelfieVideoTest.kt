package com.precisioncam.core.video

import com.precisioncam.core.processing.PersonMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/** Films a person at arm's length: the hand follows them, so they hardly move in the picture while the room behind them swings. */
class SelfieVideoTest {
    private val w = 320; private val h = 180
    private fun swing(n: Int) = 0.05 * sin(n * 0.35) to 0.03 * sin(n * 0.27 + 1)
    private fun sway(n: Int) = 0.004 * sin(n * 0.9) to 0.002 * sin(n * 0.7)
    /** The person fills the middle with strong texture; the room is almost bare: two soft edges and a shadow. */
    private fun film(n: Int): GreyFrame { val random = java.util.Random(n.toLong()); val (rx, ry) = swing(n); val (px, py) = sway(n)
        return GreyFrame(w, h, ByteArray(w * h) { val x = it % w; val y = it / w; val a = x - px * w; val b = y - py * w
            val v = if (a in 110.0..210.0 && b > 30) 70 + 45 * sin(a * 0.55) * sin(b * 0.48) + 25 * sin(a * 0.21 + b * 0.33)
                else { val u = x - rx * w; val q = y - ry * w; 120 + 45 / (1 + Math.exp(-(q - 70 + u * 0.12) / 2.0)) + 30 / (1 + Math.exp(-(u - 62) / 2.0)) - 22 / (1 + Math.exp(-(u - 262) / 2.5)) + 0.03 * u }
            (v + random.nextGaussian() * 1.5).toInt().coerceIn(0, 255).toByte() }) }
    private fun person(n: Int): PersonMap { val side = 100; val (px, py) = sway(n); return PersonMap(side, h.toDouble() / w, FloatArray(side * side) { val x = (it % side + 0.5) / side * w - px * w; val y = (it / side + 0.5) / side * h - py * w; if (x in 108.0..212.0 && y > 28) 1f else 0f }, null, null) }
    private fun follow(count: Int, every: Int): List<SceneFollower.Moved> { val meter = MotionMeter(); val follower = SceneFollower(0); var last: MotionMeter.Prepared? = null
        return List(count) { n -> val now = MotionMeter.ready(film(n)); val moved = follower.next(meter.tracks(last, now), last, now); last = now; if (n % every == 0) follower.look(person(n)); moved } }

    @Test fun theRoomIsMeasuredAndNotThePersonBeforeIt() {
        val found = follow(50, 20); var worst = 0.0; var own = 0.0
        for (n in 1 until 50) { val (x, y) = swing(n); val (lx, ly) = swing(n - 1); val m = found[n].scenery; assertTrue("$n trust ${m.trust}", m.trust >= 0.3); worst = maxOf(worst, hypot(m.x - (x - lx), m.y - (y - ly)))
            val (px, py) = sway(n); val (qx, qy) = sway(n - 1); found[n].person?.let { own = maxOf(own, hypot(it.x - (px - qx), it.y - (py - qy))) } }
        assertTrue("room off by $worst", worst < 0.004); assertTrue("person known", found.drop(1).count { it.person != null } > 40); assertTrue("person off by $own", own < 0.004)
    }
    @Test fun theFinishedRoomIsCalmAlthoughThePersonStaysInTheHand() {
        val found = follow(70, 20); val plan = SteadyPath.plan(found.map { it.scenery }, h.toDouble() / w, 0.09)
        fun unrest(correct: Boolean): Double { val x = DoubleArray(70) { swing(it).first - if (correct) plan.placements[it].x else 0.0 }; val y = DoubleArray(70) { swing(it).second - if (correct) plan.placements[it].y else 0.0 }; return SteadyPath.trembling(x, y) }
        assertTrue("${unrest(true)} of ${unrest(false)}", unrest(true) < unrest(false) / 3)
    }
    @Test fun withoutAPersonItIsAnOrdinaryRecording() { val follower = SceneFollower(0); val meter = MotionMeter(); val a = MotionMeter.ready(film(0)); val b = MotionMeter.ready(film(1)); follower.next(null, null, a); follower.look(null); assertNull(follower.next(meter.tracks(a, b), a, b).person) }
    private fun wild(n: Int) = 0.30 * sin(n * 0.16) + 0.006 * sin(n * 2.1)
    /** The hand swings much further than the margin reaches. The picture may swing along, but it must never hit a wall and jump. */
    @Test fun aWildSwingIsFollowedWithoutJumps() {
        val motions = List(150) { n -> FrameMotion(wild(n) - wild(n - 1), 0.0) }; val plan = SteadyPath.plan(motions, 0.5625, 0.09); var sum = 0.0
        val seen = DoubleArray(150) { if (it > 0) sum += motions[it].x; sum - plan.placements[it].x }; val steps = (1 until 149).map { abs(seen[it + 1] - 2 * seen[it] + seen[it - 1]) }
        // The swing itself bends by 0.30 * 0.16 squared at most; a wall would add a kick on top of it.
        assertTrue("largest ${steps.max()}", steps.max() < 0.30 * 0.16 * 0.16 * 1.35)
    }
    @Test fun framesAreInventedOnlyWhereTheyConvince() {
        val still = List(120) { FrameMotion(0.002, 0.0) }; val same = List<FrameMotion?>(120) { FrameMotion(0.002, 0.0) }
        assertTrue(VideoFinishPolicy.calm(still, same).all { it }); assertTrue(VideoFinishPolicy.calm(still, emptyList()).all { it })
        val apart = List<FrameMotion?>(120) { FrameMotion(if (it in 50..70) 0.012 else 0.002, 0.0) }; val calm = VideoFinishPolicy.calm(still, apart)
        assertTrue(calm[20] && calm[110]); assertFalse(calm[60]); assertFalse(calm[46]); assertFalse(calm[75])
        val times = LongArray(120) { it * 33_333L }; val frames = VideoFinishPolicy.steady(times, true, calm); assertTrue(frames.none { it.part < 1f && !calm[it.sources.last] }); assertTrue(frames.any { it.part < 1f }); assertEquals(120, frames.count { it.part == 1f })
        assertEquals(0.09 * 0.85, VideoFinishPolicy.margin(SteadyChoice.NORMAL, selfie = true), 1e-9)
    }
    @Test fun theVeilOfAWindowIsTakenFromTheSkin() {
        val clear = FaceColour(130f, 85f, 65f, 17f); val veil = floatArrayOf(18f, 34f, 42f); val pale = FaceColour(130 * 0.7f + veil[0], 85 * 0.7f + veil[1], 65 * 0.7f + veil[2], 50f)
        val times = LongArray(210) { it * 33_333L }; val looks = List(10) { Triple(it * 21, if (it in 5..6) pale else clear, 110 as Int?) }; val plan = PersonColour.plan(looks, times, emptyList())
        assertEquals(0f, plan.veil[30].max(), 0.001f); assertEquals(1f, plan.warmth[30], 0.02f); val v = plan.veil[115]; assertTrue("${v.toList()}", v[2] > v[0] && v[1] in 0.06f..0.2f)
        fun ratio(c: FaceColour, v: FloatArray) = ((c.red / 255 - v[0]) / (1 - v[0])) / ((c.green / 255 - v[1]) / (1 - v[1]))
        assertTrue(ratio(pale, v) > ratio(pale, FloatArray(3)) + 0.12)
        // Nothing jumps, and a recording with only a few looks is left alone.
        assertTrue((1 until 210).all { abs(plan.veil[it][1] - plan.veil[it - 1][1]) < 0.012f }); assertEquals(0f, PersonColour.plan(looks.subList(5, 7), times, emptyList()).veil[115].max(), 0f)
    }
    @Test fun aFaceIsExposedAsInItsOwnBetterMoments() {
        assertEquals(LightPath.FACE, LightPath.wanted(emptyList()), 0.0); assertEquals(110.0, LightPath.wanted(List(100) { if (it < 40) 70 else 110 }), 0.0); assertEquals(LightPath.FACE, LightPath.wanted(List(50) { 30 }), 0.0)
        assertEquals(1.0, LightPath.expose(110, 110.0), 0.0); assertTrue(LightPath.expose(70, 110.0) in 1.2..1.6); assertTrue(LightPath.expose(170, 110.0) in 0.5..0.85)
        assertTrue(LightPath.need(70, 120, 110.0) > LightPath.need(100, 120, 110.0))
    }
    @Test fun aFaceGivesItsColourAndHairDoesNot() {
        val side = 64; val upright = IntArray(side * side) { val x = it % side; val y = it / side; val c = if (x !in 20..44 || y < 10) intArrayOf(200, 200, 205) else if (y < 17) intArrayOf(20, 18, 17) else if (y < 40) intArrayOf(130, 85, 65) else intArrayOf(16, 16, 18); (c[0] shl 16) or (c[1] shl 8) or c[2] }
        val map = PersonMap(100, 1.0, FloatArray(10_000) { val x = (it % 100 + 0.5f) * 0.64f; val y = (it / 100 + 0.5f) * 0.64f; if (x in 20.5f..44.0f && y > 10.5f) 1f else 0f }, null, null); val found = FaceColour.of(map, upright, side, 0)
        assertNotNull(found); assertEquals(130f, found!!.red, 1f); assertEquals(65f, found.blue, 1f); assertTrue("${found.dark}", found.dark < 22)
    }
}
