package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class PortraitRowsTest {
    private class Rows(override val width: Int, override val height: Int, val pixels: IntArray) : PixelRows {
        override fun read(top: Int, rows: Int, into: IntArray) { pixels.copyInto(into, 0, top * width, (top + rows) * width) }
    }
    private fun grey(v: Int) = (255 shl 24) or (v shl 16) or (v shl 8) or v
    /** A bright textured disc stands for the person before a finely striped wall. */
    private fun scene(w: Int, h: Int) = Rows(w, h, IntArray(w * h) { i -> val x = i % w; val y = i / w
        if (hypot(x - w / 2.0, y - h / 2.0) < h / 4.0) grey(200 + (x + y) % 2 * 20) else grey(if (x / 4 % 2 == 0) 40 else 110) })
    @Test fun thePersonStaysSharpAndOnlyTheBackgroundIsBlurred() {
        val source = scene(1200, 900); val small = source.reduced(600)
        val outline = FloatArray(small.pixels.size) { i -> if (hypot(i % small.width - small.width / 2.0, i / small.width - small.height / 2.0) < small.height / 4.0 + 3) 1f else 0f }
        val rows = PortraitRows(source, small, outline, 1f) { count, block -> block(0, count) }
        val out = IntArray(1200 * 900); rows.read(0, 900, out)
        for (y in 440 until 460) for (x in 500 until 700) assertEquals(source.pixels[y * 1200 + x], out[y * 1200 + x])
        val wall = (100 until 200).map { out[120 * 1200 + it] and 255 }
        assertTrue("Stripes disappear: ${wall.min()}..${wall.max()}", wall.max() - wall.min() < 12)
        assertTrue("In linear light the mean is brighter than the mean of the values", wall.average() > 76)
        // Just outside the person the wall must not take on the person's brightness.
        assertTrue("No glow", (out[450 * 1200 + 600 + 225 + 14] and 255) < 125)
        // Any band equals the same rows of the whole picture.
        val band = IntArray(1200 * 50); rows.read(333, 50, band); for (i in band.indices) assertEquals(out[333 * 1200 + i], band[i])
    }
    @Test fun anotherBackdropLeavesThePersonAlone() {
        val source = Rows(1200, 900, IntArray(1200 * 900) { i -> if (hypot(i % 1200 - 600.0, i / 1200 - 450.0) < 225) 0xffb06040.toInt() else 0xff2080c0.toInt() }); val small = source.reduced(600)
        val outline = FloatArray(small.pixels.size) { i -> if (hypot(i % small.width - small.width / 2.0, i / small.width - small.height / 2.0) < small.height / 4.0) 1f else 0f }
        val rows = PortraitRows(source, small, outline, 1f) { count, block -> block(0, count) }; val out = IntArray(1200 * 900)
        for (backdrop in listOf(Backdrop.GREY, Backdrop.STUDIO)) { rows.before(backdrop).read(0, 900, out); assertEquals(source.pixels[450 * 1200 + 600], out[450 * 1200 + 600]); val wall = out[60 * 1200 + 60]; val r = wall shr 16 and 255; val b = wall and 255
            assertTrue("$backdrop has no colour: $r $b", abs(r - b) < 8); if (backdrop == Backdrop.STUDIO) assertTrue(r < 40) else assertEquals(107, r, 2) }
    }
    private fun assertEquals(wanted: Int, found: Int, room: Int) = assertTrue("$found instead of $wanted", abs(wanted - found) <= room)
    @Test fun aWiderLensBlursMore() {
        val strengths = PortraitRows.APERTURES.map(PortraitRows::strength); assertEquals(strengths.sortedDescending(), strengths); assertEquals(PortraitRows.USUAL, PortraitRows.strength(2.8f), 1e-6f)
        for (a in PortraitRows.APERTURES) assertEquals(a, PortraitRows.aperture(PortraitRows.strength(a)), 1e-4f)
    }
    /** A hard step would look cut out with scissors, and the wall must not shine through the person's inside. */
    @Test fun theOutlineFadesOverAFewPixels() {
        val w = 1200; val source = Rows(w, 900, IntArray(w * 900) { if (it % w < 600) grey(210) else grey(40) }); val small = source.reduced(600)
        val outline = FloatArray(small.pixels.size) { if (it % small.width < small.width / 2) 1f else 0f }; val out = IntArray(w * 900); PortraitRows(source, small, outline, 1.5f) { count, block -> block(0, count) }.read(0, 900, out)
        val line = (560 until 640).map { out[450 * w + it] and 255 }; assertTrue("$line", line.first() > 200 && line.last() < 60)
        assertTrue("$line", line.zipWithNext { a, b -> a - b }.max() < 140); assertTrue("Never brighter or darker than both sides: $line", line.all { it in 38..212 })
    }
    @Test fun aPictureWithoutPeopleIsNotAPortrait() = assertNull(PortraitRows.of(scene(400, 300).let { s -> Rows(400, 300, IntArray(120_000) { grey(if (it % 400 / 16 % 2 == 0) 60 else 90) }) }, 90))
    /** The network misses part of a shoulder and takes a piece of the wall with it. The colours around the outline put both right. */
    @Test fun coloursCorrectACoarseOutline() {
        val w = 600; val h = 600; val person = 0xff2c3e66.toInt(); val wall = 0xffc8b496.toInt()
        val source = Rows(w, h, IntArray(w * h) { i -> if (i % w in 200 until 400 && i / w >= 200) person else wall }); val small = source.reduced(600)
        val outline = FloatArray(w * h) { i -> val x = i % w; val y = i / w
            when { x in 380 until 400 && y in 300 until 360 -> 0.3f; x in 400 until 412 && y in 450 until 520 -> 0.7f; x in 480 until 500 && y in 100 until 120 -> 1f; x in 200 until 400 && y >= 200 -> 1f; else -> 0f } }
        val found = PortraitRows(source, small, outline, 1f) { count, block -> block(0, count) }.person
        assertTrue("Shoulder ${found[330 * w + 390]}", found[330 * w + 390] > 0.95f)
        assertTrue("Wall beside the arm ${found[485 * w + 406]}", found[485 * w + 406] < 0.05f)
        assertTrue("Loose fragment ${found[110 * w + 490]}", found[110 * w + 490] < 0.05f)
        assertTrue("Inside", found[400 * w + 300] > 0.99f)
    }
    /** The frame of a pair of glasses sticks out beyond a face, where a coarse outline never reaches. A loose picture on the wall is left alone. */
    @Test fun thinThingsThatTouchThePersonStayWithThemBeforeACalmWall() {
        val w = 1000; val h = 1000; val person = 0xff6a4634.toInt(); val wall = 0xffd0cfcc.toInt(); val metal = 0xff403a38.toInt()
        fun wire(x: Int, y: Int) = x in 400 until 422 && (y in 280 until 282 || y in 311 until 313) || x in 420 until 422 && y in 280 until 313
        val source = Rows(w, h, IntArray(w * h) { i -> val x = i % w; val y = i / w; if (x in 200 until 400 && y >= 200) person else if (wire(x, y) || x in 500 until 504 && y in 280 until 310) metal else wall })
        val outline = FloatArray(w * h) { i -> if (i % w in 200 until 400 && i / w >= 200) 1f else 0f }
        val found = PortraitRows(source, source.reduced(1000), outline, 1f) { count, block -> block(0, count) }.person
        assertTrue("Far rim ${found[295 * w + 421]}", found[295 * w + 421] > 0.6f); assertTrue("Lens ${found[295 * w + 410]}", found[295 * w + 410] > 0.6f)
        assertTrue("Wall above ${found[250 * w + 412]}", found[250 * w + 412] < 0.05f); assertTrue("Loose ${found[295 * w + 502]}", found[295 * w + 502] < 0.05f)
    }
    /** The gap between two boards of a door begins at the ear and goes on. It is no part of the head. */
    @Test fun aLineOfTheWallThatStartsAtThePersonIsNotKept() {
        val w = 1000; val h = 1000; val person = 0xff6a4634.toInt(); val wall = 0xffd0cfcc.toInt(); val gap = 0xff403a38.toInt()
        val source = Rows(w, h, IntArray(w * h) { i -> val x = i % w; val y = i / w; if (x in 200 until 400 && y >= 200) person else if (x >= 400 && y in 300 until 302) gap else wall })
        val found = PortraitRows(source, source.reduced(1000), FloatArray(w * h) { i -> if (i % w in 200 until 400 && i / w >= 200) 1f else 0f }, 1f) { count, block -> block(0, count) }.person
        assertTrue("Gap ${found[300 * w + 425]}", found[300 * w + 425] < 0.05f); assertTrue("Head ${found[300 * w + 380]}", found[300 * w + 380] > 0.95f)
    }
    /** Before a boarded wall the hinge of the glasses is still recognised, because it ends beside the face; before leaves nothing can be told apart. */
    @Test fun aHingeStaysWithTheFaceBeforeABusyWallButLeavesDoNot() {
        val w = 1000; val h = 1000; val person = 0xff6a4634.toInt(); val metal = 0xffe4e6e0.toInt(); val outline = FloatArray(w * h) { i -> if (i % w in 200 until 500 && i / w >= 200) 1f else 0f }
        fun found(wall: (Int, Int) -> Int): FloatArray { val source = Rows(w, h, IntArray(w * h) { i -> val x = i % w; val y = i / w; if (x in 200 until 500 && y >= 200) person else if (x in 502 until 517 && y in 400 until 413) metal else wall(x, y) })
            return PortraitRows(source, source.reduced(1000), outline, 1f) { count, block -> block(0, count) }.person }
        val boards = found { _, y -> if (y / 30 % 2 == 0) 0xffb49082.toInt() else 0xff8c6a60.toInt() }
        assertTrue("Hinge ${boards[406 * w + 508]}", boards[406 * w + 508] > 0.9f); assertTrue("Wall beside it ${boards[430 * w + 508]}", boards[430 * w + 508] < 0.05f); assertTrue("Wall behind it ${boards[406 * w + 530]}", boards[406 * w + 530] < 0.05f)
        val leaves = found { x, y -> if ((x / 13 + y / 13) % 2 == 0) 0xff4f7a3c.toInt() else 0xffa8c078.toInt() }
        val kept = (210 until 990).sumOf { y -> (505 until 530).count { x -> leaves[y * w + x] > 0.5f } }
        assertTrue("Leaves kept sharp: $kept", kept < 100)
    }
    /** A white shirt before a white window: colours cannot tell the two apart, so the network's outline has to count. */
    @Test fun aShirtAsWhiteAsTheWindowIsNotEaten() {
        val w = 600; val h = 600; val skin = 0xff5a3c2e.toInt(); val shirt = 0xfff0f1f2.toInt(); val window = 0xfff3f3f2.toInt()
        fun body(x: Int, y: Int) = y >= 330 && x in 150 until 450
        fun head(x: Int, y: Int) = x in 230 until 370 && y in 120 until 330
        val source = Rows(w, h, IntArray(w * h) { i -> val x = i % w; val y = i / w; if (head(x, y)) skin else if (body(x, y)) shirt else window })
        val outline = FloatArray(w * h) { i -> if (head(i % w, i / w) || body(i % w, i / w)) 1f else 0f }
        val found = PortraitRows(source, source.reduced(600), outline, 1f) { count, block -> block(0, count) }.person
        for ((x, y) in listOf(170 to 350, 200 to 340, 430 to 350, 165 to 500)) assertTrue("Shirt at $x, $y: ${found[y * w + x]}", found[y * w + x] > 0.8f)
        assertTrue("Window ${found[250 * w + 100]}", found[250 * w + 100] < 0.05f)
    }
    @Test fun theSameOutlineServesEveryStrength() {
        val source = scene(600, 450); val small = source.reduced(600); val outline = FloatArray(small.pixels.size) { i -> if (hypot(i % 600 - 300.0, i / 600 - 225.0) < 450 / 4.0) 1f else 0f }
        val strong = PortraitRows(source, small, outline, 1.5f) { count, block -> block(0, count) }; val gentle = strong.blurred(0.1f); assertSame(strong.person, gentle.person); assertEquals(0.1f, gentle.strength, 0f)
        fun stripes(rows: PixelRows): Int { val out = IntArray(600 * 10); rows.read(40, 10, out); val wall = (40 until 120).map { out[5 * 600 + it] and 255 }; return wall.max() - wall.min() }
        assertTrue("${stripes(gentle)} and ${stripes(strong)}", stripes(gentle) > stripes(strong) * 2)
    }
    /** The outline must land on the same place whichever way the phone was held. */
    @Test fun theOutlineTurnsWithThePicture() {
        val upright = drawnPerson(480, 640); val a = PortraitRows.of(upright, 0) ?: return fail("Nobody found")
        val lying = Rows(640, 480, IntArray(640 * 480) { i -> val x = i % 640; val y = i / 640; upright.pixels[x * 480 + (479 - y)] })
        val b = PortraitRows.of(lying, 90) ?: return fail("Nobody found when lying")
        var difference = 0.0; for (y in 0 until 640) for (x in 0 until 480) difference += abs(a.person[y * 480 + x] - b.person[(479 - x) * 640 + y])
        assertTrue("Mean difference ${difference / 307_200}", difference / 307_200 < 0.03)
    }
    private fun drawnPerson(w: Int, h: Int) = Rows(w, h, IntArray(w * h) { i -> val x = i % w - w / 2.0; val y = (i / w).toDouble()
        val face = hypot(x / 70, (y - 220) / 92) < 1; val hair = hypot(x / 84, (y - 200) / 108) < 1; val body = y > 330 && abs(x) < 60 + (y - 330) * 0.7 && abs(x) < 170; val neck = abs(x) < 34 && y in 290.0..345.0
        val eye = hypot((abs(x) - 27) / 11, (y - 205) / 6) < 1; val mouth = hypot(x / 24, (y - 262) / 7) < 1
        when { eye -> 0xff30241e.toInt(); face && mouth -> 0xffb05a50.toInt(); face && y > 160 || neck -> 0xffd8a585.toInt(); hair -> 0xff3a2820.toInt(); body -> 0xff33507c.toInt(); else -> 0xffb9c4bb.toInt() } })
}
