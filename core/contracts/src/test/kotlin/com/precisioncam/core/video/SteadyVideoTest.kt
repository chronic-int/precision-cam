package com.precisioncam.core.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Films a drawn landscape with a known hand, so every measured movement can be compared with the real one. */
class SteadyVideoTest {
    private val side = 512
    private val scene = java.util.Random(4).let { random -> val coarse = FloatArray(65 * 65) { random.nextFloat() * 180 + 30 }; val fine = FloatArray(129 * 129) { random.nextFloat() * 50 - 25 }
        fun at(g: FloatArray, n: Int, x: Float, y: Float): Float { val ix = x.toInt(); val iy = y.toInt(); val fx = x - ix; val fy = y - iy; return (g[iy * n + ix] * (1 - fx) + g[iy * n + ix + 1] * fx) * (1 - fy) + (g[(iy + 1) * n + ix] * (1 - fx) + g[(iy + 1) * n + ix + 1] * fx) * fy }
        FloatArray(side * side) { val x = it % side; val y = it / side; at(coarse, 65, x / 8f, y / 8f) + at(fine, 129, x / 4f, y / 4f) } }
    private fun look(x: Double, y: Double): Double { fun m(v: Double) = ((v % side) + side) % side
        val a = m(x); val b = m(y); val ix = floor(a).toInt(); val iy = floor(b).toInt(); val fx = a - ix; val fy = b - iy
        fun s(i: Int, j: Int) = scene[(j % side) * side + i % side]
        return (s(ix, iy) * (1 - fx) + s(ix + 1, iy) * fx) * (1 - fy) + (s(ix, iy + 1) * (1 - fx) + s(ix + 1, iy + 1) * fx) * fy }
    private data class Hand(val x: Double, val y: Double, val angle: Double = 0.0, val zoom: Double = 1.0)
    private val w = 320; private val h = 180
    /** [walker] is a block that moves on its own, and [rows] how much later the last row is read than the first, in frames. */
    private fun film(at: (Double) -> Hand, n: Int, seed: Long = n.toLong(), walker: Int? = null, rows: Double = 0.0): GreyFrame { val random = java.util.Random(seed)
        return GreyFrame(w, h, ByteArray(w * h) { val x = it % w - w / 2 + 0.5; val y = it / w - h / 2 + 0.5; val hand = at(n + rows * y / h); val c = cos(hand.angle) / hand.zoom; val s = sin(hand.angle) / hand.zoom
            val v = if (walker != null && it % w in walker until walker + 70 && it / w in 40 until 180) look((it % w - walker) * 2.0, it / w * 2.0 + 90) else look(c * x - s * y + hand.x * w + 1000, s * x + c * y + hand.y * w + 1000)
            (v + random.nextGaussian() * 2).toInt().coerceIn(0, 255).toByte() }) }
    private fun shaking(t: Double) = Hand(0.02 * sin(t * 0.5) + 0.006 * sin(t * 1.2 + 1), 0.018 * cos(t * 0.6) + 0.005 * sin(t * 1.1), 0.006 * sin(t * 0.5))

