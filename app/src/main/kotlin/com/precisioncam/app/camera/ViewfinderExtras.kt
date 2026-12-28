package com.precisioncam.app.camera

import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Process
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.createBitmap
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.camera.CodeText
import com.precisioncam.core.device.Facing
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.processing.ProAids
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/** What the instruments show now. [marks] lies over the whole stream, whose place inside the viewfinder is [place] in pixels. */
class AidFrame(val bars: FloatArray, val black: Float, val white: Float, val marks: Bitmap?, val place: RectF)

/**
 * The instruments of the Pro modes and the reader of codes. Both look at small copies of the picture on the screen, so that the camera
 * needs no further stream, and both take only the time that is left over. Runs on the main thread except for the reading itself.
 */
internal class ViewfinderExtras(private val handler: Handler, private val view: () -> PreviewView?, private val model: () -> CameraUiState) {
    var aids by mutableStateOf<AidFrame?>(null); private set
    var code by mutableStateOf<CodeText?>(null); private set
    private val worker = Executors.newSingleThreadExecutor { task -> Thread({ Process.setThreadPriority(6); task.run() }, "viewfinder-extras") }
    private var running = false; private var version = 0; private var busy = false; private var step = 0; private var codeAt = 0L; private var seenAt = 0L; private var millis = 0.0; private var codeMillis = 0.0
    // Drawn, waiting to be drawn, and being filled: a picture that is on the screen is never written to.
    private val ring = arrayOfNulls<Bitmap>(3); private var at = 0
    private val tick = Runnable { if (running) { look(); next() } }
    private fun next() { handler.postDelayed(tick, if (instruments(model()).isEmpty()) IDLE else max(EVERY, (millis * 6).toLong())) }
    fun start() { if (running) return; running = true; version++; busy = false; next() }
    fun stop() { running = false; version++; handler.removeCallbacks(tick); aids = null; code = null }
    fun close() { stop(); worker.shutdown() }
    fun dropCode() { code = null; codeAt = SystemClock.elapsedRealtime() + DROPPED }

    private fun reads(now: CameraUiState) = Build.VERSION.SDK_INT >= 24 && now.wishes.codes && now.camera.mode == CameraMode.PHOTO && now.shownMode in READING && now.capabilities?.facing != Facing.FRONT && now.thermal == ThermalState.NOMINAL && !now.captureInFlight && !now.camera.photo.busy
    private fun look() {
        val now = model(); val wanted = instruments(now); if (wanted.isEmpty()) aids = null
        val time = SystemClock.elapsedRealtime(); if (code != null && time - seenAt > KEPT) code = null
        val codes = reads(now) && time - codeAt >= max(CODES, (codeMillis * 12).toLong()); if (!codes && !now.wishes.codes) code = null
        if (busy || wanted.isEmpty() && !codes) return
        val shown = view() ?: return; val texture = (0 until shown.childCount).map(shown::getChildAt).filterIsInstance<TextureView>().firstOrNull()?.takeIf { it.isAvailable && it.width > 8 && it.height > 8 } ?: return
        val long = if (codes) LARGE else if (ProAid.FOCUS in wanted) SHARP else SMALL; val scale = long / max(texture.width, texture.height).toDouble()
        val width = (texture.width * scale).roundToInt().coerceAtLeast(16); val height = (texture.height * scale).roundToInt().coerceAtLeast(16)
        val copy = runCatching { createBitmap(width, height).also(texture::getBitmap) }.getOrNull() ?: return
        val place = RectF(0f, 0f, texture.width.toFloat(), texture.height.toFloat()).also { texture.matrix.mapRect(it); it.offset(texture.left.toFloat(), texture.top.toFloat()) }
        val turn = when (shown.display?.rotation) { Surface.ROTATION_90 -> 270; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 90; else -> 0 }
        val current = version; busy = true; step++; if (codes) codeAt = time
        worker.execute {
            val began = SystemClock.elapsedRealtimeNanos(); val pixels = IntArray(width * height); copy.getPixels(pixels, 0, width, 0, 0, width, height); copy.recycle()
            if (codes) { val found = runCatching { read(pixels, width, height) }.getOrNull(); val took = (SystemClock.elapsedRealtimeNanos() - began) / 1e6
                handler.post { busy = false; codeMillis += (took - codeMillis) * 0.4; if (running && current == version && found != null) { seenAt = SystemClock.elapsedRealtime(); if (codeAt <= seenAt) code = found } } }
            else { val frame = runCatching { frame(pixels, width, height, turn, wanted, place) }.getOrNull(); val took = (SystemClock.elapsedRealtimeNanos() - began) / 1e6
                handler.post { busy = false; millis += (took - millis) * 0.3; if (running && current == version && instruments(model()).isNotEmpty()) aids = frame } }
        }
    }
    private fun frame(copy: IntArray, w: Int, h: Int, turn: Int, wanted: Set<ProAid>, place: RectF): AidFrame {
        val across = turn % 180 != 0; val width = if (across) h else w; val height = if (across) w else h
        // The copy stands as the phone does when it is held upright. The marks have to stand as the screen does.
        val pixels = if (turn == 0) copy else IntArray(copy.size) { val x = it % width; val y = it / width; when (turn) { 180 -> copy[(h - 1 - y) * w + w - 1 - x]; 90 -> copy[(h - 1 - x) * w + y]; else -> copy[x * w + w - 1 - y] } }
        val read = ProAids.read(pixels, width, height, ProAid.HISTOGRAM in wanted, ProAid.BURNT in wanted, ProAid.FOCUS in wanted, step)
        val marks = read.marks?.let { values -> at = (at + 1) % ring.size; (ring[at]?.takeIf { it.width == width && it.height == height } ?: createBitmap(width, height).also { ring[at] = it }).also { it.setPixels(values, 0, width, 0, 0, width, height) } }
        return AidFrame(read.bars, read.black, read.white, marks, place)
    }
    private fun read(pixels: IntArray, width: Int, height: Int): CodeText? = try {
        CodeText.of(QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels))), mapOf(DecodeHintType.TRY_HARDER to true)).text)
    } catch (_: NotFoundException) { null } catch (_: com.google.zxing.ReaderException) { null }

    companion object {
        /** The instruments that this mode shows now. */
        fun instruments(now: CameraUiState): Set<ProAid> = if (now.shownMode == CameraMode.PRO_PHOTO || now.shownMode == CameraMode.PRO_VIDEO) now.wishes.aids else emptySet()
        private val READING = setOf(CameraMode.PHOTO, CameraMode.DOCUMENT, CameraMode.MACRO)
        const val EVERY = 125L; const val IDLE = 350L; const val CODES = 700L; const val KEPT = 3_500L; const val DROPPED = 6_000L; const val SMALL = 256; const val SHARP = 720; const val LARGE = 960
    }
}
