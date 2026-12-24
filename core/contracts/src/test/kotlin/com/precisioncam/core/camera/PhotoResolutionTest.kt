package com.precisioncam.core.camera

import com.precisioncam.core.device.SessionGeneration
import org.junit.Assert.*
import org.junit.Test

class PhotoResolutionTest {
    private val generation = SessionGeneration("0", "test", 1)
    private fun d(w: Int, h: Int) = PhotoDimensions(w, h)
    private fun inventory(normal: List<PhotoDimensions>, slow: List<PhotoDimensions>? = null, maximum: List<PhotoDimensions>? = null, sensor: Long? = null) =
        JpegResolutionInventory(generation, normal, slow, maximum, maximum != null, sensor)
    private val usual = listOf(d(4080, 3060), d(4080, 2296), d(1920, 1080))

    @Test fun everySensorModeOfferedByThePhoneBecomesOneChoice() {
        val options = ResolutionCatalog.larger(inventory(usual, listOf(d(8160, 6120), d(8160, 4592)), listOf(d(16320, 12240), d(8160, 6120)), 16320L * 12240))
        assertEquals(listOf(50, 200), options.map { it.megapixels })
        assertEquals(listOf(SensorRoute.STANDARD, SensorRoute.MAXIMUM_SENSOR), options.map { it.route })
        assertNull(ResolutionCatalog.withheldMegapixels(inventory(usual, null, listOf(d(16320, 12240)), 16320L * 12240)))
    }
    @Test fun aPhoneThatWithholdsItsSensorIsReportedNotPretended() {
        val limited = inventory(usual, sensor = 16320L * 12240)
        assertTrue(ResolutionCatalog.larger(limited).isEmpty()); assertEquals(200, ResolutionCatalog.withheldMegapixels(limited))
        assertNull(ResolutionCatalog.withheldMegapixels(inventory(usual))); assertTrue(ResolutionCatalog.larger(null).isEmpty())
        assertTrue("Absurd descriptions are ignored", ResolutionCatalog.larger(inventory(usual + d(60000, 45000))).isEmpty())
    }
}
