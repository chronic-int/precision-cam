package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.concurrent.CancellationException
import javax.imageio.ImageIO
import kotlin.math.log10
import kotlin.math.sin

/** The JDK's own decoder checks the written files; scenes are synthetic with known truth. */
class PhotoEnhancerTest {
    private class Picture(override val width: Int, override val height: Int, val pixels: IntArray) : PixelRows {
        var largestRead = 0
        override fun read(top: Int, rows: Int, into: IntArray) { largestRead = maxOf(largestRead, rows); pixels.copyInto(into, 0, top * width, (top + rows) * width) }
    }
    private fun picture(width: Int, height: Int, sigma: Double, level: Double = 1.0): Picture {
        val random = Random(3)
        return Picture(width, height, IntArray(width * height) { i ->
            val x = i % width; val y = i / width
            val base = 125 + 55 * sin(x / 41.0) * sin(y / 37.0) + if ((x / 64 + y / 64) % 2 == 0) 28 else -28
            fun c(offset: Double) = ((base + offset) * level + random.nextGaussian() * sigma + 0.5).toInt().coerceIn(0, 255)
            (255 shl 24) or (c(12.0) shl 16) or (c(0.0) shl 8) or c(-15.0)
        })
    }
    private fun decode(bytes: ByteArray): BufferedImage = ImageIO.read(ByteArrayInputStream(bytes))
    private fun psnr(a: BufferedImage, b: Picture): Double {
        var error = 0.0
        for (y in 0 until b.height) for (x in 0 until b.width) { val p = a.getRGB(x, y); val q = b.pixels[y * b.width + x]; for (s in listOf(0, 8, 16)) { val d = (p shr s and 255) - (q shr s and 255); error += d * d } }
        return 10 * log10(65025.0 * 3 * b.width * b.height / error)
    }
    private fun enhance(source: Picture, threads: Int = 4, strip: Int = 200_000): Pair<ByteArray, EnhanceReport> {
        val out = ByteArrayOutputStream(); val report = PhotoEnhancer(threads, strip).use { it.enhance(source, out) }; return out.toByteArray() to report
    }
    private fun ycc(p: Picture) = Array(3) { plane -> FloatArray(p.pixels.size) { val v = p.pixels[it]; val r = v shr 16 and 255; val g = v shr 8 and 255; val b = v and 255
        when (plane) { 0 -> 0.299f * r + 0.587f * g + 0.114f * b; 1 -> 128 - 0.168736f * r - 0.331264f * g + 0.5f * b; else -> 128 + 0.5f * r - 0.418688f * g - 0.081312f * b } } }

    @Test fun stripsWriteAStandardJpegOfEverySizeAndEdge() {
        for ((w, h) in listOf(640 to 480, 333 to 211, 17 to 33, 16 to 16)) {
            val source = picture(w, h, 0.0); val planes = ycc(source); val out = ByteArrayOutputStream()
            val writer = JpegStripWriter(out, w, h, 95) { n, f -> for (i in 0 until n) f(i) }
            var top = 0; while (top < h) { val rows = minOf(32, h - top); writer.write(planes[0], planes[1], planes[2], top * w, rows); top += rows }
            writer.finish()
            val image = decode(out.toByteArray()); assertEquals(w to h, image.width to image.height)
            val quality = psnr(image, source); println("jpeg ${w}x$h $quality dB, ${out.size()} bytes"); assertTrue("$w x $h: $quality dB", quality > 33)
        }
    }
    @Test fun noisyPhotographBecomesCleanerAndKeepsItsEdges() {
        val truth = picture(900, 700, 0.0); val noisy = picture(900, 700, 9.0)
        // Tone changes both equally, so the improved truth is the reference for the improved noisy picture.
        val (bytes, report) = enhance(noisy); val target = decode(enhance(truth).first)
        val reference = Picture(900, 700, IntArray(630_000) { target.getRGB(it % 900, it / 900) })
        val before = BufferedImage(900, 700, BufferedImage.TYPE_INT_RGB).also { it.setRGB(0, 0, 900, 700, noisy.pixels, 0, 900) }
        val a = psnr(before, truth); val b = psnr(decode(bytes), reference)
        println("enhance $a -> $b dB $report"); assertTrue("$a to $b", b > a + 3)
    }
    @Test fun cleanPhotographIsBarelyTouchedAndHasNoStripSeams() {
        val clean = picture(900, 700, 0.0); val (small, _) = enhance(clean, strip = 65_536); val (whole, _) = enhance(clean, strip = 4_000_000)
        assertArrayEquals("Strip size must not change a pixel", whole, small)
        assertTrue(psnr(decode(whole), clean) > 24)
    }
    @Test fun threadsAreDeterministicAndMemoryStaysAtOneStrip() {
        val source = picture(1200, 1600, 5.0); val (one, _) = enhance(source, 1); val (many, _) = enhance(source, 7)
        assertArrayEquals(one, many); assertTrue("Read ${source.largestRead} rows", source.largestRead <= 200)
    }
    @Test fun darkPicturesOpenAndCancellationLeavesNoCompleteFile() {
        val dark = picture(640, 480, 1.0, 0.3); val (bytes, report) = enhance(dark); assertTrue(report.shadowLift > 0.15)
        fun mean(v: (Int, Int) -> Int): Double { var s = 0.0; for (y in 0 until 480) for (x in 0 until 640) s += v(x, y) shr 8 and 255; return s / 307200 }
        val image = decode(bytes); assertTrue(mean(image::getRGB) > mean { x, y -> dark.pixels[y * 640 + x] } * 1.05)
        PhotoEnhancer(2).use { e -> assertThrows(CancellationException::class.java) { e.enhance(dark, ByteArrayOutputStream(), cancelled = { true }) } }
    }
    @Test fun speedOnATwelveMegapixelPicture() {
        val source = picture(4000, 3000, 4.0); val (_, report) = enhance(source, 4, 8_000_000); println("speed $report")
    }
}
