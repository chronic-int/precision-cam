package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class EraserTest {
    private fun grey(v: Int) = v.coerceIn(0, 255).let { (255 shl 24) or (it shl 16) or (it shl 8) or it }
    private fun apart(a: PixelArea, b: HeldPixels, l: Int, t: Int, w: Int, h: Int): Double { val x = IntArray(w * h); val y = IntArray(w * h); a.read(l, t, w, h, x); b.read(l, t, w, h, y); return x.indices.sumOf { abs((x[it] shr 8 and 255) - (y[it] shr 8 and 255)).toDouble() } / x.size }
    /** A wall of tiles with a horizon above it, and a red ball that shall go. */
    private fun scene(w: Int, h: Int, ball: Boolean): HeldPixels { val random = java.util.Random(3); return HeldPixels(w, h, IntArray(w * h) { val x = it % w; val y = it / w; val u = w / 40
        if (ball && (x - w / 2) * (x - w / 2) + (y - h / 2) * (y - h / 2) < h * h / 100) (255 shl 24) or (210 shl 16) or (20 shl 8) or 20 else grey((if (y < h * 0.48) 200 else if ((x / u + y / u) % 2 == 0) 90 else 130) + random.nextInt(7) - 3) }) }

    @Test fun somethingBeforeAPatternGoesAndThePatternGoesOn() {
        val with = scene(800, 600, true); val without = scene(800, 600, false); val started = System.nanoTime(); val done = Eraser.mend(with, listOf(Wipe(0.09f, listOf(0.5f to 0.5f)))); println("BENCH erase ${(System.nanoTime() - started) / 1_000_000} ms, was ${apart(with, without, 340, 240, 120, 120)}, is ${apart(done, without, 340, 240, 120, 120)}")
        assertTrue(apart(with, without, 340, 240, 120, 120) > 40); assertTrue(apart(done, without, 340, 240, 120, 120) < 14)
        val all = IntArray(800 * 600); done.read(0, 0, 800, 600, all); assertTrue("Nothing red is left", all.none { (it shr 16 and 255) - (it shr 8 and 255) > 60 })
        assertEquals("What was not touched is as it was", with.pixels[100 * 800 + 100], all[100 * 800 + 100])
    }
    @Test fun theSmallCopyShowsWhatTheFileWillShow() { val with = scene(800, 600, true); val done = Eraser.mend(with, listOf(Wipe(0.09f, listOf(0.5f to 0.5f)))); val small = done.reduced(200); assertTrue(small.pixels.none { (it shr 16 and 255) - (it shr 8 and 255) > 60 })
        // Strips and wholes are the same pixels.
        val strip = IntArray(800 * 40); done.read(0, 280, 800, 40, strip); val all = IntArray(800 * 600); done.read(0, 0, 800, 600, all); for (i in strip.indices) assertEquals(all[280 * 800 + i], strip[i]) }
    @Test fun aLongStrokeAtTheEdgeAndALargePictureWork() {
        val w = 5_000; val h = 3_000; val big = HeldPixels(w, h, IntArray(w * h) { val x = it % w; val y = it / w; if (x < 220 && y in 1_000..2_000) grey(10) else grey((150 + 40 * sin(y / 90.0)).toInt()) })
        val done = Eraser.mend(big, listOf(Wipe(0.05f, listOf(0f to 0.3f, 0.02f to 0.5f, 0f to 0.7f)))); val part = IntArray(200 * 900); done.read(0, 1_050, 200, 900, part); assertTrue(part.count { (it and 255) < 60 } < part.size / 100) }
    @Test fun aStrokeOverEverythingIsRefused() { assertNull(Eraser.plan(HeldPixels(300, 200, IntArray(60_000) { grey(100) }), Wipe(0.25f, listOf(0f to 0f, 1f to 0f, 1f to 0.5f, 0f to 0.5f, 0f to 1f, 1f to 1f)))) }
    @Test fun aFileThatLiesOnItsSideIsMendedLikeThePictureThatWasSeen() { val seen = scene(600, 400, true); val wipes = listOf(Wipe(0.09f, listOf(0.5f to 0.5f)), Wipe(0.04f, listOf(0.2f to 0.3f, 0.3f to 0.8f))); val wanted = IntArray(600 * 400); Eraser.mend(seen, wipes).read(0, 0, 600, 400, wanted)
        for (turn in listOf(0, 90, 180, 270)) for (mirror in listOf(false, true)) { val lying = turn % 180 != 0; val w = if (lying) 400 else 600; val h = if (lying) 600 else 400
            // The file is the seen picture turned back: a stripped map finds each of its pixels.
            val index = HeldPixels(w, h, IntArray(w * h) { it }); val order = IntArray(600 * 400); SeenArea(index, turn, mirror).read(0, 0, 600, 400, order); val pixels = IntArray(w * h); for (i in order.indices) pixels[order[i]] = seen.pixels[i]
            val done = Eraser.mend(HeldPixels(w, h, pixels), seen, turn, mirror, wipes); val got = IntArray(600 * 400); SeenArea(done, turn, mirror).read(0, 0, 600, 400, got); assertArrayEquals("turn $turn mirror $mirror", wanted, got) } }
    @Test fun realPhotoForALook() { val out = System.getenv("ERASER_OUT") ?: return; for ((name, wipe) in listOf("boats" to Wipe(0.05f, listOf(0.06f to 0.68f, 0.12f to 0.68f, 0.18f to 0.68f, 0.05f to 0.8f, 0.18f to 0.8f, 0.05f to 0.95f, 0.18f to 0.95f)), "boats" to Wipe(0.09f, listOf(0.86f to 0.56f, 0.97f to 0.56f)), "beach" to Wipe(0.06f, listOf(0.5f to 0.5f)))) {
        val image = javax.imageio.ImageIO.read(javaClass.getResource("/quality/$name.jpg")); val area = HeldPixels(image.width, image.height, image.getRGB(0, 0, image.width, image.height, null, 0, image.width)); val done = Eraser.mend(area, listOf(wipe)); val all = IntArray(area.width * area.height); done.read(0, 0, area.width, area.height, all)
        image.setRGB(0, 0, area.width, area.height, all, 0, area.width); javax.imageio.ImageIO.write(image, "png", java.io.File(out, "$name-${wipe.places.size}.png")) } }
}
