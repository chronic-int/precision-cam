package com.precisioncam.app.media

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.core.content.edit
import androidx.core.net.toUri
import com.precisioncam.app.camera.Finish
import com.precisioncam.core.camera.CaptureOutcome
import com.precisioncam.core.performance.UnfinishedWork
import com.precisioncam.core.processing.Backdrop
import com.precisioncam.core.processing.BurstDevice
import com.precisioncam.core.processing.BurstPlanner
import com.precisioncam.core.processing.PhotoLook
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

/** Process-lifetime photo workers; no Activity, surface or camera is retained in this object. */
internal object PhotoWorkers {
    val capture = Executors.newSingleThreadExecutor()
    val media = Executors.newSingleThreadExecutor()
    /** Improvement of stored photos. It may run while the next photo is taken. */
    val improve = Executors.newSingleThreadExecutor()
    val memory = Semaphore(1)
    /** One burst at a time from its first frame until its photo is stored. Ordinary photos stay possible meanwhile. */
    val burst = Semaphore(1)
}

/** One photo that still has to be finished. [keep] leaves its source in the gallery. */
data class PhotoJob(val source: Uri, val finish: Finish, val keep: Boolean, val attempts: Int = 0, /** An earlier version that goes once this one is safe. */ val instead: Uri? = null) {
    fun json(): JSONObject = JSONObject().put("source", source.toString()).put("keep", keep).put("attempts", attempts).put("tag", finish.tag).put("portrait", finish.portrait).put("document", finish.document).put("blur", finish.blur.toDouble()).put("backdrop", finish.backdrop.name)
        .put("look", JSONArray(finish.look.values().map { it.toDouble() })).also { if (finish.enlarged != null) it.put("enlarged", finish.enlarged.toDouble()); if (finish.edit != null) it.put("edit", finish.edit.json()); if (instead != null) it.put("instead", instead.toString()) }
    companion object {
        fun of(item: JSONObject): PhotoJob { val look = item.getJSONArray("look")
            return PhotoJob(item.getString("source").toUri(), Finish(PhotoLook.of(FloatArray(look.length()) { look.getDouble(it).toFloat() }), item.getString("tag"), item.getBoolean("portrait"), item.getBoolean("document"),
                if (item.has("enlarged")) item.getDouble("enlarged").toFloat() else null, item.getDouble("blur").toFloat(), Backdrop.entries.firstOrNull { it.name == item.optString("backdrop") } ?: Backdrop.BLUR, item.optJSONObject("edit")?.let(PhotoEdit::of)), item.getBoolean("keep"), item.getInt("attempts"), item.optString("instead").ifEmpty { null }?.toUri()) }
    }
}
/** How one photo ended. [improved] is null when it failed, [kept] says whether the source is still there. */
class PhotoEnded(val source: Uri, val improved: Uri?, val kept: Boolean, val finish: Finish, val person: Boolean?)
data class PhotoQueueState(val active: Uri? = null, val progress: Float = 0f, val waiting: Int = 0)

/**
 * Improves stored photos one after the other. Neither the camera nor the screen is needed for that, so it goes on when the app is
 * closed, and the list survives the end of the process. Public functions belong to the main thread.
 */
