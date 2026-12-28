package com.precisioncam.app.media

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.precisioncam.app.MainActivity
import com.precisioncam.app.R
import com.precisioncam.app.camera.ThermalMonitor
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.video.VideoFinish

/**
 * Knows whether anything is still being made. While the app is on the screen it only listens; as soon as it leaves the screen
 * with work left, a service keeps the process alive until the last photo and video is done.
 * Android may still end the process. The queues remember where they were, and a scheduled job takes them up again.
 */
object Processing {
    private val main = Handler(Looper.getMainLooper())
    /** Also true in a process that Android started for the scheduled job. */ private var away = true; private var starting = false; private var refused = false; private var held = 0; private var shownAt = 0L; private var due = false
    private var photosDone = 0; private var videosDone = 0; internal var service: ProcessingService? = null
    /** Work without a list of its own: photos that are being joined, and a recording until it is safely stored. Any thread. */
    fun hold(context: Context) { val app = context.applicationContext; main.post { held++; changed(app) } }
    fun release(context: Context) { val app = context.applicationContext; main.post { held--; changed(app) } }
    /** Main thread, like everything below. */
    fun working(context: Context) = held > 0 || PhotoFinishQueue.of(context).left > 0 || VideoFinishQueue.of(context).left > 0
    internal fun finished(context: Context, well: Boolean, video: Boolean) { if (well && away) { if (video) videosDone++ else photosDone++ }; changed(context) }
    fun changed(context: Context) {
        if (!away) return
        if (!working(context)) { main.removeCallbacks(refresh); due = false; service?.end(); announce(context); context.getSystemService(JobScheduler::class.java)?.cancel(RESUME); rest(context); return }
        if (service == null) { if (!refused) start(context); return }
        // A notification that changes more often is only dropped by Android.
        val now = SystemClock.elapsedRealtime(); if (now - shownAt >= 1_000) { shownAt = now; service?.show() } else if (!due) { due = true; main.postDelayed(refresh, 1_000 - (now - shownAt)) }
    }
    private val refresh = Runnable { due = false; shownAt = SystemClock.elapsedRealtime(); service?.show() }
    /** The app is on the screen again and shows everything itself. */
    fun seen(context: Context) { away = false; refused = false; photosDone = 0; videosDone = 0; service?.end(); context.getSystemService(NotificationManager::class.java)?.cancel(READY); context.getSystemService(JobScheduler::class.java)?.cancel(RESUME) }
    fun leaving(context: Context) { away = true; refused = false; if (working(context)) { schedule(context); start(context) } else rest(context) }
    /** Android lets an app start this only while it is seen or has just left; afterwards the scheduled job has to do. */
    private fun start(context: Context) { if (!starting) { starting = true; runCatching { ContextCompat.startForegroundService(context, Intent(context, ProcessingService::class.java)) }.onFailure { starting = false; refused = true } } }
    internal fun started(by: ProcessingService?) { starting = false; service = by }
    internal fun wanted(context: Context) = away && working(context)
    private var asked = 0L; @Volatile private var warmth = ThermalState.UNKNOWN
    /** Any thread. Asked at most every two seconds, because the queues want to know before every frame. */
    @Synchronized fun thermal(context: Context): ThermalState { val now = SystemClock.elapsedRealtime(); if (now - asked > 2_000 || asked == 0L) { asked = now; warmth = ThermalMonitor.now(context.getSystemService(PowerManager::class.java)) }; return warmth }
    fun hot(context: Context) = thermal(context).let { it == ThermalState.SEVERE || it == ThermalState.CRITICAL }
    internal fun schedule(context: Context) {
        // A quarter of an hour later at the earliest: until then the service is at work, or the owner is back.
        runCatching { context.getSystemService(JobScheduler::class.java)?.schedule(JobInfo.Builder(RESUME, ComponentName(context, ResumeJob::class.java)).setMinimumLatency(15 * 60_000L).setOverrideDeadline(3 * 3_600_000L).build()) }
    }
    /** Long videos that wait for the charger are taken up as soon as Android sees one, also when the app is closed. */
    private fun rest(context: Context) { runCatching { val jobs = context.getSystemService(JobScheduler::class.java) ?: return; if (VideoFinishQueue.of(context).state.resting == 0) jobs.cancel(CHARGED)
        else if (jobs.allPendingJobs.none { it.id == CHARGED }) jobs.schedule(JobInfo.Builder(CHARGED, ComponentName(context, ResumeJob::class.java)).setRequiresCharging(true).build()) } }
    internal fun resume(context: Context) { PhotoFinishQueue.of(context).resume(); VideoFinishQueue.of(context).resume() }

    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java).putExtra(MainActivity.LIBRARY, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun channels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return; val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(WORKING_CHANNEL, context.getString(R.string.channel_working), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        manager.createNotificationChannel(NotificationChannel(READY_CHANNEL, context.getString(R.string.channel_ready), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) })
    }
    internal fun notification(context: Context): Notification {
        channels(context); val photos = PhotoFinishQueue.of(context); val videos = VideoFinishQueue.of(context); val film = videos.state
        val title: String; val progress: Float?; var left: Long? = null
        if (photos.state.active != null) { title = context.resources.getQuantityString(R.plurals.working_photos, photos.left, photos.left); progress = photos.state.progress }
        else if (film.active != null) { title = context.getString(when (film.kind) { VideoFinish.TIME_LAPSE -> R.string.video_finishing_lapse; VideoFinish.SLOW_MOTION -> R.string.video_finishing_slow; VideoFinish.PANORAMA -> R.string.video_finishing_panorama; VideoFinish.FILM -> R.string.video_finishing_film; else -> R.string.video_finishing_steady }); progress = film.progress; left = film.millisLeft }
        else { title = context.getString(R.string.working_photo_joined); progress = null }
        val more = photos.left + videos.left - 1
        val text = listOfNotNull(progress?.let { "${(it * 100).toInt()} %" }, left?.let { timeLeft(context, it) }, if (more > 0) context.resources.getQuantityString(R.plurals.working_more, more, more) else null).joinToString(", ")
        return NotificationCompat.Builder(context, WORKING_CHANNEL).setSmallIcon(R.drawable.ic_working).setContentTitle(title).setContentText(text).setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, ((progress ?: 0f) * 100).toInt(), progress == null).setContentIntent(open(context)).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()
    }
    fun timeLeft(context: Context, millis: Long): String = if (millis < 50_000) context.getString(R.string.time_left_short) else ((millis + 30_000) / 60_000).toInt().coerceAtLeast(1).let { context.resources.getQuantityString(R.plurals.time_left_minutes, it, it) }
    /** Only when everything is done, and only to somebody who is not looking at the app. */
    private fun announce(context: Context) {
        val photos = photosDone; val videos = videosDone; photosDone = 0; videosDone = 0
        if (photos + videos == 0 || Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        channels(context); val text = listOfNotNull(if (photos > 0) context.resources.getQuantityString(R.plurals.ready_photos, photos, photos) else null, if (videos > 0) context.resources.getQuantityString(R.plurals.ready_videos, videos, videos) else null).joinToString(", ")
        context.getSystemService(NotificationManager::class.java)?.notify(READY, NotificationCompat.Builder(context, READY_CHANNEL).setSmallIcon(R.drawable.ic_working).setContentTitle(context.getString(R.string.ready_title)).setContentText(text).setAutoCancel(true).setContentIntent(open(context)).build())
    }
    internal const val WORKING = 41; private const val READY = 42; private const val RESUME = 43; private const val CHARGED = 47; private const val WORKING_CHANNEL = "working"; private const val READY_CHANNEL = "ready"
}

