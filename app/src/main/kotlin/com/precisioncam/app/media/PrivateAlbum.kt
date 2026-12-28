package com.precisioncam.app.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.AtomicFile
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import com.precisioncam.app.BuildConfig
import com.precisioncam.core.library.Library
import com.precisioncam.core.library.LibraryItem
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Photos and videos that no other app and no cable can reach: they lie in this app's own memory, which Android keeps apart and
 * deletes together with the app. Nothing leaves the gallery before its copy here has been read back and found to be the same.
 */
@RequiresApi(29) class PrivateAlbum private constructor(private val app: Context) {
    private class Kept(val file: String, val name: String, val video: Boolean, val millis: Long, val length: Long) { fun json(): JSONObject = JSONObject().put("file", file).put("name", name).put("video", video).put("millis", millis).put("length", length) }
    private val folder = File(app.filesDir, "private-album").apply { mkdirs() }; private val index = AtomicFile(File(folder, "index.json")); private val all = ArrayList<Kept>()
    init { val read = runCatching { if (index.baseFile.exists() || File(folder, "index.json.bak").exists()) { val list = JSONArray(String(index.readFully())); for (i in 0 until list.length()) list.getJSONObject(i).let { all += Kept(it.getString("file"), it.getString("name"), it.getBoolean("video"), it.getLong("millis"), it.getLong("length")) } } }.isSuccess
        val known = all.mapTo(HashSet()) { it.file }; val strange = folder.listFiles().orEmpty().filter { it.name !in known && !it.name.startsWith("index.json") }
        // An interrupted move leaves a copy that nobody lists; the gallery still has it. But if the list itself is damaged, every file is worth keeping.
        if (read) strange.forEach { it.delete() } else { all.clear(); strange.forEach { all += Kept(it.name, it.name, it.name.endsWith(".mp4"), it.lastModified(), 0) }; runCatching { save() } } }
    private fun save() { val out = index.startWrite(); try { out.write(JSONArray(all.map { it.json() }).toString().toByteArray()); index.finishWrite(out) } catch (error: Exception) { index.failWrite(out); throw error } }
    @Synchronized fun items(): List<LibraryItem> = all.filter { File(folder, it.file).exists() }.map { LibraryItem(File(folder, it.file).toUri().toString(), it.video, it.millis, if (it.video) null else Library.tag(it.name), if (it.video) Library.finish(it.name) else null, lengthMillis = it.length, bytes = File(folder, it.file).length(), name = it.name) }.sortedByDescending { it.millis }
    val count: Int @Synchronized get() = all.size
    private fun copy(from: InputStream, to: FileOutputStream): String { val hash = MessageDigest.getInstance("SHA-256"); from.use { input -> to.use { out -> val part = ByteArray(128 * 1024); while (true) { val n = input.read(part); if (n < 0) break; hash.update(part, 0, n); out.write(part, 0, n) }; out.flush(); out.fd.sync() } }; return hash.digest().joinToString("") { "%02x".format(it) } }
    private fun digest(from: InputStream): String { val hash = MessageDigest.getInstance("SHA-256"); from.use { val part = ByteArray(128 * 1024); while (true) { val n = it.read(part); if (n < 0) break; hash.update(part, 0, n) } }; return hash.digest().joinToString("") { "%02x".format(it) } }
    /** Copies [items] in. Gives those whose copy is safe; only they may now be taken out of the gallery, and [settle] has to be told what happened. */
    fun bring(items: List<LibraryItem>): Map<String, String> { check(android.os.StatFs(folder.path).availableBytes > items.sumOf { it.bytes } + (100L shl 20)) { "Not enough room" }; val safe = LinkedHashMap<String, String>()
        for (item in items) runCatching { val name = UUID.randomUUID().toString() + if (item.video) ".mp4" else ".jpg"; val file = File(folder, name)
            try { val sum = copy(app.contentResolver.openInputStream(item.id.toUri()) ?: throw IOException("Unavailable"), FileOutputStream(file)); if (file.length() == 0L || digest(file.inputStream()) != sum) throw IOException("Copy differs") } catch (error: Exception) { file.delete(); throw error }
            synchronized(this) { all += Kept(name, item.name, item.video, item.millis, item.lengthMillis); save() }; safe[item.id] = name }
        return safe }
    /** Whatever is still in the gallery is not kept here a second time. */
    @Synchronized fun settle(copies: Map<String, String>, gone: Set<String>) { val undone = copies.filterKeys { it !in gone }.values.toSet(); if (undone.isEmpty()) return; all.removeAll { it.file in undone }; save(); undone.forEach { File(folder, it).delete() } }
    /** Back into the gallery, under its old name and date. */
    fun release(item: LibraryItem): Uri { val file = File(requireNotNull(item.id.toUri().path)); val base = if (item.video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI; val resolver = app.contentResolver
        val row = resolver.insert(base, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, item.name.ifEmpty { file.name }); put(MediaStore.MediaColumns.MIME_TYPE, type(item)); put(MediaStore.MediaColumns.RELATIVE_PATH, "${if (item.video) "Movies" else "Pictures"}/${BuildConfig.MEDIA_ALBUM}/"); put(MediaStore.MediaColumns.DATE_TAKEN, item.millis); put(MediaStore.MediaColumns.IS_PENDING, 1) }) ?: throw IOException("No place in the gallery")
        try { val sum = resolver.openFileDescriptor(row, "w").use { copy(file.inputStream(), FileOutputStream(checkNotNull(it).fileDescriptor)) }; if (digest(checkNotNull(resolver.openInputStream(row))) != sum) throw IOException("Copy differs"); resolver.update(row, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) } catch (error: Exception) { runCatching { resolver.delete(row, null, null) }; throw error }
        if (item.video) VideoRepository.recognise(app, listOf(ContentUris.withAppendedId(base, ContentUris.parseId(row)).toString())); erase(item); return row }
    private fun type(item: LibraryItem) = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(item.name.substringAfterLast('.', "").lowercase()) ?: if (item.video) "video/mp4" else "image/jpeg"
    @Synchronized fun erase(item: LibraryItem) { val name = File(requireNotNull(item.id.toUri().path)).name; if (all.removeAll { it.file == name }) save(); File(folder, name).delete() }
    companion object { @android.annotation.SuppressLint("StaticFieldLeak") private var instance: PrivateAlbum? = null // Holds the application, never an activity.
        fun of(context: Context): PrivateAlbum = synchronized(this) { instance ?: PrivateAlbum(context.applicationContext).also { instance = it } }
        /** True for the files that [VideoThumbnail] may read although they are not in the gallery. */ fun holds(context: Context, uri: Uri) = uri.scheme == "file" && File(uri.path.orEmpty()).canonicalPath.startsWith(File(context.filesDir, "private-album").canonicalPath + File.separator) }
}
