package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.PointF
import android.media.FaceDetector
import android.net.Uri
import androidx.core.graphics.scale
import com.precisioncam.core.processing.BestShot
import com.precisioncam.core.processing.PictureMeasure
import java.io.File

/** Looks at stored photos the way [PictureMeasure] and [BestShot] need them: reduced, grey and upright. */
internal object ShotJudge {
    private const val SIDE = 1_600; private const val FACES = 6
    private fun options(width: Int, height: Int) = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565; while (maxOf(width, height) / (inSampleSize.coerceAtLeast(1) * 2) >= SIDE) inSampleSize = inSampleSize.coerceAtLeast(1) * 2 }
    private class Grey(val y: ByteArray, val width: Int, val height: Int)
    private fun grey(bitmap: Bitmap): Grey { val w = bitmap.width; val h = bitmap.height; val y = ByteArray(w * h); val row = IntArray(w)
        for (r in 0 until h) { bitmap.getPixels(row, 0, w, 0, r, w, 1); for (c in 0 until w) { val rgb = row[c]; y[r * w + c] = ((((rgb shr 16) and 255) * 77 + ((rgb shr 8) and 255) * 150 + (rgb and 255) * 29) shr 8).toByte() } }
        return Grey(y, w, h) }
    fun shot(file: File, rotation: Int): BestShot.Shot {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(file.path, bounds)
        val raw = checkNotNull(BitmapFactory.decodeFile(file.path, options(bounds.outWidth, bounds.outHeight)))
        // The detector wants people upright and an even width.
        val turned = if (rotation == 0) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rotation.toFloat()) }, true).also { if (it !== raw) raw.recycle() }
        val even = (if (turned.width % 2 == 0) turned else Bitmap.createBitmap(turned, 0, 0, turned.width - 1, turned.height)).let { if (it.config == Bitmap.Config.RGB_565) it else it.copy(Bitmap.Config.RGB_565, false) }
        val grey = grey(even); val found = arrayOfNulls<FaceDetector.Face>(FACES); val count = runCatching { FaceDetector(even.width, even.height, FACES).findFaces(even, found) }.getOrDefault(0)
        val middle = PointF(); val eyes = found.take(count).filterNotNull().filter { it.confidence() > 0.4f }.map { it.getMidPoint(middle); BestShot.Eyes(middle.x, middle.y, it.eyesDistance()) }.sortedBy { it.x }
        even.recycle(); return BestShot.Shot(PictureMeasure.read(grey.y, grey.width, grey.height).detail, eyes.map { BestShot.openness(grey.y, grey.width, grey.height, it) })
    }
    fun reading(context: Context, uri: Uri): PictureMeasure.Reading {
        val resolver = context.contentResolver; val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }; resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val bitmap = checkNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options(bounds.outWidth, bounds.outHeight)) })
        // Two photos of different sizes are judged at the same one.
        val scale = SIDE.toFloat() / maxOf(bitmap.width, bitmap.height); val same = if (scale >= 1) bitmap else bitmap.scale((bitmap.width * scale).toInt(), (bitmap.height * scale).toInt()); if (same !== bitmap) bitmap.recycle()
        val grey = grey(same); same.recycle(); return PictureMeasure.read(grey.y, grey.width, grey.height)
    }
}
