package com.precisioncam.app.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.precisioncam.core.performance.TimeLeft
import com.precisioncam.core.performance.UnfinishedWork
import com.precisioncam.core.processing.BurstDevice
import com.precisioncam.core.processing.BurstPlanner
import com.precisioncam.core.video.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors

/** What the app still has to do with a recording. [viewAngle] is only needed for a panorama. */
data class FinishJob(val source: Uri, val kind: VideoFinish, val choice: SteadyChoice, val viewAngle: Double = 65.0, /** The recording was only the means and goes when the result is safe. */ val removeSource: Boolean = false, val attempts: Int = 0, /** How many finished pictures an earlier attempt left behind. */ val reached: Int = 0, /** Sixty frames a second, calculated where there are fewer. */ val smooth: Boolean = false,
    /** Only for a film made of photos; [source] is then the first of them. */ val photos: List<Chosen> = emptyList(), val title: String = "", /** The owner asked for exactly this and should not wait for the charger. */ val asked: Boolean = false)
data class FinishingState(val active: Uri? = null, val kind: VideoFinish? = null, val progress: Float = 0f, val waiting: Int = 0, /** Counts finished work, so that lists know when to look again. */ val done: Int = 0,
    val result: Uri? = null, val resultKind: VideoFinish? = null, val failed: VideoFinish? = null, /** Long recordings that the owner wants to leave until the phone is being charged. */ val resting: Int = 0, /** Null as long as nobody can tell. */ val millisLeft: Long? = null)

/**
 * Finishes recordings one after the other. The list survives the end of the process and every job keeps what it has made so far, so that
 * interrupted work goes on where it stopped. A new recording always comes first: it needs the same encoder.
 */
