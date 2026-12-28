package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The same photographs through the whole engine at every change. The limits lie a little below what the engine reached when they were
 * written, so a change that costs noise, detail or colour fails here before anybody has to notice it on a phone.
 */
class QualityGuardTest {
    private val names = listOf("beach", "boats")
    private fun truth(name: String): BufferedImage = checkNotNull(javaClass.getResourceAsStream("/quality/$name.jpg")).use(ImageIO::read)
    /** As a small sensor in a dim room sees it: the noise grows with the light, and each colour has its own. */
    private fun noisy(image: BufferedImage, strength: Double, seed: Long, dx: Int = 0, dy: Int = 0): PixelRows {
        val random = Random(seed); val w = image.width; val h = image.height
        val pixels = IntArray(w * h) { i -> val rgb = image.getRGB((i % w - dx).coerceIn(0, w - 1), (i / w - dy).coerceIn(0, h - 1))
            fun c(shift: Int, more: Double): Int { val v = (rgb shr shift) and 255; return (v + random.nextGaussian() * strength * more * sqrt(0.25 + v / 128.0)).roundToInt().coerceIn(0, 255) }
            (255 shl 24) or (c(16, 1.3) shl 16) or (c(8, 1.0) shl 8) or c(0, 1.5) }
        return object : PixelRows { override val width = w; override val height = h; override fun read(top: Int, rows: Int, into: IntArray) { pixels.copyInto(into, 0, top * w, (top + rows) * w) } }
    }
    private fun light(rgb: Int) = 0.299 * ((rgb shr 16) and 255) + 0.587 * ((rgb shr 8) and 255) + 0.114 * (rgb and 255)
    private fun luma(image: BufferedImage) = ByteArray(image.width * image.height) { light(image.getRGB(it % image.width, it / image.width)).roundToInt().coerceIn(0, 255).toByte() }
    private fun psnr(a: ByteArray, b: ByteArray, w: Int, margin: Int = 24): Double { var error = 0.0; var count = 0; val h = a.size / w
        for (y in margin until h - margin) for (x in margin until w - margin) { val d = (a[y * w + x].toInt() and 255) - (b[y * w + x].toInt() and 255); error += d * d; count++ }
        return 10 * log10(255.0 * 255 * count / error.coerceAtLeast(1e-9)) }
    /** How far the average colour moved, in steps of 0 to 255, apart from how bright it is. */
    private fun drift(a: BufferedImage, b: BufferedImage): Double { fun mean(image: BufferedImage, shift: Int): Double { var sum = 0.0; for (y in 0 until image.height step 3) for (x in 0 until image.width step 3) { val rgb = image.getRGB(x, y); sum += ((rgb shr shift) and 255) - light(rgb) }; return sum / ((image.height + 2) / 3 * ((image.width + 2) / 3)) }
        return maxOf(abs(mean(a, 16) - mean(b, 16)), abs(mean(a, 0) - mean(b, 0))) }
    private fun finished(rows: PlanarRows, look: PhotoLook): BufferedImage = ByteArrayOutputStream().also { out -> PhotoEnhancer(4).use { it.enhance(rows, out, look = look) } }.let { ImageIO.read(ByteArrayInputStream(it.toByteArray())) }

    @Test fun oneNoisyPhotoComesCloserToTheTruth() = names.forEach { name ->
        val truth = truth(name); val w = truth.width; val clean = luma(truth); val frame = YuvFrame.of(noisy(truth, 9.0, 4))
        val after = finished(frame, PhotoLook(detail = 0f, light = 0f, whiteBalance = 0f, clarity = 0f, vibrance = 0f)); val gain = psnr(luma(after), clean, w) - psnr(frame.y, clean, w)
        println("BENCH guard single $name gain=${"%.2f".format(gain)} dB drift=${"%.2f".format(drift(truth, after))} ${PictureMeasure.read(luma(after), w, truth.height)}")
        assertTrue("$name gained $gain dB", gain > SINGLE_GAIN); assertTrue(drift(truth, after) < 2.0)
    }
    @Test fun fourHandheldPhotosComeMuchCloser() = names.forEach { name ->
        val truth = truth(name); val w = truth.width; val h = truth.height; val clean = luma(truth); val shifts = listOf(0 to 0, 3 to -2, -4 to 3, 6 to 5)
        val fused = BurstFusion(4).use { it.fuse(shifts.mapIndexed { i, (dx, dy) -> YuvFrame.of(noisy(truth, 9.0, 20L + i, dx, dy)) }, FinishSettings.NONE) } as BurstOutcome.Fused
        val (dx, dy) = shifts[fused.report.anchor]; val moved = ByteArray(clean.size) { clean[(it / w - dy).coerceIn(0, h - 1) * w + (it % w - dx).coerceIn(0, w - 1)] }
        val gain = psnr(fused.output.y, moved, w) - psnr(fused.anchor.y, moved, w); val a = PictureMeasure.read(fused.anchor.y, w, h); val b = PictureMeasure.read(fused.output.y, w, h)
        println("BENCH guard burst $name gain=${"%.2f".format(gain)} dB noise ${a.noise} -> ${b.noise} score ${a.score} -> ${b.score}")
        assertTrue("$name gained $gain dB", gain > BURST_GAIN); assertTrue(b.noise < a.noise * 0.65); assertTrue("The measure prefers the better one", b.score > a.score)
    }
    @Test fun theAutomaticLookKeepsColourAndWhites() = names.forEach { name ->
        val truth = truth(name); val w = truth.width; val h = truth.height; val after = finished(YuvFrame.of(noisy(truth, 1.0, 8)), PhotoLook.AUTOMATIC); val a = PictureMeasure.read(luma(truth), w, h); val b = PictureMeasure.read(luma(after), w, h)
        println("BENCH guard look $name drift=${"%.2f".format(drift(truth, after))} burnt ${a.burnt} -> ${b.burnt} detail ${a.detail} -> ${b.detail}")
        assertTrue(drift(truth, after) < 6.0); assertTrue("Nothing new burns out", b.burnt < a.burnt + 0.01); assertTrue("Detail is not lost", b.detail > a.detail * 0.95)
    }
    @Test fun theMeasureTellsSharpFromSoftAndCleanFromNoisy() {
        val truth = truth("boats"); val w = truth.width; val h = truth.height; val y = luma(truth); val sharp = PictureMeasure.read(y, w, h)
        val soft = PictureMeasure.read(ByteArray(y.size) { i -> val x = i % w; val r = i / w; var sum = 0; for (dr in -2..2) for (dc in -2..2) sum += y[(r + dr).coerceIn(0, h - 1) * w + (x + dc).coerceIn(0, w - 1)].toInt() and 255; (sum / 25).toByte() }, w, h)
        val grainy = PictureMeasure.read(YuvFrame.of(noisy(truth, 9.0, 2)).y, w, h)
        assertTrue("${sharp.detail} ${soft.detail}", soft.detail < sharp.detail * 0.8); assertTrue(grainy.noise > sharp.noise + 4); assertTrue(grainy.score < sharp.score)
    }
    private companion object { const val SINGLE_GAIN = 3.7; const val BURST_GAIN = 5.8 }
}
