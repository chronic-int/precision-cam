package com.precisioncam.core.camera

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min

/**
 * The way from one zoom to another. The eye judges enlargement by factors, so positions are logarithms here: from 1× to 2× takes the
 * same steps as from 2× to 4×. A chosen ratio is reached in a glide that starts and ends slowly. Fingers are followed closely instead,
 * but a target far away, such as a touch at the other end of the slider, is still travelled to and not jumped to.
 */
class ZoomMotion(private val range: ZoomRange, initial: Double) {
    private var at = ln(initial.coerceIn(range.min, range.max)); private var target = at; private var speed = 0.0
    private var gliding = false; private var from = at; private var push = 0.0; private var length = 0.0; private var spent = 0.0
    private var last: Long? = null
    var moving = false; private set
    val ratio: Double get() = exp(at).coerceIn(range.min, range.max)

    /** [pace] above 1 takes longer: for a recording, or a camera that delivers few pictures. A glide that is interrupted keeps its speed. */
    fun glide(ratio: Double, pace: Double = 1.0) {
        aim(ratio); gliding = true; from = at; push = speed; spent = 0.0; val way = target - at
        length = min(LONGEST, SHORTEST + PER_DOUBLING * abs(way) / ln(2.0)) * pace.coerceIn(0.5, 3.0)
        // More speed than this would carry it past the target.
        if (push * way > 0) length = min(length, 3 * way / push)
    }
    fun follow(ratio: Double) { aim(ratio); gliding = false }
    private fun aim(ratio: Double) { target = ln(ratio.coerceIn(range.min, range.max)); if (!moving) { last = null; speed = 0.0 }; moving = true }
    /** Nothing left to travel: the target is taken at once. */
    fun finish() { at = target; speed = 0.0; moving = false }
    fun place(ratio: Double) { target = ln(ratio.coerceIn(range.min, range.max)); finish() }
    /** The ratio for a picture taken now. A busy phone makes the way longer in time, never the steps larger. */
    fun next(nowNanos: Long): Double {
        if (!moving) return ratio
        val time = (last?.let { nowNanos - it } ?: USUAL_STEP).coerceIn(0, LARGEST_STEP) / 1e9; last = nowNanos; val before = at
        if (time <= 0) return ratio
        if (gliding) {
            spent += time; val s = if (length <= 0) 1.0 else min(1.0, spent / length)
            at = from + (target - from) * s * s * (3 - 2 * s) + push * length * s * (1 - s) * (1 - s)
            if (s >= 1) { finish(); return ratio }
        } else {
            val way = target - at; val step = way * (1 - exp(-time / LAG)); val most = FASTEST * time
            at += step.coerceIn(-most, most); if (abs(target - at) < CLOSE) { finish(); return ratio }
        }
        at = at.coerceIn(ln(range.min), ln(range.max)); speed = (at - before) / time
        return ratio
    }
    private companion object {
        const val SHORTEST = 0.30; const val PER_DOUBLING = 0.14; const val LONGEST = 1.0
        /** Seconds by which the picture trails the fingers. */ const val LAG = 0.035
        /** In logarithms per second: about 15 % for each of thirty pictures. */ const val FASTEST = 4.5
        const val CLOSE = 0.004; const val USUAL_STEP = 33_000_000L; const val LARGEST_STEP = 50_000_000L
    }
}
