package com.precisioncam.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeBandTest {
    @Test fun photoAndVideoNeverLeave() {
        assertEquals(ModeBand.USUAL, ModeBand.with(ModeBand.USUAL, CameraMode.PHOTO, false)); assertEquals(ModeBand.USUAL, ModeBand.with(ModeBand.USUAL, CameraMode.VIDEO, false))
        assertTrue(ModeBand.of(listOf("MACRO", "PHOTO", "PHOTO", "GONE")).let { it == listOf(CameraMode.MACRO, CameraMode.PHOTO, CameraMode.VIDEO) })
        assertEquals("Nothing kept means the usual ones", ModeBand.USUAL, ModeBand.of(emptyList()))
    }
    @Test fun aModeWithoutAPlaceStandsBeforeVideo() {
        assertEquals(listOf(CameraMode.PHOTO, CameraMode.MACRO, CameraMode.VIDEO), ModeBand.shown(listOf(CameraMode.PHOTO, CameraMode.VIDEO), CameraMode.MACRO))
        assertEquals(ModeBand.USUAL, ModeBand.shown(ModeBand.USUAL, CameraMode.NIGHT))
    }
    @Test fun movingStopsAtTheEnds() {
        val band = listOf(CameraMode.NIGHT, CameraMode.PHOTO, CameraMode.VIDEO)
        assertEquals(listOf(CameraMode.PHOTO, CameraMode.NIGHT, CameraMode.VIDEO), ModeBand.moved(band, CameraMode.NIGHT, 1))
        assertEquals(band, ModeBand.moved(band, CameraMode.NIGHT, -1)); assertEquals(band, ModeBand.moved(band, CameraMode.VIDEO, 1)); assertEquals(band, ModeBand.moved(band, CameraMode.MACRO, 1))
    }
}