/** Holds the process and the processor while the app is out of sight. The work itself belongs to the queues. */
class ProcessingService : Service() {
    private var lock: PowerManager.WakeLock? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always first: Android ends an app that was allowed to start a service like this and then does not show it.
        if (!foreground()) { Processing.started(null); stopSelf(); return START_NOT_STICKY }
        Processing.started(this); if (!Processing.wanted(this)) { end(); return START_NOT_STICKY }
        if (lock == null) lock = runCatching { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "precisioncam:processing").apply { setReferenceCounted(false); acquire(MOST_MILLIS) } }.getOrNull()
        Processing.resume(this); return START_STICKY
    }
    /** From Android 15 on each kind has its own daily allowance, so the second one helps when the first is used up. */
    private fun foreground(): Boolean { val note = Processing.notification(this)
        val kinds = if (Build.VERSION.SDK_INT >= 35) listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else if (Build.VERSION.SDK_INT >= 29) listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else listOf(0)
        return kinds.any { kind -> runCatching { ServiceCompat.startForeground(this, Processing.WORKING, note, kind) }.isSuccess } }
    fun show() { runCatching { getSystemService(NotificationManager::class.java).notify(Processing.WORKING, Processing.notification(this)) } }
    fun end() { if (Processing.service === this) Processing.started(null); ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
    /** Android's daily allowance is used up. What is left goes on when the app is opened, or with the scheduled job. */
    @RequiresApi(35) override fun onTimeout(startId: Int, fgsType: Int) { Processing.schedule(this); end() }
    override fun onDestroy() { if (Processing.service === this) Processing.started(null); runCatching { lock?.release() }; lock = null; super.onDestroy() }
    private companion object { const val MOST_MILLIS = 6 * 3_600_000L }
}

/** Takes the work up again after Android ended the process. */
class ResumeJob : JobService() {
    private val main = Handler(Looper.getMainLooper()); private var params: JobParameters? = null
    private val look = object : Runnable { override fun run() { val now = params ?: return; if (Processing.working(this@ResumeJob)) main.postDelayed(this, 2_000) else { params = null; jobFinished(now, false) } } }
    override fun onStartJob(params: JobParameters): Boolean { if (!Processing.working(this)) return false; this.params = params; Processing.resume(this); main.postDelayed(look, 2_000); return true }
    /** The time is up; Android calls again later, and the queues go on where they are. */
    override fun onStopJob(params: JobParameters): Boolean { this.params = null; main.removeCallbacks(look); return true }
}
