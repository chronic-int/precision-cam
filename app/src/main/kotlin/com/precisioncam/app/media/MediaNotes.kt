package com.precisioncam.app.media

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import com.precisioncam.core.library.OwnAlbum
import org.json.JSONArray
import org.json.JSONObject

/** What the app remembers about its photos and videos beside the files: which photo an improved one came from, and which ones the owner likes. */
class MediaNotes private constructor(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val before = LinkedHashMap<String, String>(); private val liked = LinkedHashSet<String>(); private val selfies = LinkedHashSet<String>(); private val albums = ArrayList<OwnAlbum>(); private val answered = LinkedHashSet<String>()
    init {
        runCatching { val all = JSONObject(store.getString(PAIRS, "{}")!!); for (key in all.keys()) before[key] = all.getString(key) }
        for ((key, into) in listOf(LIKED to liked, SELFIES to selfies, ANSWERED to answered)) runCatching { val all = JSONArray(store.getString(key, "[]")); for (i in 0 until all.length()) into += all.getString(i) }
        runCatching { val all = JSONArray(store.getString(ALBUMS, "[]")); for (i in 0 until all.length()) { val one = all.getJSONObject(i); val list = one.getJSONArray("items"); albums += OwnAlbum(one.getInt("id"), one.getString("name"), List(list.length()) { list.getString(it) }) } }
    }
    @Synchronized fun pair(after: Uri, source: Uri) { before[after.toString()] = source.toString(); savePairs() }
    @Synchronized fun pairs(): Map<Uri, Uri> = before.entries.associate { it.key.toUri() to it.value.toUri() }
    @Synchronized fun liked(): Set<Uri> = liked.mapTo(LinkedHashSet()) { it.toUri() }
    @Synchronized fun like(uris: Collection<Uri>, on: Boolean) { for (uri in uris) if (on) liked += uri.toString() else liked -= uri.toString(); saveSets() }
    @Synchronized fun selfies(): Set<Uri> = selfies.mapTo(HashSet()) { it.toUri() }
    /** Taken with the camera on the side of the screen. */
    @Synchronized fun selfie(uri: Uri) { selfies += uri.toString(); while (selfies.size > MOST) selfies.remove(selfies.first()); saveSets() }
    @Synchronized fun albums(): List<OwnAlbum> = albums.toList()
    @Synchronized fun newAlbum(name: String, items: Collection<String>): Int { val id = (albums.maxOfOrNull { it.id } ?: 0) + 1; albums.add(0, OwnAlbum(id, clean(name), items.distinct())); saveAlbums(); return id }
    @Synchronized fun rename(album: Int, name: String) = change(album) { it.copy(name = clean(name)) }
    /** Only the album goes; its photos stay where they are. */
    @Synchronized fun removeAlbum(album: Int) { if (albums.removeAll { it.id == album }) saveAlbums() }
    @Synchronized fun put(album: Int, items: Collection<String>) = change(album) { it.copy(items = (it.items + items).distinct()) }
    @Synchronized fun take(album: Int, items: Set<String>) = change(album) { it.copy(items = it.items - items) }
    /** Proposed albums that the owner has made or refused, see [com.precisioncam.core.library.Idea]. */
    @Synchronized fun answered(): Set<String> = answered.toSet()
    @Synchronized fun answer(idea: String, on: Boolean = true) { if (on) answered += idea else answered -= idea; store.edit { putString(ANSWERED, JSONArray(answered).toString()) } }
    private fun clean(name: String) = name.trim().take(60)
    private fun change(album: Int, how: (OwnAlbum) -> OwnAlbum) { val at = albums.indexOfFirst { it.id == album }; if (at >= 0) { albums[at] = how(albums[at]); saveAlbums() } }
    private fun saveAlbums() = store.edit { putString(ALBUMS, JSONArray(albums.map { JSONObject().put("id", it.id).put("name", it.name).put("items", JSONArray(it.items)) }).toString()) }
    /** What was made from a photo or video takes over what is known about it. */
    @Synchronized fun carry(from: Uri, to: Uri) { var new = false; for (set in listOf(liked, selfies)) if (from.toString() in set) new = set.add(to.toString()) || new; if (new) saveSets()
        // The better version stands beside the first one, wherever the owner had put that.
        var moved = false; for (i in albums.indices) { val at = albums[i].items.indexOf(from.toString()); if (at >= 0 && to.toString() !in albums[i].items) { albums[i] = albums[i].copy(items = albums[i].items.toMutableList().apply { add(at, to.toString()) }); moved = true } }; if (moved) saveAlbums() }
    /** How many photos the gallery shows side by side. */
    var columns: Int get() = store.getInt(COLUMNS, 3); set(value) = store.edit { putInt(COLUMNS, value) }
    /** Forgets photos that no longer exist. */
    @Synchronized fun forget(uris: Collection<Uri>) { val gone = uris.mapTo(HashSet()) { it.toString() }; if (gone.isEmpty()) return
        if (before.entries.removeAll { it.key in gone || it.value in gone }) savePairs(); if (liked.removeAll(gone) or selfies.removeAll(gone)) saveSets()
        if (albums.any { album -> album.items.any(gone::contains) }) { for (i in albums.indices) albums[i] = albums[i].copy(items = albums[i].items.filterNot(gone::contains)); saveAlbums() } }
    private fun savePairs() { while (before.size > MOST) before.remove(before.keys.first()); store.edit { putString(PAIRS, JSONObject(before as Map<*, *>).toString()) } }
    private fun saveSets() = store.edit { putString(LIKED, JSONArray(liked).toString()); putString(SELFIES, JSONArray(selfies).toString()) }
    companion object {
        private const val PAIRS = "pairs"; private const val LIKED = "liked"; private const val SELFIES = "selfies"; private const val COLUMNS = "columns"; private const val ALBUMS = "albums"; private const val ANSWERED = "answered"; private const val MOST = 5_000
        @android.annotation.SuppressLint("StaticFieldLeak") private var instance: MediaNotes? = null
        fun of(context: Context): MediaNotes = synchronized(this) { instance ?: MediaNotes(context.applicationContext).also { instance = it } }
    }
}
