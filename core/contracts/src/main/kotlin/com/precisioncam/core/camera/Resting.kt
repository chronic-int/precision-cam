package com.precisioncam.core.camera

import kotlin.math.sqrt

/**
 * Tells a phone that lies on something or stands on a tripod from one in a hand, by its acceleration. A hand always trembles a little,
 * even one that tries not to. Belongs to one thread.
 */
class Resting(private val window: Long = 1_200_000_000L) {
    private val times = ArrayDeque<Long>(); private val values = ArrayDeque<FloatArray>()
    /** One reading of the sensor in m/s², gravity included. */
    fun add(nanos: Long, x: Float, y: Float, z: Float) {
        if (times.isNotEmpty() && nanos <= times.last()) return
        times += nanos; values += floatArrayOf(x, y, z)
        while (times.size > 2 && nanos - times[1] >= window) { times.removeFirst(); values.removeFirst() }
    }
    fun reset() { times.clear(); values.clear() }
    /** False as long as too little has been seen. */
    val still: Boolean get() = times.size >= 12 && times.last() - times.first() >= window * 9 / 10 && tremor() < TREMOR
    fun tremor(): Double = if (values.isEmpty()) Double.MAX_VALUE else sqrt((0..2).sumOf { axis -> val mean = values.sumOf { it[axis].toDouble() } / values.size; values.sumOf { (it[axis] - mean) * (it[axis] - mean) } / values.size })
    companion object {
        /** Cheap sensors have about 0.03 of noise by themselves; the steadiest hands stay above 0.07. */ const val TREMOR = 0.05
        /**
         * The exposure for a phone that nothing moves: longer and less sensitive with the same light. Longer than [most] nothing gets,
         * because people in the scene do not stand on a tripod. Null when nothing is gained.
         */
        fun exposure(iso: Int, nanos: Long, isos: IntRange, longest: Long, most: Long = 800_000_000L): Pair<Int, Long>? {
            val time = minOf(iso.toDouble() * nanos / isos.first.coerceAtLeast(1), most.toDouble(), longest.toDouble(), nanos * 6.0).toLong()
            if (time < nanos * 3 / 2) return null
            return (iso.toDouble() * nanos / time).toInt().coerceIn(isos.first, isos.last) to time
        }
    }
}
