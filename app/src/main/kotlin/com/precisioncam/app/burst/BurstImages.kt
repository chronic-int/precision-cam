package com.precisioncam.app.burst

import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import com.precisioncam.core.processing.YuvFrame
import java.io.ByteArrayOutputStream

/** Plain copies between Android camera buffers, the engine's planes and encoded or displayed pictures. */
internal object BurstImages {
    /** Honours crop, row stride and pixel stride; the caller closes the image immediately afterwards. */
    fun copy(image: ImageProxy, into: YuvFrame) {
        val crop = image.cropRect
        check(image.format == ImageFormat.YUV_420_888 && image.planes.size == 3)
        val left = crop.left and 1.inv(); val top = crop.top and 1.inv()
        plane(image.planes[0], left, top, into.width, into.height, into.y)
        plane(image.planes[1], left / 2, top / 2, into.width / 2, into.height / 2, into.u)
        plane(image.planes[2], left / 2, top / 2, into.width / 2, into.height / 2, into.v)
    }
    private fun plane(source: ImageProxy.PlaneProxy, left: Int, top: Int, width: Int, height: Int, target: ByteArray) {
        val buffer = source.buffer.duplicate(); val base = buffer.position()
        val line = if (source.pixelStride == 1) null else ByteArray((width - 1) * source.pixelStride + 1)
        for (y in 0 until height) {
            buffer.position(base + (top + y) * source.rowStride + left * source.pixelStride)
            if (line == null) buffer.get(target, y * width, width)
            else { buffer.get(line); for (x in 0 until width) target[y * width + x] = line[x * source.pixelStride] }
        }
    }
    fun jpeg(frame: YuvFrame): ByteArray {
        val nv21 = ByteArray(frame.y.size * 3 / 2); frame.y.copyInto(nv21)
        var at = frame.y.size
        for (index in frame.u.indices) { nv21[at++] = frame.v[index]; nv21[at++] = frame.u[index] }
        val output = ByteArrayOutputStream(frame.y.size / 3)
        check(YuvImage(nv21, ImageFormat.NV21, frame.width, frame.height, null).compressToJpeg(Rect(0, 0, frame.width, frame.height), 95, output))
        return output.toByteArray()
    }
    /** One screen pixel per captured pixel, from the centre: scaling would hide exactly what is being compared. */
    fun centre(frame: YuvFrame, rotation: Int, side: Int = 720): Bitmap {
        val w = minOf(side, frame.width) and 1.inv(); val h = minOf(side, frame.height) and 1.inv()
        val left = (frame.width - w) / 2 and 1.inv(); val top = (frame.height - h) / 2 and 1.inv()
        val pixels = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val luma = frame.y[(top + y) * frame.width + left + x].toInt() and 255
            val at = (top + y) / 2 * (frame.width / 2) + (left + x) / 2
            val u = (frame.u[at].toInt() and 255) - 128; val v = (frame.v[at].toInt() and 255) - 128
            val r = (luma + 1.402f * v).toInt().coerceIn(0, 255); val g = (luma - 0.344f * u - 0.714f * v).toInt().coerceIn(0, 255); val b = (luma + 1.772f * u).toInt().coerceIn(0, 255)
            pixels[y * w + x] = (255 shl 24) or (r shl 16) or (g shl 8) or b
        }
        val bitmap = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        return if (rotation == 0) bitmap else Bitmap.createBitmap(bitmap, 0, 0, w, h, Matrix().apply { postRotate(rotation.toFloat()) }, false)
    }
}
