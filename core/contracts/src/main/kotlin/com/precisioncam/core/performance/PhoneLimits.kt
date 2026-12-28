package com.precisioncam.core.performance

import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.FrameRate

/** What the test of a phone found out. Null stands for what could not be measured. */
data class PhoneMeasures(/** Pictures per second in the viewfinder. */ val flow: Double?, /** From one photo to the next. */ val betweenMillis: Long?, /** The engine's work on one large photo out of four. */ val engineMillis: Long?, /** The camera itself gives sixty pictures a second. */ val sixty: Boolean)

/** Where a phone should start, by what it has shown that it can do. The owner's own choices always win over this. */
object PhoneLimits {
    private const val FLOWING = 26.0; private const val STRONG_ENGINE = 3_000L; private const val QUICK = 400L
    /** Sixty pictures a second that the camera gives cost the phone twice the work while recording; calculated ones cost it minutes afterwards, so they are never the start. */
    fun rate(of: PhoneMeasures): FrameRate = if (of.sixty && (of.flow ?: 0.0) >= FLOWING && (of.engineMillis ?: Long.MAX_VALUE) <= STRONG_ENGINE) FrameRate.SMOOTH else FrameRate.STEADY
    /** Holding still for several large photos is only asked of everybody where it is over quickly. */
    fun profile(of: PhoneMeasures): PhotoProfile = if ((of.betweenMillis ?: Long.MAX_VALUE) <= QUICK && (of.engineMillis ?: Long.MAX_VALUE) <= STRONG_ENGINE && (of.flow ?: 0.0) >= FLOWING) PhotoProfile.MAXIMUM_QUALITY else PhotoProfile.PRECISION_ADAPTIVE
}
