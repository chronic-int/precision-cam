package com.precisioncam.app.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ColorSpace
import android.graphics.Rect
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.core.camera.PhotoCut
import com.precisioncam.core.processing.PhotoEnhancer
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** Cuts a stored photo to the format that was chosen for it. The sensor gives 4:3 only, so every other format starts here. */
internal object PhotoCutter {
    private const val QUALITY = 97
    /** Up to this size the phone's own encoder may hold the picture whole, which is much faster. */ private const val WHOLE_PIXELS = 12_800_000L

    /** Null when the photo has the wanted shape already. Its orientation mark is not looked at: a format reads the same both ways. */
    fun of(photo: File, ratio: Double?): PhotoCut? {
        if (ratio == null) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(photo.path, bounds)
        return if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else PhotoCut.of(bounds.outWidth, bounds.outHeight, ratio)
    }
    fun write(photo: File, cut: PhotoCut, into: OutputStream) {
        @Suppress("DEPRECATION") val decoder = BitmapRegionDecoder.newInstance(photo.path, false) ?: throw IOException("JPEG region decode failed")
        // From Android 8 a bitmap lives outside the app's own memory allowance.
        val whole = if (Build.VERSION.SDK_INT >= 26 && cut.width.toLong() * cut.height <= WHOLE_PIXELS) try {
            decoder.decodeRegion(Rect(cut.left, cut.top, cut.left + cut.width, cut.top + cut.height), BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB) })
        } catch (_: OutOfMemoryError) { null } else null
        if (whole != null) try { if (!whole.compress(Bitmap.CompressFormat.JPEG, QUALITY, into)) throw IOException("JPEG encode failed") } finally { whole.recycle(); decoder.recycle() }
        else JpegRows(decoder, 2_000_000, cut) { null }.use { rows -> PhotoEnhancer(Runtime.getRuntime().availableProcessors().coerceIn(1, 4), 1_000_000).use { engine -> val out = into.buffered(256 * 1024); engine.copy(rows, out, QUALITY); out.flush() } }
    }
    /** What the camera said about the exposure belongs to the cut photo too. Its small preview does not: that one shows the whole picture. */
    fun describe(photo: File, cut: File) {
        val from = ExifInterface(photo); val to = ExifInterface(cut)
        for (tag in KEPT) from.getAttribute(tag)?.let { to.setAttribute(tag, it) }
        to.setAttribute(ExifInterface.TAG_COLOR_SPACE, ExifInterface.COLOR_SPACE_S_RGB.toString()); to.saveAttributes()
    }
    /** Facts about the moment and the camera, none about the size of the picture. */
    private val KEPT = PhotoImprover.COPIED + listOf(ExifInterface.TAG_APERTURE_VALUE, ExifInterface.TAG_SHUTTER_SPEED_VALUE, ExifInterface.TAG_DIGITAL_ZOOM_RATIO)
}
