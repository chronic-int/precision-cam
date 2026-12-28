package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import java.io.File
import kotlin.math.roundToInt

/** Light copies for messages: large enough for any screen, a tenth of the data, and without the place and the time that the original carries. */
object SharedCopies {
    private const val SIDE = 2048; private const val QUALITY = 84
    /** Call it off the main thread. Copies of earlier days are cleared away; an app that was given one has long read it. */
    fun of(context: Context, photos: List<Uri>): List<Uri> { val folder = File(context.cacheDir, "shared").apply { mkdirs() }; val now = System.currentTimeMillis()
        folder.listFiles()?.filter { now - it.lastModified() > 86_400_000 }?.forEach { it.delete() }
        return photos.mapIndexedNotNull { at, uri -> runCatching { val large = PhotoThumbnail.load(context, uri, 2 * SIDE - 1) ?: return@runCatching null; val fit = SIDE / maxOf(large.width, large.height).toFloat()
            val picture = if (fit < 1) large.scale((large.width * fit).roundToInt(), (large.height * fit).roundToInt()) else large; val file = File(folder, "PrecisionCam_${now}_$at.jpg")
            file.outputStream().use { check(picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) }; FileProvider.getUriForFile(context, "${context.packageName}.retained", file) }.getOrNull() } }
}
