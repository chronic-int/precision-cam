package com.precisioncam.app.camera

import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Process
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.camera.view.PreviewView
import androidx.core.graphics.createBitmap
import com.precisioncam.core.camera.SceneMeter
import com.precisioncam.core.camera.SceneReading
import com.precisioncam.core.camera.SceneSpeed
import com.precisioncam.core.camera.SpeedMeter
import com.precisioncam.core.camera.ViewfinderBalance
import com.precisioncam.core.processing.PersonFinder
import com.precisioncam.core.processing.PersonMap
import com.precisioncam.core.processing.Reduced
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * Looks at the viewfinder about three times a second and says how bright and how crisp it is and whether a face is in it. It reads the
 * picture that is on the screen anyway, so the camera needs no further stream, which many phones could not give while they record.
 * A slow phone is asked less often. Runs on the main thread except for the judging.
 */
internal class ViewfinderWatch(private val handler: Handler, private val view: () -> PreviewView?, private val wanted: () -> Boolean, private val gentle: () -> Boolean,
    /** Whether speed matters now, and whether the screen should show the light of the finished photo. */ private val quick: () -> Boolean, private val evened: () -> Boolean,
    private val moved: (SceneSpeed?, Int) -> Unit, private val seen: (SceneReading, FloatArray?) -> Unit) {
    private val worker = Executors.newSingleThreadExecutor { task -> Thread({
        // Below the camera and the screen, but not in the background group, which some phones leave almost without processor time.
        Process.setThreadPriority(QUIET); task.run() }, "viewfinder-watch") }
    private var bitmap: Bitmap? = null
    private var second: Bitmap? = null
    private val balance = ViewfinderBalance()
    private val light = if (Build.VERSION.SDK_INT >= 33) runCatching { ViewfinderLight() }.getOrNull() else null /* Only a nicer viewfinder: a phone whose graphics refuse it goes without. */
    /** What the light is shown on now. */ private var lit: TextureView? = null
    private var running = false
    private var busy = false
    private var version = 0
    private var copyMillis = 0.0
    // From here on only the worker's.
    private val meter = SceneMeter(SIDE)
    private var finder: PersonFinder? = null
    private var person: PersonMap? = null
    private var lookedAt = 0L
    private var lookMillis = 0L
    private var slowLooks = 0
    private val tick = Runnable { if (running) { look(); next() } }
    private fun next() { handler.postDelayed(tick, max(EVERY_MILLIS, (copyMillis * 25).toLong())) }

    fun start() { if (running) return; running = true; version++; val now = version; worker.execute { if (now == version) { meter.reset(); person = null; lookedAt = 0 } }; next() }
    fun stop() { running = false; version++; handler.removeCallbacks(tick); plain() }
    private fun plain() { if (Build.VERSION.SDK_INT >= 31) lit?.setRenderEffect(null); lit = null; balance.reset() }
    fun close() { stop(); worker.shutdown() }

    private fun look() {
        if (busy || !wanted()) return
        val shown = view() ?: return; val texture = (0 until shown.childCount).map(shown::getChildAt).filterIsInstance<TextureView>().firstOrNull()?.takeIf { it.isAvailable && it.width > 0 && it.height > 0 } ?: return
        if (lit != null && (lit !== texture || !evened())) plain()
        val picture = bitmap ?: createBitmap(SIDE, SIDE).also { bitmap = it }
        val began = SystemClock.elapsedRealtimeNanos()
        runCatching { texture.getBitmap(picture) }.onFailure { return }
        copyMillis += ((SystemClock.elapsedRealtimeNanos() - began) / 1e6 - copyMillis) * 0.3
        // The texture stands upright for the phone's natural position, squeezed into the shape of the stream.
        val turn = when (shown.display?.rotation) { Surface.ROTATION_90 -> 270; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 90; else -> 0 }
        val stream = max(texture.width, texture.height).toDouble() / minOf(texture.width, texture.height); val now = version; busy = true
        if (!quick()) { judged(picture, null, 0.0, turn, stream, texture, now); return }
        // Speed shows in a second picture shortly afterwards. The surface knows when the camera really took each.
        val first = texture.surfaceTexture?.timestamp ?: 0
        handler.postDelayed({
            val later = second ?: createBitmap(SIDE, SIDE).also { second = it }
            val taken = running && now == version && texture.isAvailable && runCatching { texture.getBitmap(later) }.isSuccess
            judged(picture, later.takeIf { taken }, ((texture.surfaceTexture?.timestamp ?: 0) - first) / 1e9, turn, stream, texture, now)
        }, APART_MILLIS)
    }
    private fun judged(picture: Bitmap, later: Bitmap?, seconds: Double, turn: Int, stream: Double, texture: TextureView, now: Int) {
        val even = light != null && turn == 0 && evened()
        worker.execute {
            // Speed comes first and is told at once, because a runner does not wait for a face to be looked for.
            if (later != null) { val a = halved(picture); val speed = runCatching { SpeedMeter.read(a, halved(later), seconds) }.getOrNull(); val level = a.sortedArray()[a.size / 2]; handler.post { if (running && now == version) moved(speed, level) } }
            if (even) { val gains = runCatching { val pixels = IntArray(SIDE * SIDE); picture.getPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE); balance.next(pixels, SIDE) }.getOrNull()
                handler.post { if (Build.VERSION.SDK_INT >= 33 && running && now == version && gains != null && evened() && texture.isAvailable) runCatching { light?.show(texture, gains); lit = texture } } }
            val result = runCatching { judge(picture, turn, if (turn % 180 == 0) stream else 1 / stream) }.getOrNull()
            handler.post { busy = false; if (running && now == version && result != null) seen(result.first, result.second) }
        }
    }
    /** Brightness at half the size, four pixels at a time. */
    private fun halved(picture: Bitmap): IntArray { val pixels = IntArray(SIDE * SIDE); picture.getPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE); val half = SpeedMeter.SIDE
        fun light(at: Int): Int { val p = pixels[at]; return (p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29 }
        return IntArray(half * half) { val at = it / half * 2 * SIDE + it % half * 2; (light(at) + light(at + 1) + light(at + SIDE) + light(at + SIDE + 1)) shr 10 } }
    private fun judge(picture: Bitmap, turn: Int, ratio: Double): Pair<SceneReading, FloatArray?> {
        val pixels = IntArray(SIDE * SIDE); picture.getPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE); val small = Reduced(SIDE, SIDE, pixels)
        val first = meter.read(pixels, null); val now = SystemClock.elapsedRealtime()
        // Finding a person costs a fraction of a second. In between the brightness is read where the person was.
        val rest = max(900L, lookMillis * if (gentle()) 15 else 6); val soon = max(350L, lookMillis * 2)
        if (slowLooks < 3 && (now - lookedAt > rest || first.change > 20 && now - lookedAt > soon)) {
            val found = (finder ?: PersonFinder().also { finder = it }); val began = SystemClock.elapsedRealtime()
            person = found.find(small, turn, ratio = ratio); lookedAt = SystemClock.elapsedRealtime(); lookMillis = lookedAt - began
            // On such a phone the answer would always be about a moment long gone. One slow look may have another reason.
            slowLooks = if (lookMillis > 4_000) slowLooks + 1 else 0; if (slowLooks == 3) person = null
        }
        val known = person; val level = known?.let { finder?.level(small, it, turn) }
        return first.copy(face = level) to known?.takeIf { level != null }?.let { centre(it, turn) }
    }
    /** The middle of the head, as shares of the picture as it lies in the texture. */
    private fun centre(person: PersonMap, turn: Int): FloatArray? {
        var x = 0L; var y = 0L; var n = 0; for (i in person.head.indices) if (person.head[i]) { x += i % person.side; y += i / person.side; n++ }
        if (n == 0) return null; val u = (x.toFloat() / n + 0.5f) / person.side; val v = (y.toFloat() / n + 0.5f) / person.side
        return when (turn) { 90 -> floatArrayOf(v, 1 - u); 180 -> floatArrayOf(1 - u, 1 - v); 270 -> floatArrayOf(1 - v, u); else -> floatArrayOf(u, v) }
    }
    private companion object { const val SIDE = 256; const val EVERY_MILLIS = 330L; const val APART_MILLIS = 45L; const val QUIET = 5 }
}
