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
    private val before = LinkedHashMap<String, String>(); private val liked = LinkedHashSet<String>(); private val selfies = LinkedHashSet<String>(); private val albums = ArrayList<OwnAlbum>(); private val answered = LinkedHashSet<String>(); private val edits = LinkedHashMap<String, String>(); private val moments = LinkedHashMap<String, String>(); private val kept = Moments(context.applicationContext)
    init {
        runCatching { val all = JSONObject(store.getString(PAIRS, "{}")!!); for (key in all.keys()) before[key] = all.getString(key) }
        runCatching { val all = JSONObject(store.getString(EDITS, "{}")!!); for (key in all.keys()) edits[key] = all.getString(key) }
        runCatching { val all = JSONObject(store.getString(MOMENTS, "{}")!!); for (key in all.keys()) moments[key] = all.getString(key) }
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
    /** The second around a photo, see [Moments]. */
    @Synchronized fun moment(photo: Uri, id: String) { moments[photo.toString()] = id; while (moments.size > MOST) moments.remove(moments.keys.first()); saveMoments() }
    @Synchronized fun moment(photo: Uri): String? = moments[photo.toString()]
    private fun saveMoments() = store.edit { putString(MOMENTS, JSONObject(moments as Map<*, *>).toString()) }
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
    @Synchronized fun carry(from: Uri, to: Uri) { var new = false; for (set in listOf(liked, selfies)) if (from.toString() in set) new = set.add(to.toString()) || new; if (new) saveSets(); moments[from.toString()]?.let { moment(to, it) }
        // The better version stands beside the first one, wherever the owner had put that.
        var moved = false; for (i in albums.indices) { val at = albums[i].items.indexOf(from.toString()); if (at >= 0 && to.toString() !in albums[i].items) { albums[i] = albums[i].copy(items = albums[i].items.toMutableList().apply { add(at, to.toString()) }); moved = true } }; if (moved) saveAlbums() }
    /** What the editor was told about a photo that it made. */
    @Synchronized fun remember(photo: Uri, edit: PhotoEdit) { edits[photo.toString()] = edit.json().toString(); while (edits.size > MOST) edits.remove(edits.keys.first()); saveEdits() }
    @Synchronized fun edit(photo: Uri): PhotoEdit? = edits[photo.toString()]?.let { runCatching { PhotoEdit.of(JSONObject(it)) }.getOrNull() }
    /** The light and colour that were copied from one photo for others. */
    var copied: PhotoEdit? get() = store.getString(COPIED, null)?.let { runCatching { PhotoEdit.of(JSONObject(it)) }.getOrNull() }; set(value) = store.edit { putString(COPIED, value?.forOthers()?.json()?.toString()) }
    private fun saveEdits() = store.edit { putString(EDITS, JSONObject(edits as Map<*, *>).toString()) }
    /** How many photos the gallery shows side by side. */
    var columns: Int get() = store.getInt(COLUMNS, 3); set(value) = store.edit { putInt(COLUMNS, value) }
    /** The gallery also shows what other apps have put into the phone. Off until the owner wants it. */
    var wholePhone: Boolean get() = store.getBoolean(WHOLE_PHONE, false); set(value) = store.edit { putBoolean(WHOLE_PHONE, value) }
    /** After how many days a recording goes that a finished video stands for; 0 keeps it for good. */
    var tidyDays: Int get() = store.getInt(TIDY, 0); set(value) = store.edit { putInt(TIDY, value) }
    /** Recordings that were cleared away while nobody was looking, until the owner has been told. */
    @Synchronized fun tidied(ids: List<String>) = store.edit { putString(TIDIED, JSONArray(untold() + ids).toString()) }
    @Synchronized fun untold(): List<String> = runCatching { val all = JSONArray(store.getString(TIDIED, "[]")); List(all.length()) { all.getString(it) } }.getOrDefault(emptyList())
    @Synchronized fun told() = store.edit { remove(TIDIED) }
    @Synchronized fun edits(): Map<String, String> = edits.toMap()
    /** Adds what a kept copy knew. Nothing that is known already is changed. */
    @Synchronized fun restore(liked: List<String>, selfies: List<String>, pairs: Map<String, String>, edits: Map<String, String>, albums: List<Pair<String, List<String>>>) {
        this.liked += liked; this.selfies += selfies; for ((after, source) in pairs) before.getOrPut(after) { source }; for ((photo, edit) in edits) this.edits.getOrPut(photo) { edit }
        for ((name, items) in albums) { val at = this.albums.indexOfFirst { it.name.equals(clean(name), true) }; if (at >= 0) this.albums[at] = this.albums[at].let { it.copy(items = (it.items + items).distinct()) } else this.albums += OwnAlbum((this.albums.maxOfOrNull { it.id } ?: 0) + 1, clean(name), items.distinct()) }
        savePairs(); saveSets(); saveEdits(); saveAlbums() }
    /** Forgets photos that no longer exist. */
    @Synchronized fun forget(uris: Collection<Uri>) { val gone = uris.mapTo(HashSet()) { it.toString() }; if (gone.isEmpty()) return
        if (before.entries.removeAll { it.key in gone || it.value in gone }) savePairs(); if (edits.keys.removeAll(gone)) saveEdits(); val lost = gone.mapNotNullTo(HashSet(), moments::remove); if (lost.isNotEmpty()) { saveMoments(); kept.drop(lost - moments.values.toSet()) }; if (liked.removeAll(gone) or selfies.removeAll(gone)) saveSets()
        if (albums.any { album -> album.items.any(gone::contains) }) { for (i in albums.indices) albums[i] = albums[i].copy(items = albums[i].items.filterNot(gone::contains)); saveAlbums() } }
    private fun savePairs() { while (before.size > MOST) before.remove(before.keys.first()); store.edit { putString(PAIRS, JSONObject(before as Map<*, *>).toString()) } }
    private fun saveSets() = store.edit { putString(LIKED, JSONArray(liked).toString()); putString(SELFIES, JSONArray(selfies).toString()) }
    companion object {
        private const val WHOLE_PHONE = "wholePhone"; private const val MOMENTS = "moments"; private const val TIDY = "tidyDays"; private const val TIDIED = "tidied"; private const val PAIRS = "pairs"; private const val EDITS = "edits"; private const val COPIED = "copied"; private const val LIKED = "liked"; private const val SELFIES = "selfies"; private const val COLUMNS = "columns"; private const val ALBUMS = "albums"; private const val ANSWERED = "answered"; private const val MOST = 5_000
        @android.annotation.SuppressLint("StaticFieldLeak") private var instance: MediaNotes? = null
        fun of(context: Context): MediaNotes = synchronized(this) { instance ?: MediaNotes(context.applicationContext).also { instance = it } }
    }
}