    @Test fun findsTheHandAndNotTheWalker() {
        val meter = MotionMeter(); meter.next(film(::shaking, 0, walker = 60)); var worst = 0.0
        for (n in 1..12) { val m = meter.next(film(::shaking, n, walker = 60 + n * 7)); val a = shaking(n.toDouble()); val b = shaking(n - 1.0)
            // The scene moves against the camera. Rotation about the centre leaves the shift nearly as it is.
            worst = maxOf(worst, abs(m.x + (a.x - b.x)), abs(m.y + (a.y - b.y)), abs(m.angle + (a.angle - b.angle))); assertTrue("trust ${m.trust}", m.trust > 0.5) }
        assertTrue("worst $worst", worst < 0.0012)
    }
    @Test fun followsAFastPanAndForgetsAnEmptyWall() {
        val meter = MotionMeter(); val pan = { t: Double -> Hand(t * 0.15, 0.0) }; meter.next(film(pan, 0)); val m = meter.next(film(pan, 1)); assertEquals(-0.15, m.x, 0.001); assertEquals(0.0, m.y, 0.001)
        val wall = GreyFrame(w, h, ByteArray(w * h) { 120 }); meter.reset(); meter.next(wall); assertEquals(0.0, meter.next(wall).trust, 0.0)
    }
    private fun motions(count: Int, rows: Double = 0.0, at: (Double) -> Hand): List<FrameMotion> { val meter = MotionMeter(); return List(count) { meter.next(film(at, it, rows = rows)) } }
    @Test fun aShakingHandBecomesATripodWithinItsMargin() {
        val plan = SteadyPath.plan(motions(90, at = ::shaking), h.toDouble() / w, 0.09)
        assertTrue("before ${plan.before} after ${plan.after}", plan.after < plan.before / 12)
        // No corner of any finished frame may lie outside the recording.
        for (p in plan.placements) for (cx in listOf(-0.5, 0.5)) for (cy in listOf(-0.5, 0.5)) { val y = cy * h / w; val c = cos(p.angle) * p.size; val s = sin(p.angle) * p.size
            val sy = s * cx + c * y + p.y; val sx = c * cx - s * y + p.x + p.rowX * sy; assertTrue("$p", abs(sx) <= 0.5005 && abs(sy + p.rowY * sy) <= h / 2.0 / w + 0.0005) }
    }
    @Test fun aPanStaysAPanAndATripodIsNotCropped() {
        val n = 120; val pan = DoubleArray(n) { (it - 40).coerceIn(0, 40) * 0.02 + 0.004 * sin(it * 1.3) }; val smooth = SteadyPath.smooth(pan, DoubleArray(n) { 0.08 })
        assertTrue(smooth.indices.all { abs(smooth[it] - pan[it]) <= 0.08 + 1e-9 }); assertTrue(smooth.last() - smooth.first() > 0.6)
        assertTrue(SteadyPath.trembling(smooth, DoubleArray(n)) < SteadyPath.trembling(pan, DoubleArray(n)) / 5)
        val still = SteadyPath.plan(List(60) { FrameMotion(0.00002 * (it % 2), 0.0) }, 0.5625, 0.09); assertEquals(0.0, still.margin, 0.0); assertEquals(FramePlacement.WHOLE, still.placements[7])
    }
    /** Somebody zooms while recording. The finished film must zoom just the same and stay as calm as the rest. */
    @Test fun zoomingWhileRecordingStaysAZoom() {
        val motion = com.precisioncam.core.camera.ZoomMotion(com.precisioncam.core.camera.ZoomRange(1.0, 8.0), 1.0); motion.glide(2.0, 1.4); val zoom = DoubleArray(80) { if (it < 30) 1.0 else motion.next(it * 33_333_333L) }
        val found = motions(80) { t -> shaking(t).copy(zoom = zoom[t.toInt()]) }; assertTrue("trust ${found.drop(1).minOf { it.trust }}", found.drop(1).all { it.trust > 0.5 })
        assertEquals("All of it is seen", kotlin.math.ln(2.0), abs(found.sumOf { it.scale }), 0.02)
        val plan = SteadyPath.plan(found, h.toDouble() / w, 0.11); val sizes = plan.placements.map { it.size }; val kept = 1 - 2 * plan.margin
        assertTrue("The zoom is not taken back: ${sizes.min()}..${sizes.max()}", sizes.all { abs(it / kept - 1) < 0.03 }); assertTrue("before ${plan.before} after ${plan.after}", plan.after < plan.before / 5)
    }
    @Test fun learnsHowSlowlyTheSensorReads() {
        val plan = SteadyPath.plan(motions(70, rows = 0.7, at = ::shaking), h.toDouble() / w, 0.09); assertEquals(0.7, plan.readout, 0.2)
        assertEquals(0.0, SteadyPath.plan(motions(70, at = ::shaking), h.toDouble() / w, 0.09).readout, 0.12)
    }
    @Test fun aFrameInBetweenShowsTheMiddleOfAMovement() {
        val still = { _: Double -> Hand(0.0, 0.0) }; val a = film(still, 0, walker = 100); val b = film(still, 1, walker = 112); val flow = BetweenFlow(w, h); flow.measure(a, b)
        fun at(x: Int, y: Int) = (y / BetweenFlow.CELL * flow.columns + x / BetweenFlow.CELL).let { Triple(flow.movement[it * 2] * w, flow.movement[it * 2 + 1] * w, flow.trust[it]) }
        assertEquals(12f, at(140, 100).first, 1f); assertEquals(0f, at(140, 100).second, 1f); assertEquals(0f, at(280, 60).first, 0.5f); assertTrue(at(140, 100).third > 0.9f)
        // A picture made from both halves is closer to the real middle than a plain mixture.
        val middle = film(still, 2, walker = 106); var made = 0L; var mixed = 0L
        for (y in 60 until 160) for (x in 110 until 170) { val (mx, my, _) = at(x, y)
            fun p(f: GreyFrame, px: Int, py: Int) = f.data[py * w + px].toInt() and 255
            val dx = mx.toInt(); val dy = my.toInt()
            made += abs((p(a, x - dx / 2, y - dy / 2) + p(b, x + dx - dx / 2, y + dy - dy / 2)) / 2 - p(middle, x, y)); mixed += abs((p(a, x, y) + p(b, x, y)) / 2 - p(middle, x, y)) }
        assertTrue("$made $mixed", made * 4 < mixed)
    }
    @Test fun timeRunsFasterOrSlowerWithoutGaps() {
        val times = LongArray(900) { it * 33_333L + 70 }; assertEquals(30.0, VideoFinishPolicy.rate(times), 0.1)
        assertEquals(5, VideoFinishPolicy.lapseSpeed(20_000)); assertEquals(30, VideoFinishPolicy.lapseSpeed(10 * 60_000)); assertEquals(120, VideoFinishPolicy.lapseSpeed(60 * 60_000))
        val lapse = VideoFinishPolicy.lapse(times, 10); assertEquals(90, lapse.size); assertEquals(0L, lapse[0].timeMicros); assertEquals(33_333L, lapse[1].timeMicros); assertTrue(lapse.all { it.sources.last - it.sources.first < VideoFinishPolicy.AVERAGED })
        val slow = VideoFinishPolicy.slow(times, 2); assertTrue(slow.size in 1795..1800); assertTrue(slow.zipWithNext().all { (a, b) -> b.timeMicros > a.timeMicros && b.sources.last >= a.sources.last })
        assertEquals(0.5f, slow[1].part, 0.02f); assertEquals(1f, slow[2].part, 0f); assertEquals(2, VideoFinishPolicy.slower(30.0)); assertEquals(4, VideoFinishPolicy.slower(60.0)); assertEquals(4, VideoFinishPolicy.slower(120.0)); assertEquals(8, VideoFinishPolicy.slower(240.0))
        assertTrue(VideoFinishPolicy.lapse(LongArray(0), 5).isEmpty())
    }
    @Test fun aSweepBecomesOneWidePicture() {
        for (upright in listOf(false, true)) {
            val speed = 0.02; val motions = List(100) { if (it == 0) FrameMotion.NONE else if (upright) FrameMotion(0.001 * sin(it * 1.0), -speed) else FrameMotion(-speed, 0.001 * sin(it * 1.0)) }
            val plan = checkNotNull(PanoramaPlanner.plan(motions, if (upright) 1.0 else 0.75)); assertEquals(upright, plan.upright); assertEquals(99 * speed + 1, plan.length, 0.15)
            val long = 200; val broad = 150; val canvas = PanoramaCanvas((plan.length * long).toInt() + 1, broad)
            fun colour(x: Double, y: Double, light: Float): Int { val v = (look(x, y) * light).toInt().coerceIn(0, 255); return (255 shl 24) or (v shl 16) or (v shl 8) or (v / 2) }
            for ((n, v) in plan.views.withIndex()) { val left = (v.along * long).toInt() + 60; val strip = IntArray(80 * broad); val light = 1f + 0.1f * (n % 3)
                for (y in 0 until broad) for (x in 0 until 80) strip[y * 80 + x] = colour(left + x.toDouble(), y.toDouble(), light); canvas.add(strip, 80, left) }
            // The first strip starts inside the canvas; nothing before it was seen.
            val picture = checkNotNull(canvas.picture(upright)); val seen = if (upright) picture.height else picture.width; assertTrue("$seen", seen in 380..540)
        }
        assertNull(PanoramaPlanner.plan(List(60) { FrameMotion(0.0002, 0.0) }, 0.75)); assertNotNull(PanoramaPlanner.plan(List(60) { FrameMotion(0.02, 0.0) }, 0.75))
    }
    @Test fun aSeamGoesAroundWhatMoved() {
        val canvas = PanoramaCanvas(200, 100); fun strip(blob: Boolean) = IntArray(120 * 100) { val x = it % 120; val y = it / 120; val v = if (blob && x in 90 until 110 && y in 30 until 60) 250 else 100; (255 shl 24) or (v shl 16) or (v shl 8) or v }
        canvas.add(strip(false), 120, 0); canvas.add(strip(false).also { s -> for (y in 30 until 60) for (x in 5 until 15) s[y * 120 + x] = (255 shl 24) or 0xfafafa }, 120, 80)
        val picture = checkNotNull(canvas.picture(false)); val row = IntArray(200); picture.read(45, 1, row); val bright = row.count { it and 255 > 200 }
        assertTrue("$bright", bright <= 2 || bright >= 8); assertEquals(200, picture.width); assertEquals(100, picture.height)
    }
    /** What a lens leaves at the ends of a real sweep: some columns without any picture and corners that get lower towards them. */
    @Test fun emptyCornersCostTheEndsAndNotThePicture() {
        val canvas = PanoramaCanvas(1_000, 200); val strip = IntArray(1_000 * 200) { i -> val x = i % 1_000; val y = i / 1_000; val edge = minOf(x, 999 - x); val missing = if (edge < 30) 200 else (120 - edge).coerceAtLeast(0) / 6
            if (y < missing || y >= 200 - missing) 0 else (255 shl 24) or 0x406080 }
        canvas.add(strip, 1_000, 0); val picture = checkNotNull(canvas.picture(false)); assertTrue("${picture.width} x ${picture.height}", picture.width in 850..940 && picture.height >= 170)
    }
    @Test fun onlyTheCopyOfALongRecordingCanWait() {
        assertTrue(VideoFinishPolicy.canWait(VideoFinish.STEADY, 120_000)); assertFalse(VideoFinishPolicy.canWait(VideoFinish.STEADY, 119_999))
        for (kind in VideoFinish.entries - VideoFinish.STEADY) assertFalse(VideoFinishPolicy.canWait(kind, 3_600_000))
    }
}
