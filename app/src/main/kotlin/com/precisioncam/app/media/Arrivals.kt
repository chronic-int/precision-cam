package com.precisioncam.app.media

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException

/** Photos that come from elsewhere: another app shares one, or the owner edits one that this app did not make. Only a copy is ever changed. */
class Arrivals(private val context: Context) {
    /** A photo of this app's own album. JPEG files are taken over as they are; anything else is written anew. Call it off the main thread. */
    fun take(from: Uri): Uri { val improver = PhotoImprover(context, PhotoRepository(context)); if (context.contentResolver.getType(from) != "image/jpeg") return again(improver, from)
        val file = File.createTempFile("arrival", ".jpg", context.cacheDir)
        try { (context.contentResolver.openInputStream(from) ?: throw IOException("Photo unavailable")).use { input -> file.outputStream().use { out -> val part = ByteArray(65_536); var all = 0L; while (true) { val n = input.read(part); if (n < 0) break; all += n; if (all > MOST) throw IOException("Too large"); out.write(part, 0, n) } } }
            // Some files only call themselves JPEG, or are damaged at the end.
            return runCatching { improver.arrival(file, TAG) }.getOrElse { again(improver, from) } } finally { file.delete() } }
    private fun again(improver: PhotoImprover, from: Uri): Uri { val picture = PhotoThumbnail.load(context, from, SIDE) ?: throw IOException("Photo unavailable"); try { return improver.sheet(picture, TAG) } finally { picture.recycle() } }
    companion object { const val TAG = "shared"; /** Long side at most of what has to be drawn in memory. */ private const val SIDE = 4_600; private const val MOST = 200L shl 20
        /** Most photos taken over at one time. */ const val AT_ONCE = 20 }
}
