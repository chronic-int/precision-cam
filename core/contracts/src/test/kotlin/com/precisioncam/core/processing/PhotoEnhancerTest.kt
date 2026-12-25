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
    private fun enhance(source: Picture, threads: Int = 4, strip: Int = 200_000, look: PhotoLook = PhotoLook.AUTOMATIC): Pair<ByteArray, EnhanceReport> {
        val out = ByteArrayOutputStream(); val report = PhotoEnhancer(threads, strip).use { it.enhance(source, out, look = look) }; return out.toByteArray() to report
    }
    private fun ycc(p: Picture) = Array(3) { plane -> FloatArray(p.pixels.size) { val v = p.pixels[it]; val r = v shr 16 and 255; val g = v shr 8 and 255; val b = v and 255
        when (plane) { 0 -> 0.299f * r + 0.587f * g + 0.114f * b; 1 -> 128 - 0.168736f * r - 0.331264f * g + 0.5f * b; else -> 128 + 0.5f * r - 0.418688f * g - 0.081312f * b } } }

    @Test fun stripsWriteAStandardJpegOfEverySizeAndEdge() {
        for ((w, h) in listOf(640 to 480, 333 to 211, 17 to 33, 16 to 16)) {
            val source = picture(w, h, 0.0); val planes = ycc(source); val out = ByteArrayOutputStream()
            val writer = JpegStripWriter(out, w, h, 95) { n, f -> for (i in 0 until n) f(i) }
            var top = 0; while (top < h) { val rows = minOf(32, h - top); writer.write(planes[0], planes[1], planes[2], top, rows); top += rows }
            writer.finish()
            val image = decode(out.toByteArray()); assertEquals(w to h, image.width to image.height)
            val quality = psnr(image, source); println("jpeg ${w}x$h $quality dB, ${out.size()} bytes"); assertTrue("$w x $h: $quality dB", quality > 33)
        }
    }
    @Test fun noisyPhotographBecomesCleanerAndKeepsItsEdges() {
        val truth = picture(900, 700, 0.0); val noisy = picture(900, 700, 9.0)
        val (bytes, report) = enhance(noisy, look = PhotoLook.NONE.copy(denoise = 1f))
        val before = BufferedImage(900, 700, BufferedImage.TYPE_INT_RGB).also { it.setRGB(0, 0, 900, 700, noisy.pixels, 0, 900) }
        val a = psnr(before, truth); val b = psnr(decode(bytes), truth)
        println("denoise $a -> $b dB $report"); assertTrue("$a to $b", b > a + 5)
    }
    /** Enlarged frames, as digital zoom delivers them, carry their noise in blotches several pixels wide. */
    @Test fun coarseNoiseOfAZoomedPhotographIsRemovedToo() {
        val small = picture(450, 350, 9.0); val clean = picture(450, 350, 0.0)
        fun zoomed(p: Picture) = Picture(900, 700, IntArray(630_000) { i ->
            val fx = ((i % 900) + 0.5) / 2 - 0.5; val fy = ((i / 900) + 0.5) / 2 - 0.5; val x = fx.toInt().coerceIn(0, 448); val y = fy.toInt().coerceIn(0, 348); val tx = (fx - x).coerceIn(0.0, 1.0); val ty = (fy - y).coerceIn(0.0, 1.0)
            var out = 255 shl 24
            for (s in listOf(16, 8, 0)) { fun c(a: Int, b: Int) = p.pixels[b * 450 + a] shr s and 255
                out = out or (((c(x, y) * (1 - tx) + c(x + 1, y) * tx) * (1 - ty) + (c(x, y + 1) * (1 - tx) + c(x + 1, y + 1) * tx) * ty + 0.5).toInt() shl s) }
            out })
        val truth = zoomed(clean); val noisy = zoomed(small); val (bytes, _) = enhance(noisy, look = PhotoLook.NONE.copy(denoise = 1f))
        val before = BufferedImage(900, 700, BufferedImage.TYPE_INT_RGB).also { it.setRGB(0, 0, 900, 700, noisy.pixels, 0, 900) }
        val a = psnr(before, truth); val b = psnr(decode(bytes), truth); println("zoomed $a -> $b dB"); assertTrue("$a to $b", b > a + 4)
    }
    @Test fun anEmptyLookKeepsThePictureAndEveryStyleStaysInRange() {
        val source = picture(320, 240, 2.0); assertTrue(psnr(decode(enhance(source, look = PhotoLook.NONE).first), source) > 36)
        for (style in PhotoStyle.entries) assertEquals(320, decode(enhance(source, look = style.look).first).width)
        val grey = decode(enhance(source, look = PhotoStyle.MONO.look).first); for (y in 0 until 240 step 7) for (x in 0 until 320 step 7) { val p = grey.getRGB(x, y); assertTrue(kotlin.math.abs((p shr 16 and 255) - (p and 255)) <= 3) }
    }
    /** A bright window beside a dark room: both must gain, and the edge between them must not glow. */
    @Test fun localLightOpensShadowsAndSavesHighlightsWithoutHalos() {
        val w = 800; val h = 600
        fun level(i: Int) = if (i % w < 400) 26 + (i / w / 8 % 2) * 6 else 236 + (i / w / 8 % 2) * 8
        val scene = Picture(w, h, IntArray(w * h) { val v = level(it); (255 shl 24) or (v shl 16) or (v shl 8) or v })
        val image = decode(enhance(scene, look = PhotoLook(detail = 0f, clarity = 0f, vibrance = 0f)).first)
        fun mean(x: Int): Double = (100 until 500).sumOf { image.getRGB(x, it) and 255 } / 400.0
        println("room ${mean(100)} near edge ${mean(392)}, window ${mean(700)} near edge ${mean(408)}")
        assertTrue("Shadows open", mean(100) > 29 * 1.35); assertTrue("Highlights recover", mean(700) < 239)
        assertEquals("No halo in the dark side", mean(100), mean(392), 6.0); assertEquals("No halo in the bright side", mean(700), mean(408), 6.0)
        val strong = decode(enhance(scene, look = PhotoLook(detail = 0f, clarity = 0.8f, vibrance = 0f)).first)
        fun edge(x: Int): Double = (100 until 500).sumOf { strong.getRGB(x, it) and 255 } / 400.0
        println("room clarity ${edge(100)} near edge ${edge(392)}, window ${edge(700)} near edge ${edge(408)}")
        assertEquals("Clarity draws no glow in the dark", edge(100), edge(392), 7.0); assertEquals("Clarity draws no glow in the light", edge(700), edge(408), 7.0)
    }
    @Test fun againstABrightWindowShadowsOpenAndTheClippedGlassStaysNeutral() {
        val w = 800; val h = 600; val random = java.util.Random(4)
        // A quarter window, a quarter dark leaves and a slightly yellowish wall between them.
        val scene = Picture(w, h, IntArray(w * h) { i -> val x = i % w; val n = (random.nextGaussian() * 1.2).toInt()
            val (r, g, b) = if (x < 200) Triple(255, 255, 255) else if (x < 400) (14 + (i / w / 6 % 3) * 5 + n).let { Triple(it, it + 2, it) } else Triple(152 + n, 148 + n, 138 + n)
            (255 shl 24) or (r shl 16) or (g shl 8) or b.coerceAtLeast(0) })
        val image = decode(enhance(scene).first)
        fun mean(from: Int, until: Int, get: (Int, Int) -> Int): Double { var sum = 0.0; for (y in 0 until h) for (x in from until until) sum += get(x, y) shr 8 and 255; return sum / h / (until - from) }
        fun black(get: (Int, Int) -> Int) = (0 until h).sumOf { y -> (220 until 380).count { get(it, y) shr 8 and 255 < 16 } }
        val source = { x: Int, y: Int -> scene.pixels[y * w + x] }
        assertTrue("Shadows were closed", mean(220, 380, image::getRGB) > mean(220, 380, source) * 1.15)
        assertTrue(black(image::getRGB) <= black(source))
        val glass = image.getRGB(80, 300); assertTrue("Tinted window", listOf(16, 8, 0).map { glass shr it and 255 }.let { it.max() - it.min() } <= 2)
    }
    @Test fun noisyShadowsOfADaylightPictureDoNotCostItsTexture() {
        val w = 900; val h = 700; val random = java.util.Random(8)
        fun cloth(x: Int, y: Int) = 130.0 + (if ((x / 3 + y / 3) % 2 == 0) 5 else -5)
        val scene = Picture(w, h, IntArray(w * h) { i -> val x = i % w; val y = i / w; val shade = x < 200; val calm = x > 500
            val base = if (shade) 30.0 else if (calm) 200.0 else cloth(x, y); val sigma = if (shade) 6.0 else if (calm) 0.6 else 1.2
            fun c() = (base + random.nextGaussian() * sigma).toInt().coerceIn(0, 255)
            (255 shl 24) or (c() shl 16) or (c() shl 8) or c() })
        val image = decode(enhance(scene).first)
        fun weave(get: (Int, Int) -> Int): Double { var sum = 0.0; var count = 0; for (y in 100 until 600) for (x in 260 until 440) { sum += (get(x, y) shr 8 and 255) * (if ((x / 3 + y / 3) % 2 == 0) 1 else -1); count++ }; return sum / count }
        assertTrue("${weave(image::getRGB)}", weave(image::getRGB) > 4.0)
    }
    @Test fun aColourCastIsReducedButAColouredSceneIsNot() {
        fun flat(r: Int, g: Int, b: Int) = Picture(320, 240, IntArray(76_800) { i -> val k = 0.6 + 0.4 * ((i % 320) / 320.0); (255 shl 24) or ((r * k).toInt() shl 16) or ((g * k).toInt() shl 8) or (b * k).toInt() })
        fun cast(p: Picture): Int { val c = decode(enhance(p, look = PhotoLook.NONE.copy(whiteBalance = 1f)).first).getRGB(200, 120); return (c shr 16 and 255) - (c and 255) }
        val warm = flat(190, 180, 168); val before = warm.pixels[120 * 320 + 200].let { (it shr 16 and 255) - (it and 255) }
        assertTrue("$before to ${cast(warm)}", cast(warm) in 1 until before)
        val red = flat(200, 60, 40); assertEquals(red.pixels[120 * 320 + 200].let { (it shr 16 and 255) - (it and 255) }.toDouble(), cast(red).toDouble(), 4.0)
    }
    @Test fun cleanPhotographIsBarelyTouchedAndHasNoStripSeams() {
        val clean = picture(900, 700, 0.0); val (small, _) = enhance(clean, strip = 65_536); val (whole, _) = enhance(clean, strip = 4_000_000)
        assertArrayEquals("Strip size must not change a pixel", whole, small)
        assertTrue(psnr(decode(whole), clean) > 24)
    }
    @Test fun threadsAreDeterministicAndMemoryStaysAtOneStrip() {
        val source = picture(1200, 1600, 5.0); val (one, _) = enhance(source, 1); val (many, _) = enhance(source, 7)
        assertArrayEquals(one, many); assertTrue("Read ${source.largestRead} rows", source.largestRead <= 260)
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
    /** Black clips its own noise, so a lit wall in a dark room is far noisier than the quietest places suggest. */
    @Test fun aDarkSceneIsCleanedByWhatItsLitPartsShow() {
        val random = java.util.Random(5); val w = 900; val h = 700
        fun truth(x: Int, y: Int) = if (x in 60 until 260) 70.0 else if (x in 600 until 620 && y in 300 until 320) 200.0 else 9.0
        val pixels = IntArray(w * h) { i -> val t = truth(i % w, i / w); val c = IntArray(3) { (t + random.nextGaussian() * (0.8 + t * 0.25).coerceAtMost(20.0)).toInt().coerceIn(0, 255) }
            (255 shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2] }
        val source = object : PixelRows { override val width = w; override val height = h; override fun read(top: Int, rows: Int, into: IntArray) { pixels.copyInto(into, 0, top * w, (top + rows) * w) } }
        val out = java.io.ByteArrayOutputStream(); PhotoEnhancer(4).use { it.enhance(source, out, look = PhotoLook.NONE.copy(denoise = 1f)) }
        val image = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(out.toByteArray()))
        fun spread(shift: Int, get: (Int, Int) -> Int): Double { val v = (100 until 600).flatMap { y -> (100 until 220).map { x -> (get(x, y) shr shift and 255).toDouble() } }; val m = v.average(); return kotlin.math.sqrt(v.sumOf { (it - m) * (it - m) } / v.size) }
        for (shift in listOf(16, 0)) { val before = spread(shift) { x, y -> pixels[y * w + x] }; val after = spread(shift) { x, y -> image.getRGB(x, y) }; assertTrue("Lit wall $before -> $after", after < before / 4) }
        assertTrue("A small lamp stays", (605 until 615).flatMap { x -> (305 until 315).map { y -> image.getRGB(x, y) and 255 } }.average() > 150)
    }
}
