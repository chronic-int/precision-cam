package com.precisioncam.app.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import com.precisioncam.app.BuildConfig
import com.precisioncam.core.library.Library
import com.precisioncam.core.library.LibraryItem

/**
 * Every photo and video of this app that is in the phone's gallery. From Android 10 on Android itself is asked, which needs no
 * permission for an app's own files and has no limit; older versions know only what the app's journals still hold. Call it off the main thread.
 */
class MediaLibrary(context: Context) {
    private val app = context.applicationContext
    fun load(): List<LibraryItem> {
        val notes = MediaNotes.of(app); val liked = notes.liked(); val selfies = notes.selfies(); val sources = notes.pairs() + runCatching { VideoRepository(app).sources() }.getOrDefault(emptyMap())
        val found = if (Build.VERSION.SDK_INT >= 29) rows(false) + rows(true) else PhotoRepository(app).published().map { LibraryItem(it.uri.toString(), false, it.createdMillis, it.tag) } + VideoRepository(app).published().map { LibraryItem(it.uri.toString(), true, it.createdMillis, finish = it.finish) }
        return Library.arrange(found.map { item -> val uri = item.id.toUri(); item.copy(source = sources[uri]?.toString(), liked = uri in liked, selfie = uri in selfies) })
    }
    @RequiresApi(29) private fun rows(video: Boolean): List<LibraryItem> {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val columns = listOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_ADDED) + if (video) listOf(MediaStore.MediaColumns.DURATION) else emptyList()
        val rows = app.contentResolver.query(base, columns.toTypedArray(), "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?",
            arrayOf("${if (video) "Movies" else "Pictures"}/${BuildConfig.MEDIA_ALBUM}/", if (video) "video/mp4" else "image/jpeg"), null) ?: return emptyList()
        return rows.use { row -> buildList { while (row.moveToNext()) { val name = row.getString(1).orEmpty(); val taken = row.getLong(2); val added = row.getLong(3) * 1_000
            add(LibraryItem(ContentUris.withAppendedId(base, row.getLong(0)).toString(), video, if (taken > 0) taken else added, if (video) null else Library.tag(name), if (video) Library.finish(name) else null, lengthMillis = if (video) row.getLong(4) else 0)) } } }
    }
    /** True when it is gone from the phone's gallery too. */
    fun delete(id: String): Boolean { val uri = id.toUri(); val gone = runCatching { app.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false); if (gone) MediaNotes.of(app).forget(listOf(uri)); return gone }
}
