package com.precisioncam.app.feedback

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import com.precisioncam.app.BuildConfig
import com.precisioncam.core.camera.ClosedCamera
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What went wrong lately, in a few words that name a place in this app and a kind of error. Nothing leaves the phone by itself: the list is part of
 * a report only when its owner adds the measurements and shares it. Messages of errors are left out, because they may name files.
 */
object Trail {
    private const val MOST = 40
    /** `tools/try_download.py` looks for these words. */ private const val WENT_ON = "Went on after a leftover of a closed camera"
    private var file: File? = null; private val lines = ArrayDeque<String>()
    /** Reads what earlier runs left, and from now on an unexpected end leaves its reason too. */
    @Synchronized fun start(context: Context) {
        if (file != null) return
        file = File(context.applicationContext.filesDir, "trail.txt").also { stored -> runCatching { lines += stored.readLines().takeLast(MOST) } }
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Only Android's thread ends, and its pool starts another one.
            if (ClosedCamera.leftover(error)) { runCatching { note("CAMERA_LEFTOVER", error); Log.w("PrecisionCam", WENT_ON) } }
            else { runCatching { note("CRASH", error) }; before?.uncaughtException(thread, error) }
        }
        if (Build.VERSION.SDK_INT >= 30) runCatching { ends(context) }
    }
    @androidx.annotation.RequiresApi(30) private fun ends(context: Context) {
        val store = context.getSharedPreferences("trail", Context.MODE_PRIVATE); val seen = store.getLong("seen", 0)
        val all = context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 8).filter { it.timestamp > seen }
        all.sortedBy { it.timestamp }.forEach { end -> when (end.reason) {
            ApplicationExitInfo.REASON_ANR -> "NOT_RESPONDING"; ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE_CRASH"; ApplicationExitInfo.REASON_LOW_MEMORY -> "OUT_OF_MEMORY"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "TOO_MUCH_WORK"; ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "START_FAILED"; else -> null
        }?.let { note("END_$it", detail = if (end.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) "on screen" else "in the background") } }
        all.maxOfOrNull { it.timestamp }?.let { store.edit { putLong("seen", it) } }
    }
    @Synchronized fun note(place: String, error: Throwable? = null, detail: String? = null) {
        val cause = generateSequence(error) { it.cause }.take(4).lastOrNull()
        val at = generateSequence(error) { it.cause }.take(4).flatMap { it.stackTrace.asSequence() }.firstOrNull { it.className.startsWith("com.precisioncam") }
        val line = listOf(BuildConfig.VERSION_NAME, place, cause?.let { it.javaClass.simpleName.ifEmpty { "Error" } }.orEmpty(), at?.let { "${it.fileName}:${it.lineNumber}" }.orEmpty(), detail.orEmpty()).joinToString("|") { it.replace('|', ' ').replace('\n', ' ').take(80) }
        // The same thing again only raises its count.
        val last = lines.lastOrNull()?.substringBeforeLast("|x"); val times = if (last == line) lines.removeLast().substringAfterLast("|x").toIntOrNull() ?: 1 else 0
        lines += "$line|x${times + 1}"; while (lines.size > MOST) lines.removeFirst()
        val whole = lines.joinToString("\n"); runCatching { file?.writeText(whole) }
    }
    /** Oldest first, without a time of day. */
    @Synchronized fun report(): JSONArray = JSONArray(lines.map { line -> val part = line.split("|")
        JSONObject().put("version", part.getOrElse(0) { "" }).put("place", part.getOrElse(1) { "" }).put("error", part.getOrElse(2) { "" }).put("at", part.getOrElse(3) { "" }).put("detail", part.getOrElse(4) { "" }).put("times", part.lastOrNull()?.removePrefix("x")?.toIntOrNull() ?: 1) })
    @Synchronized fun forget() { lines.clear(); runCatching { file?.delete() } }
}
