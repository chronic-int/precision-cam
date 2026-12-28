package com.precisioncam.app.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.precisioncam.core.processing.PdfPage
import com.precisioncam.core.processing.PdfWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Several photographed pages in one PDF, in the order they were given. */
object PageFile {
    /** About 220 dots per inch on A4: small print stays readable and a page takes half a megabyte. */ private const val SIDE = 2_600
    /** From Android 10 on it lies in the phone's Documents; before that it is made for sharing. Call it off the main thread. */
    fun make(context: Context, photos: List<String>): Uri { val name = "Precision Cam ${SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(Date())}.pdf"
        if (Build.VERSION.SDK_INT < 29) { val folder = File(context.cacheDir, "shared").apply { mkdirs() }; val file = File(folder, name); file.outputStream().buffered().use { write(context, photos, it) }; return FileProvider.getUriForFile(context, "${context.packageName}.retained", file) }
        val resolver = context.contentResolver; val row = resolver.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf"); put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/Precision Cam/"); put(MediaStore.MediaColumns.IS_PENDING, 1) }) ?: throw IOException("No place for the file")
        try { (resolver.openOutputStream(row) ?: throw IOException("No place for the file")).buffered().use { write(context, photos, it) }; resolver.update(row, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null); return row
        } catch (error: Exception) { runCatching { resolver.delete(row, null, null) }; throw error } }
    /** One page in memory at a time. */
    private fun write(context: Context, photos: List<String>, out: OutputStream) = PdfWriter(out).use { pdf -> for (id in photos) { val large = PhotoThumbnail.load(context, id.toUri(), 2 * SIDE - 1) ?: throw IOException("Photo unavailable"); val fit = SIDE / maxOf(large.width, large.height).toFloat()
        val page = if (fit < 1) large.scale((large.width * fit).roundToInt(), (large.height * fit).roundToInt()) else large; val bytes = ByteArrayOutputStream().also { check(page.compress(Bitmap.CompressFormat.JPEG, 88, it)) }.toByteArray(); pdf.add(PdfPage(bytes, page.width, page.height)); if (page !== large) large.recycle(); page.recycle() } }
}