class VideoFinishQueue private constructor(context: Context) {
    private val app = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val store = app.getSharedPreferences("video-finishing", Context.MODE_PRIVATE)
    private val jobs = ArrayDeque<FinishJob>()
    private var running = false
    private val finisher by lazy { VideoFinisher(app) }
    var state = FinishingState(); private set
    private var listener: ((FinishingState) -> Unit)? = null
    /** The camera needs the phone for itself. */ @Volatile var busy = false
    init { runCatching { val list = JSONArray(store.getString(JOBS, "[]")); for (i in 0 until list.length()) { val item = list.getJSONObject(i)
        jobs += FinishJob(item.getString("source").toUri(), VideoFinish.valueOf(item.getString("kind")), SteadyChoice.valueOf(item.getString("choice")), item.getDouble("angle"), item.getBoolean("remove"), item.getInt("attempts"), item.optInt("reached"), item.optBoolean("smooth"),
            item.optJSONArray("photos")?.let { all -> List(all.length()) { k -> val one = all.getJSONObject(k); Chosen(one.getString("id"), one.getDouble("x").toFloat(), one.getDouble("y").toFloat()) } }.orEmpty(), item.optString("title"), item.optBoolean("asked")) } }
        jobs.firstOrNull()?.takeIf { it.attempts > 0 }?.let { jobs[0] = it.copy(attempts = UnfinishedWork.attempts(it.attempts, WorkKept.lastEnd(app))); WorkKept.interrupted(app) } }
    init { ContextCompat.registerReceiver(app, object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { if (synchronized(jobs) { jobs.isNotEmpty() }) charged() } },
        IntentFilter(Intent.ACTION_POWER_CONNECTED).apply { addAction(Intent.ACTION_POWER_DISCONNECTED) }, ContextCompat.RECEIVER_NOT_EXPORTED) }
    /** Main thread, like every other public function here. */
    fun listen(listener: ((FinishingState) -> Unit)?) { this.listener = listener; if (listener != null) { show(state.copy(waiting = waiting())); start() } }
    fun resume() = start()
    /** Recordings that are still needed. */ fun sources(): Set<Uri> = synchronized(jobs) { jobs.mapTo(HashSet()) { it.source } }
    /** Work that can go on now. */ val left: Int get() = synchronized(jobs) { jobs.count { !resting(it) } }
    /** The steadied copies of long recordings wait until the phone is being charged. */
    var onlyCharging: Boolean get() = store.getBoolean(CHARGING, false); set(value) { store.edit { putBoolean(CHARGING, value) }; hurried = false; charged() }
    /** Not this time: what waits for the charger is made now. */ fun hurry() { hurried = true; charged() }
    @Volatile private var hurried = false; private val lengths = java.util.concurrent.ConcurrentHashMap<Uri, Long>(); private var looked = 0L; private var power = false
    /** A charger came or went, or the owner decided anew. */ private fun charged() { synchronized(this) { looked = 0 }; show(state.copy(waiting = waiting())); start() }
    @Synchronized private fun charging(): Boolean { val now = SystemClock.elapsedRealtime(); if (looked == 0L || now - looked > 2_000) { looked = now; power = (app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 1) != 0 }; return power }
    /** A length that is not known yet does not hold anything up; [measured] finds it out before the work begins. */
    private fun resting(job: FinishJob) = !job.asked && !hurried && onlyCharging && VideoFinishPolicy.canWait(job.kind, lengths[job.source] ?: 0) && !charging()
    private fun measured(job: FinishJob): FinishJob { if (onlyCharging && job.kind == VideoFinish.STEADY) lengths.getOrPut(job.source) { MediaMetadataRetriever().let { read -> try { read.setDataSource(app, job.source); read.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0 } catch (_: Exception) { 0L } finally { runCatching { read.release() } } } }; return job }
    /** The next work that does not wait for the charger, moved to the front. */
    private fun next(): FinishJob? { while (true) { val job = synchronized(jobs) { jobs.firstOrNull { !resting(it) } } ?: return null; if (resting(measured(job))) continue
        synchronized(jobs) { if (jobs.firstOrNull() !== job && jobs.remove(job)) jobs.addFirst(job) }; return job } }
    fun add(job: FinishJob) {
        if (Build.VERSION.SDK_INT < 29 || synchronized(jobs) { jobs.any { it.source == job.source && it.kind == job.kind && it.photos == job.photos && it.title == job.title } }) return
        synchronized(jobs) { jobs += job; save() }; show(state.copy(waiting = waiting(), failed = null)); start()
    }
    private fun waiting() = synchronized(jobs) { jobs.size - if (state.active != null) 1 else 0 }.coerceAtLeast(0)
    private fun show(next: FinishingState) { state = next.copy(resting = synchronized(jobs) { jobs.count { resting(it) } }); if (synchronized(jobs) { jobs.isEmpty() }) hurried = false; listener?.invoke(state); Processing.changed(app) }
    private fun save() { store.edit { putString(JOBS, JSONArray(jobs.map { JSONObject().put("source", it.source.toString()).put("kind", it.kind.name).put("choice", it.choice.name).put("angle", it.viewAngle).put("remove", it.removeSource).put("attempts", it.attempts).put("reached", it.reached).put("smooth", it.smooth)
        .put("photos", JSONArray(it.photos.map { one -> JSONObject().put("id", one.id).put("x", one.x.toDouble()).put("y", one.y.toDouble()) })).put("title", it.title).put("asked", it.asked) }).toString()) } }
    private fun start() {
        if (running || left == 0) return
        running = true
        worker.execute { Process.setThreadPriority(VideoFinisher.GIVE_WAY); try { work() } finally { main.post { running = false; start() } } }
    }
    private fun hot() = Processing.hot(app)
    private fun work() {
        while (true) {
            while (busy || hot()) Thread.sleep(500)
            val job = next() ?: run { main.post { show(FinishingState(waiting = waiting(), done = state.done, result = state.result)) }; return }
            // Counted before the work, because a codec that takes the process down with it must not do so at every start.
            // Whoever got further than last time may try again.
            val reached = made(job); val tried = job.copy(attempts = if (reached > job.reached) 1 else job.attempts + 1, reached = reached)
            if (tried.attempts > MOST_ATTEMPTS) { synchronized(jobs) { jobs.removeFirst(); save() }; folder(job).deleteRecursively(); main.post { show(FinishingState(waiting = left, done = state.done + 1, result = state.result, failed = job.kind)) }; continue }
            synchronized(jobs) { jobs[0] = tried; save() }; val pace = TimeLeft()
            main.post { show(state.copy(active = job.source, kind = job.kind, progress = 0f, waiting = synchronized(jobs) { jobs.size - 1 }, failed = null)) }
            var shown = 0f; var at = 0L
            val result = runCatching { run(job) { value -> val now = SystemClock.elapsedRealtime(); if (value - shown > 0.01f && now - at > 250) { shown = value; at = now; val rest = pace.next(now, value); main.post { if (state.active == job.source) show(state.copy(progress = value, millisLeft = rest)) } } } }
            val error = result.exceptionOrNull(); val interrupted = error is CancellationException; if (error != null && !interrupted) com.precisioncam.app.feedback.Trail.note("VIDEO_${job.kind}", error)
            val again = interrupted || error != null && tried.attempts < 3
            synchronized(jobs) { if (interrupted) jobs[0] = job.copy(reached = reached) else if (!again) jobs.removeFirst(); save() }; if (!again) folder(job).deleteRecursively()
            main.post { if (!again) Processing.finished(app, error == null, video = true); show(FinishingState(waiting = synchronized(jobs) { jobs.size }, done = state.done + 1, result = result.getOrNull() ?: state.result, resultKind = if (result.isSuccess) job.kind else null, failed = if (error == null || again) null else job.kind)) }
            // An encoder that another app or the camera has just let go of needs a moment.
            if (again && !interrupted) Thread.sleep(3_000)
            if (error != null && error !is Exception && error !is OutOfMemoryError) throw error
        }
    }
    /** What a job has made so far lives here until it is done. */
    private fun folder(job: FinishJob) = File(File(app.filesDir, "unfinished-films"), Integer.toHexString(("${job.source} ${job.kind} ${job.choice} ${job.smooth}" + if (job.photos.isEmpty()) "" else "${job.photos} ${job.title}").hashCode()))
    /** Counts the pictures without opening them. */
    private fun made(job: FinishJob): Int = (File(folder(job), "index").length() / 16).toInt() + if (File(folder(job), "watched").exists()) 1 else 0
    private fun run(job: FinishJob, progress: (Float) -> Unit): Uri {
        // Photos are done in seconds and are looked at first, so a film stands still for them instead of slowing them down.
        val stopped = { while (PhotoFinishQueue.of(app).state.active != null && !busy && !hot()) Thread.sleep(50); busy || hot() || resting(job) }
        if (job.kind == VideoFinish.PANORAMA) return panorama(finisher, job, progress, stopped).also { removeSource(job) }
        if (job.kind == VideoFinish.FILM) return film(job, progress, stopped)
        val repository = VideoRepository(app); val size = app.contentResolver.openFileDescriptor(job.source, "r")?.use { it.statSize } ?: throw IOException("Recording unavailable")
        check(repository.availableBytes() > size * 5 / 2 + VideoAdmissionPolicy.DISK_RESERVE) { "Not enough room" }
        val made = repository.prepareFinished(job.source, job.kind); var published: Uri? = null
        try { finisher.finish(job.source, job.kind, job.choice, made.file, progress, stopped, job.smooth, folder(job))
            published = (repository.publishFinished(made.token).result as? RecordingResult.Published)?.media?.uri?.value?.toUri() ?: throw IOException("Not published")
        } finally { if (published == null) runCatching { repository.discardFinished(made.token) } }
        MediaNotes.of(app).carry(job.source, published); removeSource(job); return published
    }
    /** The film belongs to no single photo, so none of them passes its heart or albums on. */
    private fun film(job: FinishJob, progress: (Float) -> Unit, stopped: () -> Boolean): Uri {
        val repository = VideoRepository(app); check(repository.availableBytes() > 400L * 1024 * 1024 + VideoAdmissionPolicy.DISK_RESERVE) { "Not enough room" }
        val made = repository.prepareFinished(null, job.kind); var published: Uri? = null
        try { FilmMaker(app).make(job.photos, job.title, made.file, folder(job), progress, stopped)
            published = (repository.publishFinished(made.token).result as? RecordingResult.Published)?.media?.uri?.value?.toUri() ?: throw IOException("Not published")
        } finally { if (published == null) runCatching { repository.discardFinished(made.token) } }
        return published
    }
    /** The sweep's strips and the finished picture live in the app's memory, so its size follows what this phone has. */
    private fun panorama(finisher: VideoFinisher, job: FinishJob, progress: (Float) -> Unit, stopped: () -> Boolean): Uri {
        val free = PhoneMemory.room(app)
        val picture = finisher.panorama(job.source, job.viewAngle, (free / 20).coerceIn(2_500_000, 32_000_000), { progress(it * 0.85f) }, stopped) ?: throw IOException("No sweep")
        val photos = PhotoRepository(app); val threads = BurstPlanner.threads(BurstDevice(Runtime.getRuntime().availableProcessors(), 0, 1.0, Processing.thermal(app)))
        return PhotoImprover(app, photos).panorama(picture, threads, { progress(0.85f + it * 0.15f) }, stopped)
    }
    /** Only ever after the result was read back from the gallery. */
    private fun removeSource(job: FinishJob) { if (job.removeSource) runCatching { app.contentResolver.delete(job.source, null, null) } }
    companion object {
        private const val JOBS = "jobs"; private const val CHARGING = "onlyCharging"; private const val MOST_ATTEMPTS = 5
        @android.annotation.SuppressLint("StaticFieldLeak") private var instance: VideoFinishQueue? = null // Holds the application, never an activity.
        fun of(context: Context): VideoFinishQueue = synchronized(this) { instance ?: VideoFinishQueue(context.applicationContext).also { instance = it } }
    }
}
