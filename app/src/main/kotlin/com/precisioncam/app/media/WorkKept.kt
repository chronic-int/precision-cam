package com.precisioncam.app.media

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.precisioncam.core.performance.WorkEnd

/**
 * Several makers end an app soon after it leaves the screen, whatever Android's own rules say. No list of models could keep up with
 * that, so the app looks at how its own last run ended, and tells its owner where to change it only when it happened.
 */
internal object WorkKept {
    private const val STORE = "work-kept"; private const val STOPPED = "times-stopped"; private const val OFTEN = 2
    private var told: WorkEnd? = null; /** Both queues may have been at work. */ private var counted = false
    /** Whether this phone ends the app in the middle of its work. Once can also be its owner's own doing. */ var stopped by mutableStateOf(false); private set
    fun start(context: Context) { stopped = context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getInt(STOPPED, 0) >= OFTEN }

    /** How the last run ended. The queues ask while they read their list, before this run has done anything. */
    @Synchronized fun lastEnd(context: Context): WorkEnd = told ?: (if (Build.VERSION.SDK_INT >= 30) runCatching { read(context) }.getOrDefault(WorkEnd.UNKNOWN) else WorkEnd.UNKNOWN).also { told = it }
    @RequiresApi(30) private fun read(context: Context): WorkEnd {
        val end = context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull() ?: return WorkEnd.UNKNOWN
        return judge(end.reason, end.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND)
    }
    @RequiresApi(30) @VisibleForTesting internal fun judge(reason: Int, onScreen: Boolean): WorkEnd = when (reason) {
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR, ApplicationExitInfo.REASON_INITIALIZATION_FAILURE, ApplicationExitInfo.REASON_EXIT_SELF -> WorkEnd.FAULT
        // On the screen nothing is more important to Android than this app, so there it was the app that took too much.
        ApplicationExitInfo.REASON_LOW_MEMORY, ApplicationExitInfo.REASON_SIGNALED -> if (onScreen) WorkEnd.FAULT else WorkEnd.TAKEN
        ApplicationExitInfo.REASON_UNKNOWN -> WorkEnd.UNKNOWN
        else -> WorkEnd.TAKEN
    }
    /** A queue found work that the last run had begun and not ended. */
    fun interrupted(context: Context) {
        if (lastEnd(context) != WorkEnd.TAKEN || updated(context)) return
        val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE); if (counted) return; counted = true
        val times = store.getInt(STOPPED, 0) + 1; store.edit { putInt(STOPPED, times) }; stopped = times >= OFTEN
    }
    /** Installing a new version ends the app too, and that is nobody's fault. */
    private fun updated(context: Context): Boolean = Build.VERSION.SDK_INT >= 30 && runCatching {
        val end = context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).first()
        kotlin.math.abs(context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime - end.timestamp) < 60_000 }.getOrDefault(false)
    fun understood(context: Context) { context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit { remove(STOPPED) }; stopped = false }
    /** Android's page about this app. Its battery choice is one touch further on every maker's phone. */
    fun open(context: Context) = runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}