class PhotoFinishQueue private constructor(context: Context) {
    private val app = context.applicationContext; private val main = Handler(Looper.getMainLooper()); private val store = app.getSharedPreferences("photo-finishing", Context.MODE_PRIVATE)
    private val jobs = ArrayDeque<PhotoJob>(); private var running = false; private var listener: ((PhotoQueueState, PhotoEnded?) -> Unit)? = null
    @Volatile var state = PhotoQueueState(); private set
    /** A recording cannot catch up on lost time, so everything waits for it. */ @Volatile var busy = false
    /** Something else in the app needs the pictures of these jobs untouched. */ val sources: Set<Uri> get() = jobs.mapTo(HashSet()) { it.source }
    init { runCatching { val list = JSONArray(store.getString(JOBS, "[]")); for (i in 0 until list.length()) runCatching { jobs += PhotoJob.of(list.getJSONObject(i)) } }
        jobs.firstOrNull()?.takeIf { it.attempts > 0 }?.let { jobs[0] = it.copy(attempts = UnfinishedWork.attempts(it.attempts, WorkKept.lastEnd(app))); WorkKept.interrupted(app) }; state = state.copy(waiting = jobs.size) }
    val left: Int get() = jobs.size
    fun listen(listener: ((PhotoQueueState, PhotoEnded?) -> Unit)?) { this.listener = listener; if (listener != null) { listener(state, null); resume() } }
    fun add(uri: Uri, finish: Finish, keep: Boolean, instead: Uri? = null) { jobs += PhotoJob(uri, finish, keep, instead = instead); save(); show(state.copy(waiting = jobs.size - if (state.active != null) 1 else 0)); resume() }
    private fun save() = store.edit { putString(JOBS, JSONArray(jobs.map { it.json() }).toString()) }
    private fun show(next: PhotoQueueState, ended: PhotoEnded? = null) { state = next; listener?.invoke(next, ended); Processing.changed(app) }
    private val again = Runnable { resume() }
    private fun hot() = Processing.hot(app)
    fun resume() {
        if (running || jobs.isEmpty()) return
        // Photos that are being merged use the same worker, and a phone that has to cool down must not hold them up.
        if (hot()) { main.removeCallbacks(again); main.postDelayed(again, 5_000); return }
        val job = jobs.first()
        // Counted before the work, because a photo that takes the process down with it must not do so at every start.
        if (job.attempts >= MOST_ATTEMPTS) { jobs.removeFirst(); save(); show(PhotoQueueState(waiting = jobs.size), PhotoEnded(job.source, null, true, job.finish, null)); resume(); return }
        jobs[0] = job.copy(attempts = job.attempts + 1); save(); running = true
        PhotoWorkers.improve.execute {
            Process.setThreadPriority(VideoFinisher.GIVE_WAY); main.post { show(PhotoQueueState(job.source, 0f, jobs.size - 1)) }; var shown = 0f
            val result = try {
                val runtime = Runtime.getRuntime(); val threads = BurstPlanner.threads(BurstDevice(runtime.availableProcessors(), 0, 1.0, Processing.thermal(app)))
                Result.success(PhotoImprover(app, PhotoRepository(app)).improve(job.source, threads, job.finish, { value -> if (value - shown > 0.02f || value >= 1f) { shown = value; main.post { if (state.active == job.source) show(state.copy(progress = value)) } } }) { while (busy) Thread.sleep(200); hot() })
            } catch (error: Exception) { Result.failure(error) } catch (error: OutOfMemoryError) { Result.failure(error) }
            Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT); result.exceptionOrNull()?.takeIf { it !is CancellationException }?.let { com.precisioncam.app.feedback.Trail.note("IMPROVE", it) }
            val improved = (result.getOrNull()?.write?.outcome as? CaptureOutcome.Published)?.media?.uri?.value?.toUri(); val paused = result.exceptionOrNull() is CancellationException
            // Only an automatic step may replace its source, only on request, and only after the new photo is in the gallery.
            val replaced = improved != null && !job.keep && runCatching { app.contentResolver.delete(job.source, null, null) == 1 }.getOrDefault(false)
            if (improved != null) MediaNotes.of(app).run { carry(job.source, improved); if (replaced) { val first = pairs()[job.source]; forget(listOf(job.source)); if (first != null) pair(improved, first) } else pair(improved, job.source)
                if (job.finish.edit != null) remember(improved, job.finish.edit)
                // Whoever goes on with an edit wants the new version where the old one was, and not both.
                if (job.instead != null) { carry(job.instead, improved); MediaLibrary(app).remove(job.instead.toString()) } }
            main.post { running = false
                if (paused) { jobs[0] = job; save(); show(PhotoQueueState(waiting = jobs.size)) }
                else { jobs.removeFirst(); save(); Processing.finished(app, improved != null, video = false); show(PhotoQueueState(waiting = jobs.size), PhotoEnded(job.source, improved, !replaced, job.finish, result.getOrNull()?.person)) }
                resume() }
        }
    }
    companion object {
        private const val JOBS = "jobs"; private const val MOST_ATTEMPTS = 3
        @android.annotation.SuppressLint("StaticFieldLeak") private var instance: PhotoFinishQueue? = null // Holds the application, never an activity.
        fun of(context: Context): PhotoFinishQueue = synchronized(this) { instance ?: PhotoFinishQueue(context.applicationContext).also { instance = it } }
    }
}
