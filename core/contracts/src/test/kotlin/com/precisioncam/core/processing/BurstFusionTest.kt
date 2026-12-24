package com.precisioncam.core.processing

import com.precisioncam.core.camera.PhotoDimensions
import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test
import java.util.Random
import java.util.concurrent.CancellationException
import kotlin.math.log10
import kotlin.math.sin

/** Synthetic scenes with known truth. They verify the arithmetic, not photographic quality on a phone. */
class BurstFusionTest {
    private val width = 512; private val height = 384
    private fun scene(x: Double, y: Double): Double {
        val base = 120 + 50 * sin(x / 23) * sin(y / 31) + 25 * sin((x + y) / 7)
        return base + if (((x / 48).toInt() + (y / 48).toInt()) % 2 == 0) 20 else -20
    }
    private fun frame(dx: Int = 0, dy: Int = 0, sigma: Double = 0.0, seed: Long = 1, block: Int? = null, gain: Double = 1.0): YuvFrame {
        val random = Random(seed); val result = YuvFrame.allocate(width, height)
        fun clip(v: Double) = (v + 0.5).toInt().coerceIn(0, 255).toByte()
        for (y in 0 until height) for (x in 0 until width) {
            val moving = block != null && x in block until block + 60 && y in 150 until 210
            result.y[y * width + x] = clip((if (moving) 235.0 else scene((x - dx).toDouble(), (y - dy).toDouble())) * gain + random.nextGaussian() * sigma)
        }
        for (y in 0 until height / 2) for (x in 0 until width / 2) {
            result.u[y * width / 2 + x] = clip(128 + 30 * sin((x - dx / 2.0) / 40) + random.nextGaussian() * sigma / 2)
            result.v[y * width / 2 + x] = clip(128 + 30 * sin((y - dy / 2.0) / 40) + random.nextGaussian() * sigma / 2)
        }
        return result
    }
    private fun psnr(a: ByteArray, b: ByteArray, w: Int, h: Int, margin: Int = 24, skip: (Int, Int) -> Boolean = { _, _ -> false }): Double {
        var error = 0.0; var count = 0
        for (y in margin until h - margin) for (x in margin until w - margin) if (!skip(x, y)) { val d = (a[y * w + x].toInt() and 255) - (b[y * w + x].toInt() and 255); error += d * d; count++ }
        return if (error == 0.0) 99.0 else 10 * log10(255.0 * 255 * count / error)
    }
    private fun fuse(frames: List<YuvFrame>, finish: FinishSettings = FinishSettings.NONE, threads: Int = 4) = BurstFusion(threads).use { it.fuse(frames, finish) }
    private val shifts = listOf(0 to 0, 3 to -2, -5 to 4, 9 to 7, -14 to -11, 21 to 6, -2 to 17, 6 to -19)

