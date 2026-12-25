package com.precisioncam.core.camera

import com.precisioncam.core.device.SessionGeneration
import org.junit.Assert.*
import org.junit.Test

class PhotoResolutionTest {
    private val generation = SessionGeneration("0", "test", 1)
    private fun d(w: Int, h: Int) = PhotoDimensions(w, h)
    private fun inventory(normal: List<PhotoDimensions>, slow: List<PhotoDimensions>? = null, maximum: List<PhotoDimensions>? = null, sensor: Long? = null, frames: List<PhotoDimensions> = emptyList()) =
        JpegResolutionInventory(generation, normal, slow, maximum, maximum != null, sensor, frames)
    private val usual = listOf(d(4080, 3060), d(4080, 2296), d(1920, 1080))

    @Test fun everySensorModeOfferedByThePhoneBecomesOneChoice() {
        val options = ResolutionCatalog.larger(inventory(usual, listOf(d(8160, 6120), d(8160, 4592)), listOf(d(16320, 12240), d(8160, 6120)), 16320L * 12240))
        assertEquals(listOf(50, 200), options.map { it.megapixels })
        assertEquals(listOf(SensorRoute.STANDARD, SensorRoute.MAXIMUM_SENSOR), options.map { it.route })
        assertNull(ResolutionCatalog.withheldMegapixels(inventory(usual, null, listOf(d(16320, 12240)), 16320L * 12240)))
    }
    @Test fun aPhoneThatWithholdsItsSensorIsReportedNotPretended() {
        val limited = inventory(usual, sensor = 16320L * 12240)
        assertEquals("Only what several photos give", listOf(SensorRoute.MERGED), ResolutionCatalog.larger(limited).map { it.route }); assertEquals(200, ResolutionCatalog.withheldMegapixels(limited))
        assertNull(ResolutionCatalog.withheldMegapixels(inventory(usual))); assertTrue(ResolutionCatalog.larger(null).isEmpty())
        assertTrue("Absurd descriptions are ignored", ResolutionCatalog.larger(inventory(usual + d(60000, 45000))).all { it.megapixels <= 24 })
    }
    /** An 8 MP phone that lists its full size only among the slow sizes used to stop at 5 MP. */
    @Test fun aFullFrameListedOnlyAsSlowIsTheOrdinaryPhoto() {
        val small = inventory(listOf(d(2592, 1944), d(1920, 1080)), slow = listOf(d(3264, 2448)), sensor = 3264L * 2448)
        assertEquals(d(3264, 2448), small.ordinaryRequest(generation)); assertEquals(d(2592, 1944), small.ordinaryRequest(generation, includeSlow = false))
        assertEquals(listOf(18), ResolutionCatalog.larger(small).map { it.megapixels }); assertNull(ResolutionCatalog.withheldMegapixels(small))
        assertEquals("What the session did not deliver stays reachable", listOf(d(3264, 2448) to SensorRoute.STANDARD, d(4896, 3672) to SensorRoute.MERGED), ResolutionCatalog.larger(small, d(2592, 1944)).map { it.size to it.route })
    }
    @Test fun uncompressedFramesReachASizeThatNoJpegListOffers() {
        val option = ResolutionCatalog.larger(inventory(listOf(d(1600, 1200)), sensor = 3264L * 2448, frames = listOf(d(3264, 2448), d(1600, 1200)))).first()
        assertEquals(d(3264, 2448) to SensorRoute.FRAMES, option.size to option.route)
    }
    @Test fun mergingGoesOneAndAHalfTimesBeyondTheFramesWhateverSensorThePhoneStates() {
        val phone = inventory(listOf(d(2592, 1944)), sensor = 3264L * 2448, frames = listOf(d(2592, 1944)))
        val merged = ResolutionCatalog.larger(phone).single()
        assertEquals(SensorRoute.MERGED, merged.route); assertEquals(11, merged.megapixels); assertEquals(d(2592, 1944), merged.source)
        val eight = d(3264, 2448); val computed = ResolutionCatalog.larger(inventory(listOf(eight), sensor = eight.pixels, frames = listOf(eight))).single()
        assertEquals(18, computed.megapixels); assertEquals(SensorRoute.MERGED, computed.route)
        assertEquals("One exposure still has fewer", 8, ResolutionCatalog.withheldMegapixels(phone))
        val fifty = ResolutionCatalog.larger(inventory(usual, sensor = 8160L * 6120, frames = usual)).single()
        assertEquals(24, fifty.megapixels)
    }
    /** Seen on a real phone: 8 MP only as a JPEG, while uncompressed frames stay small. */
    @Test fun finishedPhotosAreMergedWhereFramesAreSmall() {
        val phone = inventory(listOf(d(1600, 1200)), slow = listOf(d(3264, 2448)), frames = listOf(d(1920, 1080), d(1600, 1200)))
        val options = ResolutionCatalog.larger(phone, d(1600, 1200))
        assertEquals(listOf(8, 18), options.map { it.megapixels }); assertTrue(options[1].stills); assertEquals(d(3264, 2448), options[1].source)
        assertFalse("Frames of the same size come first", ResolutionCatalog.larger(inventory(usual, frames = usual)).single().stills)
    }
    @Test fun theMainCameraIsNotASmallAuxiliaryOneListedFirst() {
        assertEquals("0", ResolutionCatalog.mainCamera(listOf("0" to 12_500_000L, "2" to 16_000_000L)))
        assertEquals("2", ResolutionCatalog.mainCamera(listOf("0" to 1_900_000L, "2" to 12_500_000L))); assertNull(ResolutionCatalog.mainCamera(emptyList()))
    }
}
