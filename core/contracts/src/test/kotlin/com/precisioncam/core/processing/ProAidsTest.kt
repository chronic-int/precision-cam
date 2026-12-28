package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test

class ProAidsTest {
    private val w = 80; private val h = 60
    private fun grey(v: Int) = 0xFF000000.toInt() or (v shl 16) or (v shl 8) or v
    @Test fun aBurntCornerIsStripedAndCounted() {
        val picture = IntArray(w * h) { if (it % w < 20 && it / w < 20) grey(255) else grey(120) }; val read = ProAids.read(picture, w, h, true, true, false)
        assertEquals(400f / (w * h), read.white, 1e-6f); val marks = checkNotNull(read.marks); val inside = marks.indices.count { marks[it] != 0 && it % w < 20 && it / w < 20 }
        assertTrue("Stripes, not a solid patch: $inside", inside in 100..200); assertEquals(inside, marks.count { it != 0 })
    }
    @Test fun aSaturatedFlowerIsNotBurnt() { val read = ProAids.read(IntArray(w * h) { 0xFFFF2040.toInt() }, w, h, true, true, false); assertEquals(0f, read.white, 0f); assertTrue(checkNotNull(read.marks).all { it == 0 }) }
    @Test fun onlyTheSharpEdgeIsMarked() {
        // To the left a step from one pixel to the next, to the right the same step spread over ten.
        val picture = IntArray(w * h) { val x = it % w; grey(if (x < 20) 60 else if (x < 50) 180 else if (x < 60) 180 - (x - 50) * 12 else 60) }; val marks = checkNotNull(ProAids.read(picture, w, h, false, false, true).marks)
        val columns = marks.indices.filter { marks[it] != 0 }.map { it % w }.toSet(); assertTrue(columns.toString(), columns.isNotEmpty() && columns.all { it in 18..21 })
    }
    @Test fun noiseDoesNotGlitter() { val random = java.util.Random(3); val picture = IntArray(w * h) { grey(40 + (random.nextGaussian() * 6).toInt()) }; val marks = checkNotNull(ProAids.read(picture, w, h, false, false, true).marks)
        assertTrue("${marks.count { it != 0 }}", marks.count { it != 0 } < w * h / 100) }
    @Test fun theBarsFollowTheLight() { val read = ProAids.read(IntArray(w * h) { grey(200) }, w, h, true, false, false); assertEquals(200 * ProAids.BARS / 256, read.bars.indices.maxBy { read.bars[it] }); assertNull(read.marks) }
}
