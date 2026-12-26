package com.precisioncam.core.camera

import com.precisioncam.core.ContractFixtures as F
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln

class ZoomMotionTest {
    private val range = ZoomRange(0.5, 8.0); private val frame = 33_000_000L
    private fun ZoomMotion.travel(start: Long = 0, every: Long = frame): List<Double> = buildList { var now = start; while (moving) { add(next(now)); now += every; check(size < 200) } }
    private fun steps(ratios: List<Double>, from: Double) = (listOf(from) + ratios).zipWithNext { a, b -> ln(b / a) }
    @Test fun aChosenRatioIsReachedInManySmallStepsThatBeginAndEndSlowly() {
        for ((from, to) in listOf(1.0 to 2.0, 2.0 to 1.0, 1.0 to 5.0, 0.5 to 8.0)) {
            val motion = ZoomMotion(range, from); motion.glide(to); val way = motion.travel(); val steps = steps(way, from).map { abs(it) }
            assertEquals(to, way.last(), 1e-9); assertTrue("$from to $to took ${way.size}", way.size in 10..32)
            assertTrue("Largest step ${steps.max()}", steps.max() < 0.17); assertTrue("Begins and ends slowly $steps", steps.first() < steps.max() / 2 && steps.last() < steps.max() / 2)
            assertTrue("One direction only", steps(way, from).all { it * ln(to / from) >= 0 })
        }
        val small = ZoomMotion(range, 1.0); small.glide(2.0); val large = ZoomMotion(range, 1.0); large.glide(2.0, 1.5); assertTrue(large.travel().size > small.travel().size)
    }
    @Test fun anotherChoiceOnTheWayTurnsWithoutAJolt() {
        val motion = ZoomMotion(range, 1.0); motion.glide(5.0); val way = mutableListOf<Double>(); var now = 0L; repeat(8) { way += motion.next(now); now += frame }
        motion.glide(1.0); way += motion.travel(now); val steps = steps(way, 1.0)
        assertEquals(1.0, way.last(), 1e-9); assertTrue("Speed changes gradually $steps", steps.zipWithNext { a, b -> abs(b - a) }.max() < 0.09); assertTrue(way.all { it in 0.999..5.001 })
        // The same direction, but a nearer target than the speed would like.
        val near = ZoomMotion(range, 1.0); near.glide(8.0); repeat(9) { near.next(it * frame) }; val at = near.ratio; near.glide(at * 1.1); assertTrue(near.travel(9 * frame).all { it <= at * 1.1 + 1e-9 })
    }
    @Test fun fingersAreFollowedCloselyButNeverJumpedAfter() {
        val motion = ZoomMotion(range, 1.0); var finger = 1.0; for (n in 0 until 20) { finger *= 1.03; motion.follow(finger); assertEquals("Close behind", 0.0, ln(finger / motion.next(n * frame)), 0.04) }
        motion.follow(8.0); val steps = steps(motion.travel(20 * frame), motion.ratio.let { finger }); assertTrue("A touch far away $steps", steps.max() < 0.17); assertEquals(8.0, motion.ratio, 1e-9)
    }
    @Test fun aBusyPhoneTakesLongerInsteadOfJumping() {
        val motion = ZoomMotion(range, 1.0); motion.glide(2.0); val steps = steps(motion.travel(every = 400_000_000), 1.0); assertTrue("$steps", steps.max() < 0.2)
        val rest = ZoomMotion(range, 1.0); rest.glide(2.0); rest.travel(); rest.glide(1.0); assertTrue("A long rest is no head start", rest.next(9_000_000_000) > 1.9)
        rest.glide(99.0); rest.travel(9_100_000_000); assertEquals(8.0, rest.ratio, 1e-9)
    }
    private fun engine() = ConflatedZoom(F.generation, range, 1.0, ZoomMotion(range, 1.0))
    @Test fun onlyTheLastCommandCarriesTheTargetAndTheIntentCountsOnce() {
        val zoom = engine(); zoom.request(2.0, ZoomInput.RATIO_ACTION, 0); val sent = mutableListOf<ZoomCommand>(); var now = 0L
        while (zoom.snapshot().pending) { zoom.take(now, true)?.let { sent += it }; if (sent.last().ratio == 2.0) zoom.complete(sent.last(), ZoomCompletion.ACKNOWLEDGED, now + 5_000_000); now += 16_500_000 }
        assertTrue("${sent.size}", sent.size in 10..18); assertEquals(sent.map { it.ratio }.sorted(), sent.map { it.ratio }); assertEquals(2.0, zoom.snapshot().requestedRatio, 0.0); assertEquals(2.0, zoom.snapshot().confirmedRatio, 0.0)
        assertTrue("One command for a picture", sent.zipWithNext { a, b -> b.sentNanos - a.sentNanos }.min() >= 30_000_000); assertEquals(1, zoom.diagnostics().inputToCommand.samples)
        zoom.request(1.0, ZoomInput.LINEAR_SLIDER, now); now += 100_000_000; val steps = mutableListOf<ZoomCommand>(); while (steps.lastOrNull()?.linear == null) { zoom.take(now, true)?.let { steps += it }; now += 33_000_000 }
        assertEquals("The exact place of the slider comes last", 1.0, steps.last().linear!!, 0.0); assertEquals(8.0, steps.last().ratio, 0.0)
    }
    @Test fun theShutterAndARefusedStepSkipTheRestOfTheWay() {
        val zoom = engine(); zoom.request(5.0, ZoomInput.RATIO_ACTION, 0); val first = zoom.take(0, true)!!; assertTrue(first.ratio < 1.1); assertEquals(first.ratio, zoom.position, 1e-9)
        zoom.hurry(); assertEquals(5.0, zoom.take(33_000_000, true)!!.ratio, 0.0)
        val refused = engine(); refused.request(5.0, ZoomInput.RATIO_ACTION, 0); val step = refused.take(0, true)!!; assertTrue(refused.complete(step, ZoomCompletion.FAILED, 5_000_000)); assertNull("Tried again first", refused.snapshot().failure)
        val direct = refused.take(33_000_000, true)!!; assertEquals(5.0, direct.ratio, 0.0); refused.complete(direct, ZoomCompletion.FAILED, 40_000_000); assertEquals(ZoomFailure.REJECTED, refused.snapshot().failure); assertFalse(refused.hasWork); assertEquals(1.0, refused.position, 1e-9)
    }
    @Test fun aGlideWaitsWhileControlsAreLocked() {
        val zoom = engine(); zoom.request(2.0, ZoomInput.RATIO_ACTION, 0); val before = zoom.take(0, true)!!.ratio; assertNull(zoom.take(50_000_000, false)); assertTrue(ln(zoom.take(3_000_000_000, true)!!.ratio / before) < 0.17)
    }
}
