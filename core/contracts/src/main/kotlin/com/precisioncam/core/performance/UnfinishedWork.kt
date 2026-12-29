package com.precisioncam.core.performance

/** How the process ended that had work in its hands. */
enum class WorkEnd { /** The work itself may be the reason. */ FAULT, /** The phone wanted the app gone, whatever it was doing. */ TAKEN, /** Older versions of Android do not tell. */ UNKNOWN }

/**
 * Work that brings the app down must not be begun again for ever. But several makers end every app soon after it leaves the screen,
 * and then a photo would be given up although nothing is wrong with it.
 */
object UnfinishedWork {
    fun attempts(counted: Int, end: WorkEnd): Int = if (end == WorkEnd.TAKEN) (counted - 1).coerceAtLeast(0) else counted
}
