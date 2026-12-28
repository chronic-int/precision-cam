package com.precisioncam.app.media

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/** What can wait until the phone is being charged: looking through new photos for people and scenery, and clearing old recordings away if the owner wants that. */
class RestJob : JobService() {
    private val main = Handler(Looper.getMainLooper()); private var params: JobParameters? = null; private var quiet = 0
    private val look = object : Runnable { override fun run() { val now = params ?: return
        // The reader stops for a moment between photos and while the camera is in use, so one quiet look says nothing.
        quiet = if (LibraryReader.of(this@RestJob).busy) 0 else quiet + 1; if (quiet >= 5) { end(); jobFinished(now, false) } else main.postDelayed(this, 2_000) } }
    override fun onStartJob(params: JobParameters): Boolean { this.params = params; quiet = 0; val app = applicationContext
        worker.execute { runCatching { Tidy.run(app) }; runCatching { MediaLibrary(app).load() }; main.post { if (this.params != null) { LibraryReader.of(app).rest(true); main.postDelayed(look, 2_000) } } }; return true }
    override fun onStopJob(params: JobParameters): Boolean { end(); return true }
    private fun end() { params = null; main.removeCallbacks(look); LibraryReader.of(this).rest(false) }
    companion object {
        private const val JOB = 46; private val worker = Executors.newSingleThreadExecutor()
        fun schedule(context: Context) { runCatching { val jobs = context.getSystemService(JobScheduler::class.java) ?: return
            if (jobs.allPendingJobs.none { it.id == JOB }) jobs.schedule(JobInfo.Builder(JOB, ComponentName(context, RestJob::class.java)).setRequiresCharging(true).setRequiresDeviceIdle(true).setPeriodic(24 * 3_600_000L).build()) } }
    }
}
