package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ColorSpace
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.app.burst.BurstImages
import com.precisioncam.app.camera.Finish
import com.precisioncam.app.camera.SensorMetadata
import com.precisioncam.core.camera.CaptureOutcome
import com.precisioncam.core.camera.PhotoCut
import com.precisioncam.core.camera.PhotoOrientation
import com.precisioncam.core.media.TransferReceipt
import com.precisioncam.core.processing.Backdrop
import com.precisioncam.core.processing.DocumentRows
import com.precisioncam.core.processing.DocumentScan
import com.precisioncam.core.processing.EnhanceReport
import com.precisioncam.core.processing.PersonFinder
import com.precisioncam.core.processing.PhotoEnhancer
import com.precisioncam.core.processing.PhotoLook
import com.precisioncam.core.processing.PixelRows
import com.precisioncam.core.processing.PlanarRows
import com.precisioncam.core.processing.PortraitRows
import com.precisioncam.core.processing.Reduced
import com.precisioncam.core.processing.YuvFrame
import java.io.File
import java.io.IOException

/** Decodes a JPEG in bands, so a 200 MP photo needs no more memory than one band. */
internal class JpegRows(private val decoder: BitmapRegionDecoder, bandPixels: Int, /** Only this part, or all of it. */ private val cut: PhotoCut? = null, private val small: (Int) -> Reduced?) : PixelRows, AutoCloseable {
    override val width = cut?.width ?: decoder.width
    override val height = cut?.height ?: decoder.height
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
            val left = cut?.left ?: 0; val from = (cut?.top ?: 0) + top
            band = decoder.decodeRegion(Rect(left, from, left + width, from + count), options) ?: throw IOException("JPEG region decode failed"); bandTop = top
        }
        checkNotNull(band).getPixels(into, 0, width, 0, top - bandTop, width, rows)
    }
    override fun reduced(side: Int): Reduced = runCatching { small(side) }.getOrNull() ?: super.reduced(side)
    override fun close() { band?.recycle(); band = null; decoder.recycle() }
}

