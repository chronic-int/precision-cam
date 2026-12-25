package com.precisioncam.app.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.precisioncam.app.BuildConfig
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Puts the sensor's own data into the gallery, beside the photo of the same exposure. */
object NegativeStore {
    @RequiresApi(29) fun publish(context: Context, file: File): Uri {
        val resolver = context.contentResolver; val name = "${if (BuildConfig.EXPERIMENTAL_BUILD) "PCLAB" else "PC"}_${SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date())}.dng"
        val row = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/${BuildConfig.MEDIA_ALBUM}/"); put(MediaStore.Images.Media.IS_PENDING, 1) }) ?: throw IOException("No gallery entry")
        try {
            resolver.openOutputStream(row)?.use { output -> file.inputStream().use { it.copyTo(output, 256 * 1024) } } ?: throw IOException("No gallery file")
            check(resolver.openFileDescriptor(row, "r")?.use { it.statSize } == file.length()) { "Incomplete copy" }
            check(resolver.update(row, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) == 1)
            return row
        } catch (error: Exception) { runCatching { resolver.delete(row, null, null) }; throw error }
    }
}
