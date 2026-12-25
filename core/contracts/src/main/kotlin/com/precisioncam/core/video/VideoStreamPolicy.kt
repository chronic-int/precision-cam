package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState
import kotlin.math.pow
import kotlin.math.roundToInt

enum class FrameRate(val fps: Int) { STEADY(30), SMOOTH(60) }
/** NONE leaves the picture as it is; VIDEO steadies the recording; VIEWFINDER also steadies what is seen, so both show the same. */
enum class Steadiness { NONE, VIDEO, VIEWFINDER }
/** A frame rate that the phone advertises, as its lowest and highest value. */
data class RateRange(val lower: Int, val upper: Int)
data class VideoStream(val rate: RateRange?, val steadiness: Steadiness, val bitRate: Int)

/** How a video is recorded beyond its size. Everything is asked only of phones that advertise it, and a session that refuses it opens plain. */
object VideoStreamPolicy {
    fun rates(advertised: Set<RateRange>, thermal: ThermalState): List<FrameRate> = FrameRate.entries.filter {
        it == FrameRate.STEADY || pick(advertised, it) != null && thermal in setOf(ThermalState.NOMINAL, ThermalState.LIGHT) }
    /** A fixed rate keeps movement even. The phone would otherwise slow down in the dark in the middle of a video. */
    private fun pick(advertised: Set<RateRange>, wanted: FrameRate) = RateRange(wanted.fps, wanted.fps).takeIf { it in advertised }
        // Some phones reach 60 only as long as there is light for it. The finishing fills what is missing then.
        ?: if (wanted == FrameRate.SMOOTH) advertised.filter { it.upper == wanted.fps }.maxByOrNull { it.lower } else null
    fun select(width: Int, height: Int, wanted: FrameRate, advertised: Set<RateRange>, steady: Boolean, videoSteady: Boolean, viewfinderSteady: Boolean,
        plain: Boolean, thermal: ThermalState): VideoStream {
        val rate = wanted.takeIf { it in rates(advertised, thermal) } ?: FrameRate.STEADY
        return if (plain) VideoStream(null, Steadiness.NONE, bitRate(width, height, FrameRate.STEADY.fps))
        else VideoStream(pick(advertised, rate), if (!steady) Steadiness.NONE else if (viewfinderSteady) Steadiness.VIEWFINDER else if (videoSteady) Steadiness.VIDEO else Steadiness.NONE,
            bitRate(width, height, rate.fps))
    }
    /** 20 Mbit/s for 1080p at 30 frames. Larger and faster pictures repeat themselves more, so they need less than proportionally. */
    fun bitRate(width: Int, height: Int, fps: Int): Int {
        require(width > 0 && height > 0 && fps > 0)
        return (20e6 * (width.toDouble() * height * fps / (1920.0 * 1080 * 30)).pow(0.75)).coerceIn(2e6, 100e6).roundToInt()
    }
}
