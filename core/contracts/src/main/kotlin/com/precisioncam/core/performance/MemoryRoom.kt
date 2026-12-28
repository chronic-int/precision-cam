package com.precisioncam.core.performance

/**
 * What the app may still use without the phone running out. Android promises an app a heap that a phone with 2 GB often does not have
 * free, and whoever takes it anyway makes Android end other apps, or this one.
 */
object MemoryRoom {
    /** Enough for one ordinary photo. Less is never answered, because Android can always free this much. */ const val LEAST = 48L shl 20
    /** [most], [total] and [free] are the heap's limit, present size and unused part; [available] and [threshold] are the phone's, as Android tells them. */
    fun of(most: Long, total: Long, free: Long, available: Long, threshold: Long): Long {
        val growth = (most - total).coerceAtLeast(0)
        return free.coerceAtLeast(0) + minOf(growth, (available - threshold).coerceAtLeast(LEAST))
    }
}
