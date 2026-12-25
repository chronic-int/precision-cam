package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState
import org.junit.Assert.*
import org.junit.Test

class VideoStreamPolicyTest {
    private val both = setOf(RateRange(15, 30), RateRange(30, 30), RateRange(60, 60))
    private fun select(wanted: FrameRate = FrameRate.STEADY, advertised: Set<RateRange> = both, steady: Boolean = true, video: Boolean = true, viewfinder: Boolean = false,
        plain: Boolean = false, thermal: ThermalState = ThermalState.NOMINAL) = VideoStreamPolicy.select(1920, 1080, wanted, advertised, steady, video, viewfinder, plain, thermal)
    @Test fun onlyWhatThePhoneAdvertisesIsAsked() {
        assertEquals(VideoStream(RateRange(30, 30), Steadiness.VIDEO, 20_000_000), select())
        assertEquals(Steadiness.VIEWFINDER, select(viewfinder = true).steadiness)
        assertEquals(Steadiness.NONE, select(video = false).steadiness); assertEquals(Steadiness.NONE, select(steady = false, viewfinder = true).steadiness)
        assertEquals(RateRange(60, 60), select(FrameRate.SMOOTH).rate)
        assertNull("No fixed rate: the phone keeps its own", select(advertised = setOf(RateRange(15, 30))).rate)
        assertEquals(RateRange(30, 30), select(FrameRate.SMOOTH, setOf(RateRange(30, 30))).rate)
        assertEquals("A warm phone does not get the heavier rate", RateRange(30, 30), select(FrameRate.SMOOTH, thermal = ThermalState.MODERATE).rate)
        assertEquals(listOf(FrameRate.STEADY), VideoStreamPolicy.rates(setOf(RateRange(15, 30)), ThermalState.NOMINAL))
        assertEquals("60 while there is light for it", RateRange(30, 60), select(FrameRate.SMOOTH, setOf(RateRange(15, 60), RateRange(30, 60), RateRange(30, 30))).rate)
    }
    @Test fun aRefusedSessionOpensWithoutExtras() = assertEquals(VideoStream(null, Steadiness.NONE, 20_000_000), select(FrameRate.SMOOTH, viewfinder = true, plain = true))
    @Test fun dataRateGrowsWithThePictureButLessThanProportionally() {
        val hd = VideoStreamPolicy.bitRate(1280, 720, 30); val full = VideoStreamPolicy.bitRate(1920, 1080, 30); val ultra = VideoStreamPolicy.bitRate(3840, 2160, 30)
        assertTrue(hd in 10_000_000..12_000_000); assertTrue(ultra in 50_000_000..60_000_000); assertTrue(VideoStreamPolicy.bitRate(1920, 1080, 60) in full + 1 until full * 2)
        assertEquals(100_000_000, VideoStreamPolicy.bitRate(7680, 4320, 60)); assertEquals(2_000_000, VideoStreamPolicy.bitRate(176, 144, 15))
    }
}
