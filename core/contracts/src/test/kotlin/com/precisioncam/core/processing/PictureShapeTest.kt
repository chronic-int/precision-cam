package com.precisioncam.core.processing

import com.precisioncam.core.camera.PhotoOrientation
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class PictureShapeTest {
    /** Red grows to the right and green downwards, so every pixel says where it was. */
    private fun map(w: Int, h: Int) = HeldPixels(w, h, IntArray(w * h) { (255 shl 24) or ((it % w) * 255 / (w - 1) shl 16) or ((it / w) * 255 / (h - 1) shl 8) or 40 })
    private fun PixelRows.all() = IntArray(width * height).also { read(0, height, it) }

    @Test fun aLevelCutIsAnExactCopy() {
        val source = map(120, 80); val frame = PictureShape(0.25f, 0.5f, 0.4f, 0.5f).inFile(120, 80, 0, false); assertEquals(PlacedFrame(30.0, 40.0, 48, 40, 0f), frame)
        val cut = ShapedRows(source, frame).all(); for (y in 0 until 40) for (x in 0 until 48) assertEquals(source.pixels[(20 + y) * 120 + 6 + x], cut[y * 48 + x])
    }
    @Test fun aFrameStaysInsideThePhotoWhicheverWayItIsTurned() {
        for (degrees in listOf(-20f, -7f, 3f, 20f)) for ((x, y) in listOf(0.5f to 0.5f, 0.2f to 0.7f)) { val shape = PictureShape(x, y, 1f, 1f, degrees).fitted(400f, 300f); assertTrue(shape.width < 1f)
            val c = cos(degrees * Math.PI / 180); val s = sin(degrees * Math.PI / 180)
            for (i in listOf(-0.5, 0.5)) for (j in listOf(-0.5, 0.5)) { val a = i * shape.width * 400; val b = j * shape.height * 300; assertTrue(x * 400 + c * a + s * b in -0.1..400.1); assertTrue(y * 300 - s * a + c * b in -0.1..300.1) }
            assertTrue(shape.fits(400f, 300f)) }
        assertTrue(PictureShape.WHOLE.fits(400f, 300f)); assertTrue(PictureShape.WHOLE.whole); assertFalse(PictureShape(degrees = 1f).whole)
    }
    @Test fun aFormatIsTheLargestFrameThatFits() {
        val square = PictureShape.of(1f, PictureShape.WHOLE, 400f, 300f); assertEquals(0.75f, square.width, 1e-4f); assertEquals(1f, square.height, 1e-4f)
        // On a photo that was turned the long side stands, so 16:9 is cut the other way round.
        val turned = PictureShape.of(16 / 9f, PictureShape.WHOLE.turned(), 400f, 300f); assertEquals(9 / 16f, turned.width * 400 / (turned.height * 300), 1e-3f)
        assertEquals(1f, PictureShape.of(null, PictureShape(0.5f, 0.5f, 0.3f, 0.3f), 400f, 300f).width, 1e-4f)
    }
    /** What a viewer makes of a file: first the turn, then the mirror. */
    private fun seen(p: Reduced, turn: Int, mirror: Boolean): Reduced { var now = p
        repeat(turn / 90) { val a = now; now = Reduced(a.height, a.width, IntArray(a.pixels.size) { val x = it % a.height; val y = it / a.height; a.pixels[(a.height - 1 - x) * a.width + y] }) }
        if (mirror) { val a = now; now = Reduced(a.width, a.height, IntArray(a.pixels.size) { a.pixels[it / a.width * a.width + a.width - 1 - it % a.width] }) }; return now }
    @Test fun theSamePartIsCutWhateverMarkTheFileCarries() {
        val file = map(160, 120)
        for (turn in listOf(0, 90, 180, 270)) for (mirror in listOf(false, true)) for (shape in listOf(PictureShape(0.3f, 0.6f, 0.4f, 0.5f), PictureShape(0.45f, 0.55f, 0.5f, 0.4f, 8f), PictureShape(0.45f, 0.55f, 0.5f, 0.4f, -8f, 1), PictureShape(0.45f, 0.55f, 0.5f, 0.4f, 8f, 3, true))) {
            // Once cut in the file's own pixels and then seen, once seen first and then cut.
            val first = seen(Reduced(160, 120, file.pixels), turn, mirror); val upright = HeldPixels(first.width, first.height, first.pixels)
            val wanted = ShapedRows(upright, shape.inFile(first.width, first.height, 0, false)).let { seen(Reduced(it.width, it.height, it.all()), shape.turns * 90, shape.mirrored) }
            val (newTurn, newMirror) = shape.placed(turn, mirror); PhotoOrientation.exif(newTurn, newMirror)
            val got = ShapedRows(file, shape.inFile(160, 120, turn, mirror)).let { seen(Reduced(it.width, it.height, it.all()), newTurn, newMirror) }
            assertEquals(wanted.width, got.width); assertEquals(wanted.height, got.height)
            for (i in got.pixels.indices) { val a = got.pixels[i]; val b = wanted.pixels[i]; assertTrue("turn $turn mirror $mirror $shape", abs((a shr 16 and 255) - (b shr 16 and 255)) <= 5 && abs((a shr 8 and 255) - (b shr 8 and 255)) <= 5) }
        }
    }
    @Test fun turningAndMirroringBringBackThePhotoAfterFullRounds() {
        assertEquals(PictureShape.WHOLE, PictureShape.WHOLE.turned().turned().turned().turned()); assertEquals(PictureShape.WHOLE, PictureShape.WHOLE.mirrored().mirrored())
        // On a mirrored photo clockwise is still clockwise to the eye.
        val picture = map(6, 4).let { Reduced(6, 4, it.pixels) }; val mirrored = PictureShape.WHOLE.mirrored(); val both = mirrored.turned()
        val wanted = seen(seen(picture, 0, true), 90, false); val got = seen(picture, both.turns * 90, both.mirrored); assertTrue(wanted.pixels.contentEquals(got.pixels))
    }
    @Test fun rowsReadInStripsAreTheRowsOfTheWhole() {
        val rows = ShapedRows(map(300, 200), PictureShape(degrees = 6f, width = 0.7f, height = 0.7f).inFile(300, 200, 0, false)); val whole = rows.all(); val strip = IntArray(rows.width * 30)
        for (top in listOf(0, 17, 60)) { rows.read(top, 30, strip); for (i in strip.indices) assertEquals(whole[top * rows.width + i], strip[i]) }
        val small = rows.reduced(70); assertEquals(70, maxOf(small.width, small.height)); val a = small.pixels[small.pixels.size / 2 + small.width / 2]; val b = whole[rows.height / 2 * rows.width + rows.width / 2]; assertTrue(abs((a shr 8 and 255) - (b shr 8 and 255)) < 6)
    }
    private fun house(w: Int, h: Int) = HeldPixels(w, h, IntArray(w * h) { val x = it % w; val y = it / w; val v = if (y < h * 0.35) 210 else if (y > h * 0.8) 70 else if (x / 60 % 2 == 0 && y / 50 % 2 == 0) 40 else 160; (255 shl 24) or (v shl 16) or (v shl 8) or v })
    @Test fun aHangingPhotoIsFoundAndAStraightOneLeftAlone() {
        for (hang in listOf(-6f, -2.4f, 1.5f, 5f)) { val rows = ShapedRows(house(900, 700), PictureShape(0.5f, 0.5f, 0.75f, 0.75f, hang).inFile(900, 700, 0, false)); val found = Upright.find(rows.reduced(640)); assertNotNull("$hang", found); assertEquals(-hang, found!!, 0.35f) }
        assertNull(Upright.find(house(900, 700).reduced(640)))
    }
    @Test fun aPhotoWithoutLinesIsNotTurned() { val random = java.util.Random(4); val soft = FloatArray(60 * 45) { random.nextInt(256).toFloat() }
        val clouds = Reduced(600, 450, IntArray(600 * 450) { val x = it % 600 / 10; val y = it / 600 / 10; val v = soft[y * 60 + x].toInt(); (255 shl 24) or (v shl 16) or (v shl 8) or v }); val round = Reduced(600, 450, IntArray(600 * 450) { val x = it % 600 - 300; val y = it / 600 - 220; val v = if (x * x + y * y < 150 * 150) 220 else 60; (255 shl 24) or (v shl 16) or (v shl 8) or v })
        assertNull(Upright.find(round)); assertNull(Upright.find(Reduced(20, 20, IntArray(400)))); Upright.find(clouds)?.let { assertTrue(abs(it) < 1f) } }
    @Test fun aHorizonIsFoundInARealPhotoAndLeaningPalmsAreNoWalls() {
        fun hung(name: String, degrees: Float): Float? { val image = javax.imageio.ImageIO.read(javaClass.getResource("/quality/$name.jpg")); val area = HeldPixels(image.width, image.height, image.getRGB(0, 0, image.width, image.height, null, 0, image.width))
            return Upright.find(ShapedRows(area, PictureShape(0.5f, 0.5f, 0.75f, 0.75f, degrees).inFile(area.width, area.height, 0, false)).reduced(640)) }
        // The photographer let the beach hang by a little more than one degree.
        assertEquals(6.4f, hung("beach", -5f)!!, 0.4f); assertEquals(-2.6f, hung("beach", 4f)!!, 0.4f)
        for (degrees in listOf(0f, -5f, 4f)) assertNull(hung("boats", degrees))
    }
}
