package com.precisioncam.core.processing

import com.precisioncam.core.camera.PhotoDimensions
import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test
import javax.imageio.ImageIO
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.awt.image.BufferedImage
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
    /**
     * A hand that moves while the background stands still: smooth skin with folds, a soft outline and coarse noise, as a phone's own frames have it.
     * Everything in it looks a little like everything else, so parts of the wrong place are easily taken for noise.
     */
    private fun hand(step: Int, sigma: Double): YuvFrame {
        val random = Random(step * 7L + 1); val result = YuvFrame.allocate(width, height); val cx = 200.0 + step * 9; val cy = 190.0 - step * 6; val turn = step * 0.03
        fun coarse(w: Int, h: Int): (Int, Int) -> Double { val grid = DoubleArray((w + 2) * (h + 2)) { random.nextGaussian() }
            return { x, y -> val a = y * (w + 2) + x; (grid[a] + grid[a + 1] + grid[a + w + 2] + grid[a + w + 3]) / 2 } }
        fun inside(x: Double, y: Double): Double { val r = kotlin.math.hypot((x - cx) / 150, (y - cy) / 115); return 1 / (1 + kotlin.math.exp((r - 1) * 28)) }
        fun skin(x: Double, y: Double): Double { val c = kotlin.math.cos(turn); val s = sin(turn); val px = (x - cx) * c + (y - cy) * s; val py = (y - cy) * c - (x - cx) * s
            return 165 + 14 * sin(px / 37) * sin(py / 29) - 60 * kotlin.math.exp(-(py - px * 0.4) * (py - px * 0.4) / 160) - 35 * kotlin.math.exp(-((px + 60) * (px + 60) + (py + 30) * (py + 30)) / 300) }
        fun clip(v: Double) = (v + 0.5).toInt().coerceIn(0, 255).toByte()
        val light = coarse(width, height); val tint = coarse(width / 2, height / 2)
        for (y in 0 until height) for (x in 0 until width) { val part = inside(x.toDouble(), y.toDouble())
            result.y[y * width + x] = clip(part * skin(x.toDouble(), y.toDouble()) + (1 - part) * (scene(x.toDouble(), y.toDouble()) * 0.4 + 90) + light(x, y) * sigma) }
        for (y in 0 until height / 2) for (x in 0 until width / 2) { val part = inside(x * 2.0, y * 2.0)
            result.u[y * width / 2 + x] = clip(126 - 16 * part + tint(x, y) * sigma / 2); result.v[y * width / 2 + x] = clip(130 + 22 * part - tint(x, y) * sigma / 3) }
        return result
    }
    @Test fun aMovingHandShowsNoTilesAndNoTornOutline() {
        val result = fuse((0 until 7).map { hand(it, 6.0) }) as BurstOutcome.Fused; val clean = hand(result.report.anchor, 0.0); val w = width
        fun error(of: YuvFrame, x: Int, y: Int, wide: Int, tall: Int): Double { var sum = 0; for (j in 0 until tall) for (i in 0 until wide) { val at = (y + j) * w + x + i; sum += (of.y[at].toInt() and 255) - (clean.y[at].toInt() and 255) }; return sum.toDouble() / wide / tall }
        // Steps of the error along lines of 24 pixels: where tiles meet and, for comparison, in their middle.
        fun steps(of: YuvFrame, offset: Int): List<Double> { val all = ArrayList<Double>()
            for (y in 40 until 340 step 24) for (x in 32 + offset until 460 step 32) { all += kotlin.math.abs(error(of, x, y, 3, 24) - error(of, x - 3, y, 3, 24)); if (y + offset < 340 && x < 440) all += kotlin.math.abs(error(of, x, y / 32 * 32 + offset, 24, 3) - error(of, x, y / 32 * 32 + offset - 3, 24, 3)) }
            return all.sortedDescending() }
        fun blocks(of: YuvFrame) = (40 until 340 step 8).flatMap { y -> (24 until 480 step 8).map { x -> kotlin.math.abs(error(of, x, y, 8, 8)) } }.sortedDescending()
        val edges = steps(result.output, 0); val middles = steps(result.output, 16); val own = steps(result.anchor, 0); val errors = blocks(result.output); val before = blocks(result.anchor)
        println("moving hand: tile edges ${edges.take(5).map { "%.1f".format(it) }}, tile middles ${middles.take(3).map { "%.1f".format(it) }}, single photo ${own.take(3).map { "%.1f".format(it) }}; areas ${errors.take(5).map { "%.1f".format(it) }} against ${before.take(3).map { "%.1f".format(it) }}; ${result.report}")
        println("moving hand dB ${psnr(result.anchor.y, clean.y, w, height)} -> ${psnr(result.output.y, clean.y, w, height)}")
        assertTrue("Tiles show: ${edges.take(5)}", edges.take(5).average() < 5.0)
        assertTrue("Parts of the wrong place: ${errors.take(5)}", errors.take(5).average() < 4.8)
        // What moved is still cleaned, so that it does not stand out beside the rest.
        assertTrue(psnr(result.output.y, clean.y, w, height) > psnr(result.anchor.y, clean.y, w, height) + 6.5)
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

    /** Fine texture that one frame cannot resolve, photographed by an unsteady hand and rebuilt on a finer grid. */
    @Test fun subPixelMovementRebuildsDetailThatNoSingleFrameHolds() {
        val w = 384; val h = 288
        fun bright(x: Double, y: Double) = 120 + 16 * sin(x * 3.5 + 3 * sin(y / 40)) * sin(y / 25) + 14 * sin((x * 0.4 + y) * 3.3) * sin(x / 31) + 30 * sin(x / 9 + sin(y / 13)) * sin(y / 11) + if (((x / 37).toInt() + (y / 29).toInt()) % 2 == 0) 18 else -18
        // Every pixel integrates over 70% of its area, like a sensor behind micro-lenses.
        fun sample(scale: Double, dx: Double, dy: Double, x: Int, y: Int): Double {
            var s = 0.0
            for (j in 0..3) for (i in 0..3) { s += bright((x + 0.5 + ((i + 0.5) / 4 - 0.5) * 0.7) / scale + 40 - dx, (y + 0.5 + ((j + 0.5) / 4 - 0.5) * 0.7) / scale + 40 - dy) }
            return s / 16 }
        fun picture(pw: Int, ph: Int, scale: Double, dx: Double, dy: Double, sigma: Double, seed: Long): YuvFrame {
            val random = Random(seed); val f = YuvFrame.allocate(pw, ph); f.u.fill(-128); f.v.fill(-128)
            for (y in 0 until ph) for (x in 0 until pw) f.y[y * pw + x] = (sample(scale, dx, dy, x, y) + random.nextGaussian() * sigma + 0.5).toInt().coerceIn(0, 255).toByte()
            return f }
        val hand = listOf(0.0 to 0.0, 1.4 to -0.7, -0.6 to 2.3, 2.55 to 1.2, -1.75 to -1.45, 0.35 to 0.6, 3.2 to -2.15, -2.3 to 0.85, 0.7 to -3.4, 1.85 to 2.7)
        val area = Reconstruction(0, 0, w, h, w * 3 / 2, h * 3 / 2)
        val frames = hand.mapIndexed { i, (dx, dy) -> picture(w, h, 1.0, dx, dy, 3.0, i + 5L) }
        val out = BurstFusion(4).use { it.fuse(frames, FinishSettings.NONE, area) } as BurstOutcome.Fused
        val (ax, ay) = hand[out.report.anchor]; val truth = picture(w * 3 / 2, h * 3 / 2, 1.5, ax, ay, 0.0, 1)
        fun k(t: Double) = doubleArrayOf(((-0.5 * t + 1) * t - 0.5) * t, (1.5 * t - 2.5) * t * t + 1, ((-1.5 * t + 2) * t + 0.5) * t, (0.5 * t - 0.5) * t * t)
        fun enlarge(f: YuvFrame) = ByteArray(truth.y.size) { i ->
            val fx = ((i % truth.width) + 0.5) / 1.5 - 0.5
            val fy = ((i / truth.width) + 0.5) / 1.5 - 0.5
            val x = Math.floor(fx).toInt(); val y = Math.floor(fy).toInt(); val cx = k(fx - x); val cy = k(fy - y); var v = 0.0
            for (b in 0..3) for (a in 0..3) v += cx[a] * cy[b] * (f.y[(y - 1 + b).coerceIn(0, h - 1) * w + (x - 1 + a).coerceIn(0, w - 1)].toInt() and 255)
            (v + 0.5).toInt().coerceIn(0, 255).toByte()
        }
        val plain = (BurstFusion(4).use { it.fuse(frames, FinishSettings.NONE) } as BurstOutcome.Fused).output
        val one = psnr(enlarge(out.anchor), truth.y, truth.width, truth.height); val fused = psnr(enlarge(plain), truth.y, truth.width, truth.height); val rebuilt = psnr(out.output.y, truth.y, truth.width, truth.height)
        println("SR one frame enlarged $one, fusion enlarged $fused, rebuilt $rebuilt dB")
        assertEquals(truth.width to truth.height, out.output.width to out.output.height)
        assertTrue("Rebuilding must beat enlarging the merged picture", rebuilt > fused + 1.0); assertTrue(rebuilt > one + 2.0)
    }
    /** Strong zoom: cleaning the frames before they grow must beat cleaning what the phone stretched. */
    @Test fun zoomMergesFirstAndEnlargesAfterwards() {
        val random = Random(11); val w = 800; val h = 600; val zoom = 4f
        // Edges about as soft as a lens leaves them.
        fun side(v: Double) = kotlin.math.tanh(sin(v) * 9)
        fun scene(x: Double, y: Double) = 80 + 25 * sin(x / 9) * sin(y / 7) + 20 * side(x / 9.0) * side(y / 8.0)
        val hand = listOf(0.0 to 0.0, 1.3 to -0.6, -2.4 to 1.7, 0.45 to 2.55, 3.1 to 0.8, -1.65 to -2.2)
        val frames = hand.map { (dx, dy) -> YuvFrame.allocate(w, h).also { f -> f.u.fill(-128); f.v.fill(-128); for (i in f.y.indices) f.y[i] = (scene(i % w + 0.5 - dx, i / w + 0.5 - dy) + random.nextGaussian() * 7).toInt().coerceIn(0, 255).toByte() } }
        val area = Reconstruction.zoomed(w, h, zoom, w, h); assertEquals(Reconstruction(300, 224, 200, 150, 800, 600), area)
        val cut = frames.map { it.part(area.left - 64, area.top - 64, area.width + 128, area.height + 128) }
        assertEquals(frames[1].y[(area.top - 60) * w + area.left - 50], cut[1].y[4 * cut[1].width + 14])
        val local = area.copy(left = 64, top = 64)
        fun clean(frame: YuvFrame, stretched: Float) = ByteArrayOutputStream().also { out -> PhotoEnhancer(4).use { it.enhance(frame, out, look = PhotoLook.NONE.copy(denoise = 1f), enlarged = stretched) } }.toByteArray().let { ImageIO.read(ByteArrayInputStream(it)) }
        BurstFusion(4).use { engine ->
            val merged = engine.fuse(cut, FinishSettings.NONE, local) as BurstOutcome.Fused; val anchor = hand[merged.report.anchor]
            fun quality(image: BufferedImage): Double { var e = 0.0
                for (y in 0 until h) for (x in 0 until w) { val d = (image.getRGB(x, y) and 255) - scene(area.left + (x + 0.5) / zoom - anchor.first, area.top + (y + 0.5) / zoom - anchor.second); e += d * d }; return 10 * log10(65025.0 * w * h / e) }
            val stretched = engine.enlarge(merged.anchor, local)
            val before = quality(clean(stretched, 1f)); val single = quality(clean(stretched, zoom)); val burst = quality(clean(merged.output, zoom / Reconstruction.RESOLVED))
            println("zoom one frame $before, with coarse cleaning $single, burst $burst dB")
            assertTrue("Coarse grain", single > before); assertTrue("Burst", burst > before + 3 && burst > single + 3)
        }
    }
    @Test fun aDecodedPhotoBecomesAFrame() {
        val pixels = IntArray(67 * 101) { i -> val x = i % 67; val y = i / 67; (255 shl 24) or (x * 3 shl 16) or (y * 2 shl 8) or 90 }
        val source = object : PixelRows { override val width = 67; override val height = 101; override fun read(top: Int, rows: Int, into: IntArray) { pixels.copyInto(into, 0, top * 67, (top + rows) * 67) } }
        val frame = YuvFrame.of(source, 16); assertEquals(66 to 100, frame.width to frame.height)
        val x = 40; val y = 70; val expected = 0.299 * x * 3 + 0.587 * y * 2 + 0.114 * 90
        assertEquals(expected, (frame.y[y * 66 + x].toInt() and 255).toDouble(), 0.6)
        assertEquals(128 + 0.5 * (x + .5) * 3 - 0.418688 * (y + .5) * 2 - 0.081312 * 90, (frame.v[y / 2 * 33 + x / 2].toInt() and 255).toDouble(), 1.0)
        assertArrayEquals(frame.y, YuvFrame.of(source, 64).y)
    }
    @Test fun speedOfAFullSizeBurst() {
        val w = 2592; val h = 1944; val random = Random(4)
        val frames = List(6) { n -> YuvFrame.allocate(w, h).also { f -> for (i in f.y.indices) f.y[i] = (90 + ((i % w + n * 2) / 5 % 9) * 9 + (i / w / 7 % 5) * 7 + (random.nextInt() and 7)).toByte(); f.u.fill(-128); f.v.fill(-128) } }
        BurstFusion(4).use { engine -> repeat(2) { val r = engine.fuse(frames, FinishSettings.NONE) as BurstOutcome.Fused; println("speed fuse ${r.report}") }
            val r = engine.fuse(frames, FinishSettings.NONE, Reconstruction(0, 0, w, h, 3264, 2448)) as BurstOutcome.Fused; println("speed rebuild ${r.report}") }
    }
    @Test fun oneSlowBurstDoesNotTakeMaximumAwayFromAPhone() {
        val size = listOf(com.precisioncam.core.camera.PhotoDimensions(4000, 3000))
        // Cold code: twenty times slower than the phone really is.
        val speed = BurstPlanner.learned(100.0, 2_000.0)
        val plan = BurstPlanner.plan(BurstDevice(8, 900_000_000, speed, com.precisioncam.core.performance.ThermalState.NOMINAL), PhotoProfile.MAXIMUM_QUALITY, size)
        assertTrue("Still a burst: $plan", plan != null && plan.frames >= 3)
        assertEquals("A faster run counts at once", 90.0, BurstPlanner.learned(speed, 90.0), 0.0)
    }
}
