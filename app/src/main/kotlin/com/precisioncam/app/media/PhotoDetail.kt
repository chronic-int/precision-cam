package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.core.camera.PhotoOrientation
import kotlin.math.ceil
import kotlin.math.floor

/** Every pixel of a photo, but only of the part that somebody is looking at. A photo of many megapixels would not fit in memory as a whole. */
class PhotoDetail(private val context: Context, private val uri: Uri) : AutoCloseable {
    /** One part of the photo as it is seen, in parts of its sides. */
    class Part(val picture: Bitmap, val left: Float, val top: Float, val right: Float, val bottom: Float)
    private var decoder: BitmapRegionDecoder? = null; private var turn = 0; private var mirror = false; private var closed = false
    private fun open(): BitmapRegionDecoder? = decoder ?: runCatching {
        val orientation = context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } ?: 1; val place = placing(orientation); turn = place.first; mirror = place.second
        @Suppress("DEPRECATION") context.contentResolver.openFileDescriptor(uri, "r")?.use { BitmapRegionDecoder.newInstance(it.fileDescriptor, false) }
    }.getOrNull().also { decoder = it }
    /** As fine as [pixels] across the longer side of the part need, or null when the photo cannot be read in parts. */
    @Synchronized fun load(left: Float, top: Float, right: Float, bottom: Float, pixels: Int): Part? { if (closed) return null
        val from = open() ?: return null
        fun back(u: Float, v: Float): Pair<Float, Float> { val x = if (mirror) 1 - u else u
            return when (turn) { 90 -> v to 1 - x; 180 -> 1 - x to 1 - v; 270 -> 1 - v to x; else -> x to v } }
        val a = back(left, top); val b = back(right, bottom); val w = from.width; val h = from.height; var sample = 1
        while (maxOf(kotlin.math.abs(a.first - b.first) * w, kotlin.math.abs(a.second - b.second) * h) / (sample * 2) >= pixels) sample *= 2
        // Cut where whole samples begin, so that the part does not stand beside the rest by a pixel.
        fun low(v: Float) = (floor(v / sample) * sample).toInt()
        fun high(v: Float, most: Int) = (ceil(v / sample) * sample).toInt().coerceAtMost(most)
        val part = Rect(low(minOf(a.first, b.first) * w).coerceIn(0, w - 1), low(minOf(a.second, b.second) * h).coerceIn(0, h - 1), high(maxOf(a.first, b.first) * w, w), high(maxOf(a.second, b.second) * h, h))
        if (part.width() < 2 || part.height() < 2 || part.width().toLong() / sample * (part.height() / sample) > MOST) return null
        val plain = try { from.decodeRegion(part, BitmapFactory.Options().apply { inSampleSize = sample }) } catch (_: RuntimeException) { null } catch (_: OutOfMemoryError) { null } ?: return null
        val picture = if (turn == 0 && !mirror) plain else Bitmap.createBitmap(plain, 0, 0, plain.width, plain.height, Matrix().apply { postRotate(turn.toFloat()); if (mirror) postScale(-1f, 1f) }, true)
        fun seen(x: Float, y: Float): Pair<Float, Float> { val (u, v) = when (turn) { 90 -> 1 - y to x; 180 -> 1 - x to 1 - y; 270 -> y to 1 - x; else -> x to y }
            return (if (mirror) 1 - u else u) to v }
        val p = seen(part.left / w.toFloat(), part.top / h.toFloat()); val q = seen(part.right / w.toFloat(), part.bottom / h.toFloat())
        return Part(picture, minOf(p.first, q.first), minOf(p.second, q.second), maxOf(p.first, q.first), maxOf(p.second, q.second)) }
    @Synchronized override fun close() { closed = true; decoder?.recycle(); decoder = null }
    companion object { private const val MOST = 12_000_000L
        /** How far a file has to be turned clockwise, and whether it is mirrored after that, to be seen the way it was taken. */
        fun placing(orientation: Int): Pair<Int, Boolean> = listOf(0, 90, 180, 270).flatMap { listOf(it to false, it to true) }.firstOrNull { PhotoOrientation.exif(it.first, it.second) == orientation } ?: (0 to false) }
}
