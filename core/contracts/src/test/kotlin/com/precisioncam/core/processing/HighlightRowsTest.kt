package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class HighlightRowsTest {
    private val w = 640; private val h = 480
    /** A dark room on the left and a striped, very bright street on the right, photographed for a time and seen from a place. */
    private fun photo(exposure: Double, moved: Int = 0, seed: Int = 1, street: Boolean = true): YuvFrame { val frame = YuvFrame.allocate(w, h); val random = Random(seed)
        for (y in 0 until h) for (x in 0 until w) { val a = x + moved; val b = y + moved / 2
            val light = if (a > 400 && street) 2.1 + 0.8 * sin(b / 9.0) else 0.10 + 0.08 * sin(a / 13.0) * sin(b / 11.0) + if (a in 100..180 && b in 100..300) 0.35 else 0.0
            frame.y[y * w + x] = ((light * exposure).coerceIn(0.0, 1.0).pow(1 / 2.2) * 255 + random.nextDouble(-2.0, 2.0)).toInt().coerceIn(0, 255).toByte() }
        frame.u.fill(128.toByte()); frame.v.fill(128.toByte()); for (i in frame.v.indices) if (i % (w / 2) > 200) frame.v[i] = (if (exposure < 0.9) 118 else 128).toByte(); return frame }
    private fun read(rows: PlanarRows): FloatArray { val y = FloatArray(w * h); rows.read(0, h, y, FloatArray(w * h / 4), FloatArray(w * h / 4)) { n, f -> f(0, n) }; return y }
    @Test fun theStreetComesBackAndTheRoomStays() {
        val bright = photo(1.0); val rows = HighlightRows.of(bright, bright, photo(0.3, moved = 9, seed = 2)); assertNotNull(rows); val out = read(rows!!); val before = read(bright)
        var changed = 0; for (y in 0 until h) for (x in 0 until 390) if (out[y * w + x] != before[y * w + x]) changed++
        assertTrue("$changed pixels of the room changed", changed < w)
        fun span(of: FloatArray) = (200 until 280).map { of[it * w + 520] }.let { it.max() - it.min() }
        assertTrue("Stripes ${span(before)} to ${span(out)}", span(out) > 25 && span(before) < span(out) - 10)
        // The stripes lie where they are in the ordinary photo, although the hand had moved.
        val top = (190 until 250).maxBy { out[it * w + 520] }; val real = (190 until 250).maxBy { sin(it / 9.0) }; assertTrue("$top instead of $real", abs(top - real) < 9)
        val overview = rows.overview(); assertTrue(overview.luma.max() <= 254f)
        val part = FloatArray(w * 20); rows.read(100, 20, part, FloatArray(w * 5), FloatArray(w * 5)) { n, f -> f(0, n) }; for (i in part.indices) assertEquals(out[100 * w + i], part[i], 0f)
    }
    @Test fun nothingIsDoneWhereNothingIsLost() = assertNull(photo(1.0, street = false).let { HighlightRows.of(it, it, photo(0.3, street = false)) })
    @Test fun twoDifferentViewsAreNotMixed() { val other = photo(0.3); other.y.reverse(); assertNull(photo(1.0).let { HighlightRows.of(it, it, other) }) }
}
