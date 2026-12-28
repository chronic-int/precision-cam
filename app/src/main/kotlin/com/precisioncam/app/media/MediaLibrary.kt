package com.precisioncam.app.media

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import com.precisioncam.app.BuildConfig
import com.precisioncam.core.library.Library
import com.precisioncam.core.library.LibraryItem

/**
 * Every photo and video of this app that is in the phone's gallery. From Android 10 on Android itself is asked, which needs no
 * permission for an app's own files and has no limit; older versions are asked for the album's folder, and the journals add what was exported elsewhere. Call it off the main thread.
 */
class MediaLibrary(context: Context) {
    private val app = context.applicationContext
    fun load(): List<LibraryItem> {
        val notes = MediaNotes.of(app); val liked = notes.liked(); val selfies = notes.selfies(); val sources = notes.pairs() + runCatching { VideoRepository(app).sources() }.getOrDefault(emptyMap())
        val found = (if (Build.VERSION.SDK_INT >= 29) rows(false) + rows(true) else folders()) + if (notes.wholePhone && Reach.granted(app)) runCatching { others(false) + others(true) }.getOrDefault(emptyList()) else emptyList()
        val all = Library.arrange(found.map { item -> val uri = item.id.toUri(); item.copy(source = sources[uri]?.toString(), liked = uri in liked, selfie = uri in selfies) })
        return runCatching { LibraryReader.of(app).tell(all) }.getOrDefault(all)
    }
    /** What other apps have put into the phone's gallery. */
    @Suppress("DEPRECATION") private fun others(video: Boolean): List<LibraryItem> {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI; val folder = "${if (video) "Movies" else "Pictures"}/${BuildConfig.MEDIA_ALBUM}/"; val new = Build.VERSION.SDK_INT >= 29
        val where = if (new) MediaStore.MediaColumns.RELATIVE_PATH else MediaStore.MediaColumns.DATA
        val columns = listOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.Images.ImageColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.SIZE) + if (video) listOf(MediaStore.Video.VideoColumns.DURATION) else emptyList()
        val rows = app.contentResolver.query(base, columns.toTypedArray(), "($where IS NULL OR $where NOT LIKE ?) AND ${MediaStore.MediaColumns.SIZE} > 0", arrayOf(if (new) folder else "%/$folder%"), null) ?: return emptyList()
        return rows.use { row -> buildList { while (row.moveToNext()) { val taken = row.getLong(2); add(LibraryItem(ContentUris.withAppendedId(base, row.getLong(0)).toString(), video, if (taken > 0) taken else row.getLong(3) * 1_000, lengthMillis = if (video) row.getLong(5) else 0, bytes = row.getLong(4), name = row.getString(1).orEmpty(), foreign = true)) } } }.also { all -> if (video) VideoRepository.recognise(app, all.map { it.id }) }
    }
    private fun folders(): List<LibraryItem> {
        val seen = runCatching { folder(false) + folder(true) }.getOrDefault(emptyList()); val ids = seen.mapTo(HashSet()) { it.id }
        VideoRepository.recognise(app, seen.filter { it.video }.map { it.id })
        return seen + (PhotoRepository(app).published().map { LibraryItem(it.uri.toString(), false, it.createdMillis, it.tag) } + VideoRepository(app).published().map { LibraryItem(it.uri.toString(), true, it.createdMillis, finish = it.finish) }).filter { it.id !in ids }
    }
    /** What lies in the album's folder itself. Without the storage permission Android answers with nothing. */
    @Suppress("DEPRECATION") private fun folder(video: Boolean): List<LibraryItem> {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val path = java.io.File(Environment.getExternalStoragePublicDirectory(if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES), BuildConfig.MEDIA_ALBUM).absolutePath
        val columns = listOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA, MediaStore.Images.ImageColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.SIZE) + if (video) listOf(MediaStore.Video.VideoColumns.DURATION) else emptyList()
        val rows = app.contentResolver.query(base, columns.toTypedArray(), "${MediaStore.MediaColumns.DATA} LIKE ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?", arrayOf("$path/%", if (video) "video/mp4" else "image/jpeg"), null) ?: return emptyList()
        return rows.use { row -> buildList { while (row.moveToNext()) { val file = java.io.File(row.getString(1).orEmpty()); if (file.parent != path) continue; val taken = row.getLong(2); val added = row.getLong(3) * 1_000
            add(LibraryItem(ContentUris.withAppendedId(base, row.getLong(0)).toString(), video, if (taken > 0) taken else added, if (video) null else Library.tag(file.name), if (video) Library.finish(file.name) else null, lengthMillis = if (video) row.getLong(5) else 0, bytes = row.getLong(4), name = file.name)) } } }
    }
    @RequiresApi(29) private fun rows(video: Boolean, thrownAway: Boolean = false): List<LibraryItem> {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val columns = listOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.SIZE) + if (video) listOf(MediaStore.MediaColumns.DURATION) else emptyList()
        val which = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?"; val values = arrayOf("${if (video) "Movies" else "Pictures"}/${BuildConfig.MEDIA_ALBUM}/", if (video) "video/mp4" else "image/jpeg")
        val rows = (if (thrownAway && Build.VERSION.SDK_INT >= 30) app.contentResolver.query(base, columns.toTypedArray(), Bundle().apply { putString(ContentResolver.QUERY_ARG_SQL_SELECTION, which); putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, values); putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY) }, null)
            else app.contentResolver.query(base, columns.toTypedArray(), which, values, null)) ?: return emptyList()
        return rows.use { row -> buildList { while (row.moveToNext()) { val name = row.getString(1).orEmpty(); val taken = row.getLong(2); val added = row.getLong(3) * 1_000
            add(LibraryItem(ContentUris.withAppendedId(base, row.getLong(0)).toString(), video, if (taken > 0) taken else added, if (video) null else Library.tag(name), if (video) Library.finish(name) else null, lengthMillis = if (video) row.getLong(5) else 0, bytes = row.getLong(4), name = name)) } } }
    }
    /** What only the owner may take away: photos of other apps, and those that this app made before it was installed anew. Null where Android cannot ask. */
    fun permissionToRemove(ids: List<String>, forever: Boolean = false): android.app.PendingIntent? = if (Build.VERSION.SDK_INT < 30 || ids.isEmpty()) null else runCatching { val uris = ids.map { it.toUri() }; if (forever) MediaStore.createDeleteRequest(app.contentResolver, uris) else MediaStore.createTrashRequest(app.contentResolver, uris, true) }.getOrNull()
    /** True when it is gone from the phone's gallery too. */
    fun delete(id: String): Boolean { val uri = id.toUri(); val gone = runCatching { app.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false); if (gone) { MediaNotes.of(app).forget(listOf(uri)); LibraryReader.of(app).forget(listOf(uri)) }; return gone }
    /** From Android 11 on the phone keeps what was deleted for 30 days, and gives it back when asked. */
    val keepsDeleted get() = Build.VERSION.SDK_INT >= 30
    fun trash(id: String, away: Boolean): Boolean = keepsDeleted && runCatching { app.contentResolver.update(id.toUri(), ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, if (away) 1 else 0) }, null, null) > 0 }.getOrDefault(false)
    /** Away from the gallery the gentlest way this phone has. */
    fun remove(id: String): Boolean = if (keepsDeleted) trash(id, true) else delete(id)
    /** What was deleted and can still come back, newest first. */
    fun trashed(): List<LibraryItem> = if (keepsDeleted) runCatching { rows(false, true) + rows(true, true) }.getOrDefault(emptyList()).sortedByDescending { it.millis } else emptyList()
}

/** Android's permission to see photos that this app did not make, and its own ones from before it was installed anew. The gallery works without it. */
object Reach {
    private val images = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    val asked: Array<String> get() = when { Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT == 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO); Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE); else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE) }
    private fun has(context: Context, name: String) = ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
    /** Also true when the owner has only picked some photos for the app. */
    fun granted(context: Context) = has(context, images) || Build.VERSION.SDK_INT >= 34 && has(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
}
