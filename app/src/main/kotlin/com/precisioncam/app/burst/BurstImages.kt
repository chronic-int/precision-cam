package com.precisioncam.app.burst

import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.app.camera.SensorMetadata
import com.precisioncam.core.processing.YuvFrame
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Plain copies between Android camera buffers, the engine's planes and encoded pictures. */
internal object BurstImages {
    /** Honours crop, row stride and pixel stride; the caller closes the image immediately afterwards. */
    fun copy(image: Image, into: YuvFrame) {
        val crop = image.cropRect
        check(image.format == ImageFormat.YUV_420_888 && image.planes.size == 3)
        val left = crop.left and 1.inv(); val top = crop.top and 1.inv()
        plane(image.planes[0], left, top, into.width, into.height, into.y)
        plane(image.planes[1], left / 2, top / 2, into.width / 2, into.height / 2, into.u)
        plane(image.planes[2], left / 2, top / 2, into.width / 2, into.height / 2, into.v)
    }
    private fun plane(source: Image.Plane, left: Int, top: Int, width: Int, height: Int, target: ByteArray) {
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
    /** Adds the exposure data that the phone's own encoder would have written. */
    fun describe(exif: ExifInterface, metadata: SensorMetadata) {
        exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER); exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(metadata.takenMillis)))
        metadata.exposureNanos?.let { exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, (it / 1e9).toString()) }
        metadata.iso?.let { exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it.toString()) }
        metadata.aperture?.let { exif.setAttribute(ExifInterface.TAG_F_NUMBER, it.toString()) }
        metadata.focalLength?.let { exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "${Math.round(it * 1000)}/1000") }
    }
    fun withMetadata(jpeg: ByteArray, metadata: SensorMetadata, directory: File): ByteArray {
        val file = File.createTempFile("burst", ".jpg", directory)
        try {
            file.writeBytes(jpeg)
            val exif = ExifInterface(file); describe(exif, metadata)
            exif.setAttribute(ExifInterface.TAG_COLOR_SPACE, ExifInterface.COLOR_SPACE_S_RGB.toString())
            exif.saveAttributes()
            return file.readBytes()
        } finally { file.delete() }
    }
}
