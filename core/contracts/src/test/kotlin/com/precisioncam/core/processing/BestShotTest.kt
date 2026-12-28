package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test

class BestShotTest {
    private val width = 200; private val height = 100
    /** Skin with two eyes: open ones have an iris between whites, closed ones a line. */
    private fun face(open: Boolean): ByteArray = ByteArray(width * height) { 150.toByte() }.also { y ->
        for (eye in listOf(70, 130)) for (r in 44..56) for (c in eye - 12..eye + 12) { val dx = c - eye; val dy = r - 50
            if (open && dx * dx / 144.0 + dy * dy / 36.0 <= 1) y[r * width + c] = (if (dx * dx + dy * dy <= 25) 40 else 215).toByte() else if (!open && dy in -1..0) y[r * width + c] = 80 }
    }
    private val eyes = BestShot.Eyes(100f, 50f, 60f)
    @Test fun openEyesStandOutFromClosedOnes() {
        val open = BestShot.openness(face(true), width, height, eyes); val closed = BestShot.openness(face(false), width, height, eyes)
        assertTrue("$open $closed", open > closed * 3); assertEquals("Outside the picture", 0.0, BestShot.openness(face(true), width, height, BestShot.Eyes(-90f, 50f, 60f)), 0.0)
    }
    @Test fun aSharperPhotoWinsUnlessSomebodyBlinks() {
        fun shot(detail: Double, vararg open: Double) = BestShot.Shot(detail, open.toList())
        assertEquals(1, BestShot.pick(listOf(shot(8.0), shot(10.0), shot(9.0)))); assertEquals(0, BestShot.pick(listOf(shot(9.0, 20.0), shot(10.0, 4.0))))
        assertEquals("One of two people blinks", 2, BestShot.pick(listOf(shot(10.0, 20.0, 3.0), shot(9.5, 5.0, 20.0), shot(9.0, 19.0, 18.0))))
        assertEquals("Far too soft", 1, BestShot.pick(listOf(shot(2.0, 20.0), shot(10.0, 4.0)))); assertEquals("The face was lost", 0, BestShot.pick(listOf(shot(9.0, 20.0), shot(9.5))))
        assertEquals(0, BestShot.pick(listOf(shot(0.0))))
    }
}
