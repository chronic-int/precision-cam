package com.precisioncam.core.camera

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class SelfTimer(val seconds: Int) { OFF(0), THREE(3), TEN(10) }

enum class FlashSetting { OFF, AUTO, ON; fun next() = entries[(ordinal + 1) % entries.size] }

/** EXIF orientation that rotates clockwise and then, for selfies, mirrors left to right. Pixels are never re-encoded. */
object PhotoOrientation {
    fun exif(rotationDegrees: Int, mirrored: Boolean = false): Int = when (rotationDegrees) {
        0 -> if (mirrored) 2 else 1
        90 -> if (mirrored) 5 else 6
        180 -> if (mirrored) 4 else 3
        270 -> if (mirrored) 7 else 8
        else -> throw IllegalArgumentException("Unsupported rotation")
    }
}

/** Tilt of the true horizon relative to the nearest device axis, in clockwise screen degrees.
 * Null means that roll is undefined (camera pointing up/down) or there is no usable reading. */
class HorizonLevel {
    private var x = 0f
    private var y = 0f
    private var z = 0f
    private var primed = false

    /** Android gravity/accelerometer axes. The vector, not the angle, is filtered: it has no wrap at 45°/180°. */
    fun update(gx: Float, gy: Float, gz: Float): Float? {
        if (!gx.isFinite() || !gy.isFinite() || !gz.isFinite()) return null
        val weight = if (primed) SMOOTHING else 1f
        x += (gx - x) * weight; y += (gy - y) * weight; z += (gz - z) * weight
        primed = true
        val inPlane = hypot(x, y)
        val total = sqrt(x * x + y * y + z * z)
        if (total < 1f || inPlane / total < MIN_IN_PLANE) return null
        val angle = Math.toDegrees(atan2(x.toDouble(), y.toDouble())).toFloat()
        val tilt = angle - (angle / 90f).roundToInt() * 90f
        return (tilt * 10).roundToInt() / 10f // 0.1° steps avoid redrawing for sensor noise.
    }

    companion object {
        private const val SMOOTHING = 0.2f
        private const val MIN_IN_PLANE = 0.35f // About 20° from pointing straight up or down.
        const val LEVEL_TOLERANCE = 1f
        fun isLevel(tilt: Float) = abs(tilt) <= LEVEL_TOLERANCE
    }
}
