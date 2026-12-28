package com.precisioncam.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.precisioncam.core.release.ReleaseClock
import com.precisioncam.core.release.ReleaseFile
import com.precisioncam.core.release.ReleaseNumber
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Asks this project's site once a day whether there is a newer version: it reads one small file, sends nothing about the owner
 * or the phone, and the owner can switch it off. Nothing else in the app uses the network, except [UpdateInstall] when the owner asks for the new version.
 */
object UpdateCheck {
    internal const val SITE = "https://chronic-int.github.io/precision-cam/"
    private const val JOB = 45; private const val NOTE = 44; private const val CHANNEL = "updates"
    private const val WANTED = "wanted"; private const val LAST = "last"; private const val NEWEST = "newest"; private const val TOLD = "told"; private const val BYTES = "bytes"; private const val SUM = "sum"
    private const val MOST_BYTES = 4_096
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "update-check").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private val main = Handler(Looper.getMainLooper())
    /** Number of the newer version, or null while there is none. */ var available by mutableStateOf<String?>(null); private set
    /** Its file, if the site describes it well enough to be fetched from here. */ var file by mutableStateOf<ReleaseFile?>(null); private set
    var enabled by mutableStateOf(true); private set
    private fun preferences(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val installed = ReleaseNumber.installed(BuildConfig.VERSION_NAME)
    /** The announcement was touched, and the settings with the card about it should open. */ var opening by mutableStateOf(false)
    /** Builds made while developing never ask. */ val possible get() = installed != null

    fun opened(context: Context) {
        val app = context.applicationContext; val saved = preferences(app); enabled = saved.getBoolean(WANTED, true); show(app)
        if (!possible || !enabled) return
        schedule(app)
        // The camera comes first. Half a minute later nobody is waiting for anything.
        main.removeCallbacksAndMessages(null); main.postDelayed({ worker.execute { ask(app) } }, 30_000)
    }
    fun closed() = main.removeCallbacksAndMessages(null)
    fun choose(context: Context, value: Boolean) {
        val app = context.applicationContext; preferences(app).edit { putBoolean(WANTED, value) }; enabled = value
        if (!value) { closed(); app.getSystemService(JobScheduler::class.java)?.cancel(JOB); app.getSystemService(NotificationManager::class.java)?.cancel(NOTE); available = null; file = null } else opened(app)
    }
    fun page(): Intent = Intent(Intent.ACTION_VIEW, (SITE + "descarregar/").toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Without a condition on the network, which would need one more permission. A day without it only means another try. */
    private fun schedule(context: Context) = runCatching {
        val jobs = context.getSystemService(JobScheduler::class.java) ?: return@runCatching
        if (jobs.allPendingJobs.none { it.id == JOB }) jobs.schedule(JobInfo.Builder(JOB, ComponentName(context, UpdateJob::class.java)).setPeriodic(ReleaseClock.EVERY_MILLIS).build())
    }
    /** Any thread but the main one. */
    internal fun ask(context: Context) {
        val saved = preferences(context); val now = System.currentTimeMillis()
        // The daily job may come a little early, and the app may just have asked.
        if (!possible || !saved.getBoolean(WANTED, true) || !ReleaseClock.due(saved.getLong(LAST, 0), now, ReleaseClock.EVERY_MILLIS * 3 / 4)) return
        val text = runCatching { fetch(SITE + "versao.json") }.getOrNull() ?: return
        saved.edit { putLong(LAST, now) }; offer(context, text)
    }
    internal fun fetch(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000; connection.readTimeout = 10_000; connection.instanceFollowRedirects = false; connection.useCaches = false
            // Android would otherwise name the phone's model here.
            connection.setRequestProperty("User-Agent", "PrecisionCam"); connection.setRequestProperty("Accept", "application/json")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            return connection.inputStream.use(::read)
        } finally { connection.disconnect() }
    }
    private fun read(from: InputStream): String { val into = ByteArray(MOST_BYTES + 1); var size = 0
        while (size < into.size) { val count = from.read(into, size, into.size - size); if (count < 0) break; size += count }
        check(size <= MOST_BYTES) { "Too long for a version" }; return String(into, 0, size, Charsets.UTF_8) }

    /** What the site said. A number is taken from it, and how large the file is and its checksum; every address is made up here. */
    internal fun offer(context: Context, text: String, than: ReleaseNumber? = installed) {
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return; if (json.optInt("minimum_sdk", 1) > Build.VERSION.SDK_INT) return
        val news = ReleaseNumber.of(json.optString("version")) ?: return
        preferences(context).edit { putString(NEWEST, news.toString()); putLong(BYTES, json.optLong("bytes")); putString(SUM, json.optString("sha256")) }; main.post { show(context) }; tell(context, news, than)
    }
    private fun newer(context: Context, than: ReleaseNumber?) = ReleaseNumber.of(preferences(context).getString(NEWEST, null))?.takeIf { than != null && it > than }
    private fun show(context: Context) { val news = if (enabled) newer(context, installed) else null; val saved = preferences(context)
        available = news?.toString(); file = news?.let { ReleaseFile.of(it, saved.getLong(BYTES, 0), saved.getString(SUM, null)) } }

    /** One notification for each version, however often the site is asked. */
    private fun tell(context: Context, news: ReleaseNumber, than: ReleaseNumber?) {
        val saved = preferences(context); if (than == null || news <= than || saved.getString(TOLD, null) == news.toString() || !allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(NOTE, note(context, news)); saved.edit { putString(TOLD, news.toString()) }
    }
    internal fun note(context: Context, news: ReleaseNumber) = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_update).setContentTitle(context.getString(R.string.update_available, news.toString()))
        .setContentText(context.getString(R.string.update_look)).setAutoCancel(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
        .setContentIntent(PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(MainActivity.NEWS, true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
    fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    internal fun run(context: Context, done: () -> Unit) = worker.execute { try { ask(context.applicationContext) } finally { done() } }
}

/** Android calls it about once a day, also while the app is closed. */
class UpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean { UpdateCheck.run(this) { runCatching { jobFinished(params, false) } }; return true }
    /** Tomorrow is soon enough. */
    override fun onStopJob(params: JobParameters): Boolean = false
}
