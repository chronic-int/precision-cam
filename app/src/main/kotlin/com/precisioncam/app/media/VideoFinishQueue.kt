package com.precisioncam.app.media

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.core.content.edit
import androidx.core.net.toUri
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.processing.BurstDevice
import com.precisioncam.core.processing.BurstPlanner
import com.precisioncam.core.video.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors

/** What the app still has to do with a recording. [viewAngle] is only needed for a panorama. */
data class FinishJob(val source: Uri, val kind: VideoFinish, val choice: SteadyChoice, val viewAngle: Double = 65.0, /** The recording was only the means and goes when the result is safe. */ val removeSource: Boolean = false, val attempts: Int = 0, /** Sixty frames a second, calculated where there are fewer. */ val smooth: Boolean = false)
data class FinishingState(val active: Uri? = null, val kind: VideoFinish? = null, val progress: Float = 0f, val waiting: Int = 0, /** Counts finished work, so that lists know when to look again. */ val done: Int = 0,
    val result: Uri? = null, val resultKind: VideoFinish? = null, val failed: VideoFinish? = null)

/**
 * Finishes recordings one after the other. The list survives the end of the process, so that work which Android interrupted
 * goes on at the next start. A new recording always comes first: it needs the same encoder.
 */
class VideoFinishQueue private constructor(context: Context) {
    private val app = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val store = app.getSharedPreferences("video-finishing", Context.MODE_PRIVATE)
    private val jobs = ArrayDeque<FinishJob>()
    private var running = false
    private var state = FinishingState()
    private var listener: ((FinishingState) -> Unit)? = null
    /** The camera needs the phone for itself. */ @Volatile var busy = false
    @Volatile var thermal = ThermalState.UNKNOWN
    init { runCatching { val list = JSONArray(store.getString(JOBS, "[]")); for (i in 0 until list.length()) { val item = list.getJSONObject(i)
        jobs += FinishJob(item.getString("source").toUri(), VideoFinish.valueOf(item.getString("kind")), SteadyChoice.valueOf(item.getString("choice")), item.getDouble("angle"), item.getBoolean("remove"), item.getInt("attempts"), item.optBoolean("smooth")) } } }
    /** Main thread, like every other public function here. */
    fun listen(listener: ((FinishingState) -> Unit)?) { this.listener = listener; if (listener != null) { show(state.copy(waiting = waiting())); start() } }
    fun add(job: FinishJob) {
        if (Build.VERSION.SDK_INT < 29 || synchronized(jobs) { jobs.any { it.source == job.source && it.kind == job.kind } }) return
        synchronized(jobs) { jobs += job; save() }; show(state.copy(waiting = waiting(), failed = null)); start()
    }
    private fun waiting() = synchronized(jobs) { jobs.size - if (state.active != null) 1 else 0 }.coerceAtLeast(0)
    private fun show(next: FinishingState) { state = next; listener?.invoke(next) }
    private fun save() { store.edit { putString(JOBS, JSONArray(jobs.map { JSONObject().put("source", it.source.toString()).put("kind", it.kind.name).put("choice", it.choice.name).put("angle", it.viewAngle).put("remove", it.removeSource).put("attempts", it.attempts).put("smooth", it.smooth) }).toString()) } }
    private fun start() {
        if (running || synchronized(jobs) { jobs.isEmpty() }) return
        running = true
        worker.execute { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); try { work() } finally { main.post { running = false; start() } } }
    }
    private fun hot() = thermal == ThermalState.SEVERE || thermal == ThermalState.CRITICAL
    private fun work() {
        while (true) {
            while (busy || hot()) Thread.sleep(500)
            val job = synchronized(jobs) { jobs.firstOrNull() } ?: return
            // Counted before the work, because a codec that takes the process down with it must not do so at every start.
            val tried = job.copy(attempts = job.attempts + 1); synchronized(jobs) { jobs[0] = tried; save() }
            main.post { show(state.copy(active = job.source, kind = job.kind, progress = 0f, waiting = synchronized(jobs) { jobs.size - 1 }, failed = null)) }
            var shown = 0f; var at = 0L
            val result = runCatching { run(job) { value -> val now = SystemClock.elapsedRealtime(); if (value - shown > 0.01f && now - at > 250) { shown = value; at = now; main.post { if (state.active == job.source) show(state.copy(progress = value)) } } } }
            val error = result.exceptionOrNull(); val interrupted = error is CancellationException
            val again = interrupted || error != null && tried.attempts < 3
            synchronized(jobs) { if (interrupted) jobs[0] = job else if (!again) jobs.removeFirst(); save() }
            main.post { show(FinishingState(waiting = synchronized(jobs) { jobs.size }, done = state.done + 1, result = result.getOrNull() ?: state.result, resultKind = if (result.isSuccess) job.kind else null, failed = if (error == null || again) null else job.kind)) }
            // An encoder that another app or the camera has just let go of needs a moment.
            if (again && !interrupted) Thread.sleep(3_000)
            if (error != null && error !is Exception && error !is OutOfMemoryError) throw error
        }
    }
    private fun run(job: FinishJob, progress: (Float) -> Unit): Uri {
        val finisher = VideoFinisher(app); val stopped = { busy || hot() }
        if (job.kind == VideoFinish.PANORAMA) return panorama(finisher, job, progress, stopped).also { removeSource(job) }
        val repository = VideoRepository(app); val size = app.contentResolver.openFileDescriptor(job.source, "r")?.use { it.statSize } ?: throw IOException("Recording unavailable")
        check(repository.availableBytes() > size * 5 / 2 + VideoAdmissionPolicy.DISK_RESERVE) { "Not enough room" }
        val made = repository.prepareFinished(job.source, job.kind); var published: Uri? = null
        try { finisher.finish(job.source, job.kind, job.choice, made.file, progress, stopped, job.smooth)
            published = (repository.publishFinished(made.token).result as? RecordingResult.Published)?.media?.uri?.value?.toUri() ?: throw IOException("Not published")
        } finally { if (published == null) runCatching { repository.discardFinished(made.token) } }
        removeSource(job); return published
    }
    /** The sweep's strips and the finished picture live in the app's memory, so its size follows what this phone has. */
    private fun panorama(finisher: VideoFinisher, job: FinishJob, progress: (Float) -> Unit, stopped: () -> Boolean): Uri {
        val runtime = Runtime.getRuntime(); val free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
        val picture = finisher.panorama(job.source, job.viewAngle, (free / 20).coerceIn(2_500_000, 32_000_000), { progress(it * 0.85f) }, stopped) ?: throw IOException("No sweep")
        val photos = PhotoRepository(app); val threads = BurstPlanner.threads(BurstDevice(runtime.availableProcessors(), 0, 1.0, thermal))
        return PhotoImprover(app, photos).panorama(picture, threads, { progress(0.85f + it * 0.15f) }, stopped)
    }
    /** Only ever after the result was read back from the gallery. */
    private fun removeSource(job: FinishJob) { if (job.removeSource) runCatching { app.contentResolver.delete(job.source, null, null) } }
    companion object {
        private const val JOBS = "jobs"
        @android.annotation.SuppressLint("StaticFieldLeak") private var instance: VideoFinishQueue? = null // Holds the application, never an activity.
        fun of(context: Context): VideoFinishQueue = synchronized(this) { instance ?: VideoFinishQueue(context.applicationContext).also { instance = it } }
    }
}
