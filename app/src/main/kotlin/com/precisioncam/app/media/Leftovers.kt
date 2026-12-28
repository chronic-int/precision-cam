package com.precisioncam.app.media

import android.content.Context
import android.os.Build
import android.os.Process
import android.os.SystemClock
import java.io.File

/**
 * Exposures and half-made pictures wait in the cache while they are worked on. When Android ends the app in the middle of that, nobody
 * comes back for them. Whatever is older than this process belongs to no work any more: the queues start again from the photo or film itself.
 */
object Leftovers {
    private val names = listOf("still", "shade", "sensor", "negative", "burst", "improved", "sheet", "panorama", "merged", "film-")
    /** Before Android 7 the start of the process is unknown, and a day is longer than any work here. */
    private fun started(): Long = System.currentTimeMillis() - if (Build.VERSION.SDK_INT >= 24) SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() else 24 * 3_600_000L
    /** How many were removed. */
    fun clear(context: Context): Int = clear(context.cacheDir, started())
    internal fun clear(directory: File, before: Long): Int = directory.listFiles().orEmpty().count { file ->
        names.any { file.name.startsWith(it) } && file.lastModified() in 1 until before - MARGIN && file.deleteRecursively() }
    /** Some file systems count time in steps of two seconds. */ private const val MARGIN = 5_000L
}
