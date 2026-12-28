package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test

class PhotoFormatTest {
    @Test fun everyFormatKeepsTheMiddleOfThePicture() {
        val screen = 1576.0 / 720
        for ((width, height) in listOf(4080 to 3060, 3060 to 4080, 3264 to 2448, 1601 to 1201)) for (format in PhotoFormat.entries) {
            val ratio = format.ratio(screen); val cut = PhotoCut.of(width, height, ratio)
            if (format == PhotoFormat.CLASSIC) { assertNull(cut); continue }
            checkNotNull(cut)
            assertTrue(cut.left >= 0 && cut.top >= 0 && cut.left + cut.width <= width && cut.top + cut.height <= height)
            assertTrue(listOf(cut.left, cut.top, cut.width, cut.height).all { it % 2 == 0 })
            assertEquals(ratio, maxOf(cut.width, cut.height).toDouble() / minOf(cut.width, cut.height), 0.01)
            assertEquals(width >= height || format == PhotoFormat.SQUARE, cut.width >= cut.height)
            assertTrue(kotlin.math.abs((width - cut.width) / 2 - cut.left) <= 1 && kotlin.math.abs((height - cut.height) / 2 - cut.top) <= 1)
            // One side stays whole: nothing is thrown away that the format could have kept.
            assertTrue(cut.width >= width - 1 || cut.height >= height - 1)
        }
    }
    @Test fun aScreenOfAnyShapeGivesASensiblePicture() {
        assertEquals(4.0 / 3, PhotoFormat.SCREEN.ratio(1.0), 0.0); assertEquals(PhotoFormat.LONGEST, PhotoFormat.SCREEN.ratio(4.0), 0.0)
        assertEquals(16.0 / 9, PhotoFormat.SCREEN.ratio(Double.NaN), 0.0); assertEquals(2.2, PhotoFormat.SCREEN.ratio(2.2), 0.0)
        assertEquals(PhotoFormat.entries.toSet(), generateSequence(PhotoFormat.CLASSIC) { it.next }.take(4).toSet())
    }
    @Test fun theShareSaysHowManyPixelsAreLeft() {
        assertEquals(1.0, PhotoCut.share(4080, 3060, 4.0 / 3), 0.0); assertEquals(0.75, PhotoCut.share(4080, 3060, 1.0), 0.001); assertEquals(0.75, PhotoCut.share(4080, 3060, 16.0 / 9), 0.001)
    }
    @Test fun onlyARealUltrawideIsOffered() {
        val main = LensView("0", 72.0, 50_000_000); val ultrawide = LensView("2", 112.0, 8_000_000)
        assertEquals("2", LensChoice.wide(main, listOf(main, ultrawide))?.id); assertEquals(0.49f, LensChoice.wide(main, listOf(ultrawide))!!.ratio, 0.01f)
        // A close-up or depth sensor, a second lens with nearly the same view, and a telephoto lens are none.
        assertNull(LensChoice.wide(main, listOf(LensView("3", 110.0, 2_000_000), LensView("4", 80.0, 5_000_000), LensView("5", 25.0, 12_000_000))))
        assertNull(LensChoice.wide(main, listOf(main)))
    }
}
