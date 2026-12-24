package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ColorSpace
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.core.camera.PhotoOrientation
import com.precisioncam.core.media.TransferReceipt
import com.precisioncam.core.processing.EnhanceReport
import com.precisioncam.core.processing.PhotoEnhancer
import com.precisioncam.core.processing.PixelRows
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest

/** Decodes a JPEG in bands, so a 200 MP photo needs no more memory than one band. */
internal class JpegRows(private val decoder: BitmapRegionDecoder, bandPixels: Int) : PixelRows, AutoCloseable {
    override val width = decoder.width
    override val height = decoder.height
    private val bandRows = (bandPixels / width).coerceAtLeast(64)
    private val options = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        if (Build.VERSION.SDK_INT >= 26) inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
    }
    private var band: Bitmap? = null
    private var bandTop = 0
    private var reads = 0
    override fun read(top: Int, rows: Int, into: IntArray) {
        val held = band
        if (held == null || top < bandTop || top + rows > bandTop + held.height) {
            held?.recycle(); band = null
            // The first reads only sample the picture; later ones advance steadily and profit from a deep band.
            val count = (if (reads++ < 4) rows else maxOf(rows, bandRows)).coerceAtMost(height - top)
            band = decoder.decodeRegion(Rect(0, top, width, top + count), options) ?: throw IOException("JPEG region decode failed"); bandTop = top
        }
        checkNotNull(band).getPixels(into, 0, width, 0, top - bandTop, width, rows)
    }
    override fun close() { band?.recycle(); band = null; decoder.recycle() }
}

/** Post-processing of a finished photo. The source is only read; the improved picture is always a new one. */
class PhotoImprover(private val context: Context, private val repository: PhotoRepository) {
    data class Improved(val write: PhotoWriteResult, val report: EnhanceReport)

    fun improve(uri: Uri, threads: Int, progress: (Float) -> Unit, cancelled: () -> Boolean): Improved {
        val resolver = context.contentResolver
        val source = resolver.openInputStream(uri)?.use { ExifInterface(it) } ?: throw IOException("Photo unavailable")
        val orientation = source.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        val placed = listOf(0, 90, 180, 270).flatMap { listOf(it to false, it to true) }.firstOrNull { PhotoOrientation.exif(it.first, it.second) == orientation } ?: (0 to false)
        val file = File.createTempFile("improved", ".jpg", context.cacheDir)
        try {
            val report = resolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                @Suppress("DEPRECATION") val decoder = BitmapRegionDecoder.newInstance(descriptor.fileDescriptor, false)
                val runtime = Runtime.getRuntime(); val free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
                // Working planes take 44 bytes per pixel; from Android 8 decoded bands live outside this allowance.
                val strip = (free / 5 * 2 / 44).coerceIn(300_000, 8_000_000).toInt()
                JpegRows(decoder, if (Build.VERSION.SDK_INT >= 26) maxOf(strip, 24_000_000) else strip / 2).use { rows ->
                    PhotoEnhancer(threads, strip).use { engine -> file.outputStream().buffered(256 * 1024).use { engine.enhance(rows, it, progress = progress, cancelled = cancelled) } }
                }
            } ?: throw IOException("Photo unavailable")
            val exif = ExifInterface(file)
            for (tag in COPIED) source.getAttribute(tag)?.let { exif.setAttribute(tag, it) }
            exif.setAttribute(ExifInterface.TAG_COLOR_SPACE, ExifInterface.COLOR_SPACE_S_RGB.toString())
            exif.saveAttributes()
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input -> val buffer = ByteArray(64 * 1024); while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) } }
            val receipt = TransferReceipt(file.length(), digest.digest().joinToString("") { "%02x".format(it) })
            return Improved(repository.saveFile(file, receipt, placed.first, placed.second, TAG), report)
        } finally { file.delete() }
    }
    companion object {
        const val TAG = "improved"
        private val COPIED = listOf(ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_EXPOSURE_PROGRAM, ExifInterface.TAG_METERING_MODE, ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_FLASH)
    }
}
