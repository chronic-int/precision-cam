package com.precisioncam.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Process
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.camera.view.PreviewView
import androidx.core.graphics.createBitmap
import com.precisioncam.app.media.Moments
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.camera.MomentFile
import com.precisioncam.core.device.Facing
import com.precisioncam.core.performance.ThermalState
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Remembers the last second of the viewfinder, so that a photo can keep what happened around it. It copies the picture that is on the
 * screen anyway, which needs nothing further from the camera, and lets go as soon as the phone has something more important to do.
 * Runs on the main thread except for the packing and the writing.
 */
internal class MomentRing(context: Context, private val handler: Handler, private val view: () -> PreviewView?, private val model: () -> CameraUiState, /** Clockwise, until the picture stands as the next photo does. */ private val turned: () -> Int) {
    private class Shot(val at: Long, val picture: ByteArray)
    private class Take(val id: String, val at: Long, val turn: Int, val flipped: Boolean, val shots: MutableList<Shot>)
    private val moments = Moments(context.applicationContext); private val worker = Executors.newSingleThreadExecutor { task -> Thread({ Process.setThreadPriority(6); task.run() }, "moments") }
    private val last = ArrayDeque<Shot>(); private val takes = ArrayList<Take>(); private var running = false; private var version = 0; private var cost = 0.0
    // Copies that nobody uses at the moment. A new one for every picture would keep the phone busy with throwing them away.
    private val free = ArrayDeque<Bitmap>(); private var out = 0
    private val long = if (Runtime.getRuntime().availableProcessors() >= 8 && Runtime.getRuntime().maxMemory() >= 192L shl 20) LARGE else SMALL
    private val tick = Runnable { if (running) { look(); next() } }
    private fun next() { handler.postDelayed(tick, if (wanted()) max(EVERY, (cost * 10).toLong()) else IDLE) }
    private fun wanted(): Boolean { val now = model(); return now.wishes.moment && now.camera.mode == CameraMode.PHOTO && now.shownMode in MODES &&
        // Until Android 9 no phone says how warm it is. That is no reason to go without.
        (now.thermal == ThermalState.NOMINAL || now.thermal == ThermalState.UNKNOWN) }
    fun start() { if (running) return; running = true; version++; next() }
    /** What was begun is kept as far as it has come. */
    fun stop() { running = false; version++; handler.removeCallbacks(tick); last.clear(); free.clear(); takes.toList().forEach(::finish) }
    fun close() { stop(); worker.shutdown() }

    /** The button was pressed: gives the name under which this moment will be found, or null when there is none. */
    fun press(): String? { if (!running || !wanted() || last.isEmpty()) return null; val now = SystemClock.elapsedRealtime(); val state = model(); val front = state.capabilities?.facing == Facing.FRONT; val turn = turned()
        // The viewfinder of a front camera is a mirror. A photo that stays one was turned the other way round before it was mirrored.
        val take = Take(UUID.randomUUID().toString(), now, if (front && state.mirrorSelfies) (360 - turn) % 360 else turn, front && !state.mirrorSelfies, last.filterTo(ArrayList()) { now - it.at <= BEFORE })
        takes += take; handler.postDelayed({ finish(take) }, AFTER + 120); return take.id }
    private fun finish(take: Take) { if (!takes.remove(take) || take.shots.size < LEAST) return
        val first = take.shots.first().at; val near = take.shots.indices.minBy { abs(take.shots[it].at - take.at) }
        worker.execute { runCatching { moments.keep(take.id, MomentFile(take.turn, take.flipped, near, IntArray(take.shots.size) { (take.shots[it].at - first).toInt() }, take.shots.map { it.picture })) }.onFailure { com.precisioncam.app.feedback.Trail.note("MOMENT", it) } } }
    private fun look() {
        if (!wanted()) { last.clear(); free.clear(); return }
        // The packing has not kept up.
        if (out >= COPIES) return
        val shown = view() ?: return; val texture = (0 until shown.childCount).map(shown::getChildAt).filterIsInstance<TextureView>().firstOrNull()?.takeIf { it.isAvailable && it.width > 8 && it.height > 8 } ?: return
        val scale = long / max(texture.width, texture.height).toDouble(); val width = ((texture.width * scale).roundToInt() and 1.inv()).coerceAtLeast(16); val height = ((texture.height * scale).roundToInt() and 1.inv()).coerceAtLeast(16)
        val began = SystemClock.elapsedRealtimeNanos(); val time = SystemClock.elapsedRealtime()
        val copy = free.removeFirstOrNull()?.takeIf { it.width == width && it.height == height } ?: runCatching { createBitmap(width, height) }.getOrNull() ?: return
        if (runCatching { texture.getBitmap(copy) }.isFailure) return
        cost += ((SystemClock.elapsedRealtimeNanos() - began) / 1e6 - cost) * 0.3; val current = version; out++
        worker.execute { val bytes = runCatching { ByteArrayOutputStream(96 shl 10).also { copy.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray() }.getOrNull()
            handler.post { out--; if (!running || current != version) return@post; if (free.size < COPIES) free += copy; if (bytes == null || bytes.isEmpty() || last.lastOrNull()?.let { it.at >= time } == true) return@post
                val shot = Shot(time, bytes); last += shot; while (last.size > 1 && time - last.first().at > BEFORE + 200) last.removeFirst()
                for (take in takes) if (time <= take.at + AFTER && take.shots.size < MomentFile.MOST) take.shots += shot } }
    }
    companion object {
        private val MODES = setOf(CameraMode.PHOTO, CameraMode.PORTRAIT, CameraMode.MACRO)
        fun turn(rotation: Int) = when (rotation) { Surface.ROTATION_90 -> 270; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 90; else -> 0 }
        private const val EVERY = 90L; private const val IDLE = 500L; private const val BEFORE = 1_100L; private const val AFTER = 800L; private const val LEAST = 4; private const val COPIES = 3; private const val LARGE = 960; private const val SMALL = 640
    }
}