    @Test fun shiftedNoisyBurstApproachesTheNoiseFloorOfItsFrameCount() {
        val truth = frame()
        val burst = shifts.mapIndexed { i, (dx, dy) -> frame(dx, dy, 8.0, i + 10L) }
        val result = fuse(burst) as BurstOutcome.Fused
        val (dx, dy) = shifts[result.report.anchor]; val reference = if (result.report.anchor == 0) truth else frame(dx, dy)
        val before = psnr(result.anchor.y, reference.y, width, height); val after = psnr(result.output.y, reference.y, width, height)
        println("burst luma $before -> $after dB; ${result.report}")
        assertTrue("Eight frames allow 9 dB; got ${after - before}", after - before > 6.5)
        assertTrue(psnr(result.output.u, reference.u, width / 2, height / 2) > psnr(result.anchor.u, reference.u, width / 2, height / 2) + 5)
        assertEquals("Noise is measured, not assumed", 8.0, result.report.measuredNoise, 1.2)
        assertTrue(result.report.effectiveFrames > 6)
    }
    @Test fun movingSubjectKeepsTheAnchorWithoutGhosts() {
        val burst = (0 until 6).map { frame(0, 0, 5.0, it + 30L, block = 100 + it * 40) }
        val result = fuse(burst) as BurstOutcome.Fused
        val clean = frame(block = 100 + result.report.anchor * 40)
        var worst = 0
        // Local means inside and around the whole path: a ghost is a structured error, not a noisy pixel.
        for (y in 140 until 216 step 4) for (x in 90 until 400 step 4) {
            var sum = 0
            for (j in 0 until 4) for (i in 0 until 4) { val at = (y + j) * width + x + i; sum += (result.output.y[at].toInt() and 255) - (clean.y[at].toInt() and 255) }
            worst = maxOf(worst, kotlin.math.abs(sum / 16))
        }
        println("largest structured error $worst levels")
        assertTrue("Ghost of $worst levels", worst <= 8)
    }
    @Test fun unrelatedFramesFallBackToTheOriginal() {
        // Two exposures of different pictures: nothing consistent may be averaged.
        val first = frame(); val other = YuvFrame.allocate(width, height).also { it.y.fill(20); it.u.fill(60); it.v.fill(60) }
        assertEquals(BurstOutcome.UseOriginal(first, BurstFallback.TOO_FEW_FRAMES), fuse(listOf(first)))
        assertEquals(BurstFallback.NO_CONSISTENT_CONTENT, (fuse(listOf(first, other)) as BurstOutcome.UseOriginal).reason)
        // One foreign frame among good ones contributes nothing.
        val mixed = fuse(listOf(frame(sigma = 4.0, seed = 90), frame(sigma = 4.0, seed = 91), other)) as BurstOutcome.Fused
        assertTrue("Effective ${mixed.report.effectiveFrames}", mixed.report.effectiveFrames in 1.7..2.1)
    }
    @Test fun identicalFramesAreUnchangedAndThreadsNeverChangeTheResult() {
        val same = fuse(listOf(frame(), frame(), frame())) as BurstOutcome.Fused
        assertArrayEquals(same.anchor.y, same.output.y); assertArrayEquals(same.anchor.u, same.output.u); assertArrayEquals(same.anchor.v, same.output.v)
        val burst = (0 until 4).map { frame(it, -it, 6.0, it + 50L, gain = 0.3) }
        val one = fuse(burst, FinishSettings(), 1) as BurstOutcome.Fused; val many = fuse(burst, FinishSettings(), 7) as BurstOutcome.Fused
        assertArrayEquals(one.output.y, many.output.y); assertArrayEquals(one.output.u, many.output.u); assertArrayEquals(one.output.v, many.output.v)
    }
    @Test fun finishingLiftsOnlyDarkPicturesAndKeepsHighlights() {
        val bright = fuse((0 until 6).map { frame(0, 0, 4.0, it + 70L) }, FinishSettings()) as BurstOutcome.Fused
        assertEquals(0.0, bright.report.shadowLift, 0.0)
        val dark = fuse((0 until 6).map { frame(0, 0, 4.0, it + 80L, gain = 0.3) }, FinishSettings()) as BurstOutcome.Fused
        assertTrue(dark.report.shadowLift > 0.2)
        fun mean(f: YuvFrame) = f.y.sumOf { it.toInt() and 255 } / f.y.size.toDouble()
        assertTrue(mean(dark.output) in mean(dark.anchor) * 1.1..mean(dark.anchor) * 1.6)
    }
    @Test fun cancellationStopsWithoutAnOutput() {
        BurstFusion(2).use { engine -> assertThrows(CancellationException::class.java) { engine.fuse(listOf(frame(), frame()), cancelled = { true }) } }
    }

    private val sizes = listOf(PhotoDimensions(4000, 3000), PhotoDimensions(3264, 2448), PhotoDimensions(1920, 1440), PhotoDimensions(1280, 960))
    private fun device(cores: Int, megabytes: Long, nanos: Double, thermal: ThermalState = ThermalState.NOMINAL) = BurstDevice(cores, megabytes * 1024 * 1024, nanos, thermal)
    @Test fun strongerPhonesSpendMoreAndEveryPlanRespectsItsLimits() {
        val weak = device(4, 90, 120.0); val strong = device(8, 480, 12.0)
        for (profile in listOf(PhotoProfile.PRECISION_ADAPTIVE, PhotoProfile.MAXIMUM_QUALITY)) {
            val low = BurstPlanner.plan(weak, profile, sizes)!!; val high = BurstPlanner.plan(strong, profile, sizes)!!
            println("$profile weak=$low strong=$high")
            assertTrue(high.size.pixels * high.frames > low.size.pixels * low.frames)
            for ((plan, phone) in listOf(low to weak, high to strong)) {
                assertTrue(plan.frames >= 2 && plan.peakBytes <= phone.freeHeapBytes / 10 * 7)
                assertTrue(plan.estimatedMillis <= if (profile == PhotoProfile.MAXIMUM_QUALITY) 12_000 else 4_000)
            }
        }
        assertTrue(BurstPlanner.plan(strong, PhotoProfile.MAXIMUM_QUALITY, sizes)!!.frames >= BurstPlanner.plan(strong, PhotoProfile.PRECISION_ADAPTIVE, sizes)!!.frames)
    }
    @Test fun hotFullOrNaturalPhonesKeepTheOrdinaryPhoto() {
        assertNull(BurstPlanner.plan(device(8, 480, 12.0), PhotoProfile.NATURAL, sizes))
        for (state in listOf(ThermalState.SEVERE, ThermalState.CRITICAL)) assertNull(BurstPlanner.plan(device(8, 480, 12.0, state), PhotoProfile.MAXIMUM_QUALITY, sizes))
        assertNull(BurstPlanner.plan(device(8, 4, 12.0), PhotoProfile.MAXIMUM_QUALITY, sizes))
        val warm = BurstPlanner.plan(device(8, 480, 60.0, ThermalState.MODERATE), PhotoProfile.MAXIMUM_QUALITY, sizes)!!
        assertTrue(warm.threads < 8 && warm.estimatedMillis <= 6_000)
    }
}
