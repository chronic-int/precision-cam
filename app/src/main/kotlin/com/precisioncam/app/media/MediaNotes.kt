package com.precisioncam.app.media

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import org.json.JSONArray
import org.json.JSONObject

/** What the app remembers about its photos and videos beside the files: which photo an improved one came from, and which ones the owner likes. */
class MediaNotes private constructor(context: Context) {
    private val store = context.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val before = LinkedHashMap<String, String>(); private val liked = LinkedHashSet<String>()
    init {
        runCatching { val all = JSONObject(store.getString(PAIRS, "{}")!!); for (key in all.keys()) before[key] = all.getString(key) }
        runCatching { val all = JSONArray(store.getString(LIKED, "[]")); for (i in 0 until all.length()) liked += all.getString(i) }
    }
    @Synchronized fun pair(after: Uri, source: Uri) { before[after.toString()] = source.toString(); savePairs() }
    @Synchronized fun pairs(): Map<Uri, Uri> = before.entries.associate { it.key.toUri() to it.value.toUri() }
    @Synchronized fun liked(): Set<Uri> = liked.mapTo(LinkedHashSet()) { it.toUri() }
    @Synchronized fun like(uris: Collection<Uri>, on: Boolean) { for (uri in uris) if (on) liked += uri.toString() else liked -= uri.toString(); saveLiked() }
    /** Forgets photos that no longer exist. */
    @Synchronized fun forget(uris: Collection<Uri>) { val gone = uris.mapTo(HashSet()) { it.toString() }; if (gone.isEmpty()) return
        if (before.entries.removeAll { it.key in gone || it.value in gone }) savePairs(); if (liked.removeAll(gone)) saveLiked() }
    private fun savePairs() { while (before.size > MOST) before.remove(before.keys.first()); store.edit { putString(PAIRS, JSONObject(before as Map<*, *>).toString()) } }
    private fun saveLiked() = store.edit { putString(LIKED, JSONArray(liked).toString()) }
    companion object {
        private const val PAIRS = "pairs"; private const val LIKED = "liked"; private const val MOST = 5_000
        @android.annotation.SuppressLint("StaticFieldLeak") private var instance: MediaNotes? = null
        fun of(context: Context): MediaNotes = synchronized(this) { instance ?: MediaNotes(context.applicationContext).also { instance = it } }
    }
}