/** Post-processing of a finished photo. The source is only read; the improved picture is always a new one. */
class PhotoImprover(private val context: Context, private val repository: PhotoRepository) {
    /** [person] is null unless a portrait was asked for, and false when nobody was found and the background therefore stayed as it was. */
    data class Improved(val write: PhotoWriteResult, val report: EnhanceReport, val person: Boolean? = null)
    /** Working planes take about 34 bytes per pixel. */
    private fun stripPixels(): Int { val runtime = Runtime.getRuntime(); val free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()); return (free / 5 * 2 / 34).coerceIn(300_000, 8_000_000).toInt() }

    fun improve(uri: Uri, threads: Int, finish: Finish, progress: (Float) -> Unit, cancelled: () -> Boolean): Improved {
        val resolver = context.contentResolver
        val source = resolver.openInputStream(uri)?.use { ExifInterface(it) } ?: throw IOException("Photo unavailable")
        val orientation = source.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        val placed = listOf(0, 90, 180, 270).flatMap { listOf(it to false, it to true) }.firstOrNull { PhotoOrientation.exif(it.first, it.second) == orientation } ?: (0 to false)
        val file = File.createTempFile("improved", ".jpg", context.cacheDir)
        try {
            var person: Boolean? = null
            val report = resolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                @Suppress("DEPRECATION") val decoder = BitmapRegionDecoder.newInstance(descriptor.fileDescriptor, false)
                // From Android 8 decoded bands live outside the app's own memory allowance.
                val strip = stripPixels()
                JpegRows(decoder, if (Build.VERSION.SDK_INT >= 26) maxOf(strip, 24_000_000) else strip / 2) { side -> small(uri, side) }.use { rows ->
                    val page = if (finish.document) document(uri, rows) else null
                    val portrait = page ?: if (finish.portrait) PortraitRows.of(rows, placed.first, finish.blur).also { person = it != null }?.let { if (finish.backdrop == Backdrop.BLUR) it else it.before(finish.backdrop) } else null
                    PhotoEnhancer(threads, if (page != null) strip / 2 else strip).use { engine -> file.outputStream().buffered(256 * 1024).use { engine.enhance(portrait ?: rows, it, look = if (finish.automatic) lit(finish.look, rows.reduced(LOOKING), placed.first) else finish.look, enlarged = finish.enlarged ?: source.getAttributeDouble(ExifInterface.TAG_DIGITAL_ZOOM_RATIO, 0.0).takeIf { ratio -> ratio >= 1 }?.toFloat(), progress = progress, cancelled = cancelled) } }
                }
            } ?: throw IOException("Photo unavailable")
            return Improved(store(file, placed.first, placed.second, finish.tag) { exif -> for (tag in COPIED) source.getAttribute(tag)?.let { exif.setAttribute(tag, it) } }, report, person)
        } finally { file.delete() }
    }
    /** The page alone, seen from above. The photo is read at the largest size whose pixels fit into memory twice. */
    private fun document(uri: Uri, rows: JpegRows): DocumentRows {
        val runtime = Runtime.getRuntime(); val free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()); val corners = DocumentScan.find(rows.reduced(DocumentScan.SIDE))
        var sample = 1; while (rows.width.toLong() / sample * (rows.height / sample) * 4 > minOf(free / 5 * 2, 100_000_000)) sample *= 2
        val width = rows.width / sample; val height = rows.height / sample; val pixels = IntArray(width * height)
        if (sample == 1) { val band = IntArray(width * 64); for (top in 0 until height step 64) { val count = minOf(64, height - top); rows.read(top, count, band); band.copyInto(pixels, top * width, 0, count * width) } }
        else { val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888; if (Build.VERSION.SDK_INT >= 26) inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB) }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("Photo unavailable")
            try { bitmap.getPixels(pixels, 0, width, 0, 0, minOf(width, bitmap.width), minOf(height, bitmap.height)) } finally { bitmap.recycle() } }
        return DocumentRows(pixels, width, height, corners)
    }
    /** Stores a sheet that was drawn here. */
    fun sheet(picture: Bitmap, tag: String): Uri {
        val file = File.createTempFile("sheet", ".jpg", context.cacheDir)
        try { file.outputStream().buffered(256 * 1024).use { check(picture.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
            val write = store(file, 0, false, tag) { it.setAttribute(ExifInterface.TAG_SOFTWARE, "Precision Cam") }
            return (write.outcome as? CaptureOutcome.Published)?.media?.uri?.value?.toUri() ?: throw IOException("Not published")
        } finally { file.delete() }
    }
    /** Stores the picture of a sweep. It stands upright already. */
    fun panorama(picture: PixelRows, threads: Int, progress: (Float) -> Unit, cancelled: () -> Boolean): Uri {
        val file = File.createTempFile("panorama", ".jpg", context.cacheDir)
        try {
            PhotoEnhancer(threads, stripPixels()).use { engine -> file.outputStream().buffered(256 * 1024).use { engine.enhance(picture, it, look = PhotoLook.PANORAMA, progress = progress, cancelled = cancelled) } }
            val write = store(file, 0, false, "panorama") { it.setAttribute(ExifInterface.TAG_SOFTWARE, "Precision Cam") }
            return (write.outcome as? CaptureOutcome.Published)?.media?.uri?.value?.toUri() ?: throw IOException("Not published")
        } finally { file.delete() }
    }
    /** A stored photo as planes for the burst engine. Its orientation mark is not applied, as for frames from the camera. */
    fun frame(file: File): YuvFrame {
        @Suppress("DEPRECATION") val decoder = BitmapRegionDecoder.newInstance(file.path, false)
        return JpegRows(decoder, 2_000_000) { null }.use { YuvFrame.of(it) }
    }
    /** Finishes a merged burst straight from its planes, so nothing is lost to an intermediate file. */
    fun finish(picture: PlanarRows, look: PhotoLook, metadata: SensorMetadata, rotation: Int, mirrored: Boolean, tag: String, threads: Int, enlarged: Float, progress: (Float) -> Unit, cancelled: () -> Boolean): PhotoWriteResult {
        val file = File.createTempFile("merged", ".jpg", context.cacheDir)
        try {
            PhotoEnhancer(threads, stripPixels()).use { engine -> file.outputStream().buffered(256 * 1024).use { engine.enhance(picture, it, look = lit(look, picture.overview().pixels(), rotation), enlarged = enlarged, progress = progress, cancelled = cancelled) } }
            return store(file, rotation, mirrored, tag) { BurstImages.describe(it, metadata) }
        } finally { file.delete() }
    }
    /** Finding a face is an extra. Whatever goes wrong with it must not cost the photo. */
    private fun lit(look: PhotoLook, small: Reduced, turn: Int): PhotoLook = runCatching { PersonFinder().lit(look, small, turn) }.getOrDefault(look)
    private fun store(file: File, rotation: Int, mirrored: Boolean, tag: String, describe: (ExifInterface) -> Unit): PhotoWriteResult {
        val exif = ExifInterface(file); describe(exif)
        exif.setAttribute(ExifInterface.TAG_COLOR_SPACE, ExifInterface.COLOR_SPACE_S_RGB.toString())
        exif.saveAttributes()
        return repository.saveFile(file, TransferReceipt.of(file), rotation, mirrored, tag)
    }
    /** The decoder shrinks while it decodes, which is far faster than reading every row. */
    private fun small(uri: Uri, side: Int): Reduced? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1; while (maxOf(bounds.outWidth, bounds.outHeight) / sample > side) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888; if (Build.VERSION.SDK_INT >= 26) inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB) }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        try { return Reduced(bitmap.width, bitmap.height, IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }) } finally { bitmap.recycle() }
    }
    companion object {
        const val TAG = "improved"
        /** Long side of the picture in which a face is looked for. */ private const val LOOKING = 512
        internal val COPIED = listOf(ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_EXPOSURE_PROGRAM, ExifInterface.TAG_METERING_MODE, ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_FLASH)
    }
}
