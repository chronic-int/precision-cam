package com.precisioncam.core.video

import kotlin.math.log10
import kotlin.math.max

/** What a level meter shows. Loudness is heard in steps of ratios, so a meter that followed the plain numbers would hardly leave its lower end. */
object SoundLevel {
    /** Quieter than this shows nothing. */ const val QUIET_DECIBELS = -54.0
    private const val FALL = 0.12f
    /** [amplitude] from 0 to 1 becomes a length from 0 to 1. It rises at once and falls slowly from [before], so that a short sound can be seen. */
    fun shown(amplitude: Double, before: Float): Float {
        val now = if (!amplitude.isFinite() || amplitude <= 0.0) 0f else ((20 * log10(amplitude.coerceAtMost(1.0)) - QUIET_DECIBELS) / -QUIET_DECIBELS).coerceIn(0.0, 1.0).toFloat()
        return max(now, before - FALL).coerceIn(0f, 1f)
    }
    /** So loud that the recording itself is close to distorting. */ fun tooLoud(shown: Float) = shown > 0.96f
}
