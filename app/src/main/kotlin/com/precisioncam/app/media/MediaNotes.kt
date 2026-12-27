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
    private val before = LinkedHashMap<String, String>(); private val liked = LinkedHashSet<String>(); private val selfies = LinkedHashSet<String>()
    init {
        runCatching { val all = JSONObject(store.getString(PAIRS, "{}")!!); for (key in all.keys()) before[key] = all.getString(key) }
        for ((key, into) in listOf(LIKED to liked, SELFIES to selfies)) runCatching { val all = JSONArray(store.getString(key, "[]")); for (i in 0 until all.length()) into += all.getString(i) }
    }
    @Synchronized fun pair(after: Uri, source: Uri) { before[after.toString()] = source.toString(); savePairs() }
    @Synchronized fun pairs(): Map<Uri, Uri> = before.entries.associate { it.key.toUri() to it.value.toUri() }
    @Synchronized fun liked(): Set<Uri> = liked.mapTo(LinkedHashSet()) { it.toUri() }
    @Synchronized fun like(uris: Collection<Uri>, on: Boolean) { for (uri in uris) if (on) liked += uri.toString() else liked -= uri.toString(); saveSets() }
    @Synchronized fun selfies(): Set<Uri> = selfies.mapTo(HashSet()) { it.toUri() }
    /** Taken with the camera on the side of the screen. */
    @Synchronized fun selfie(uri: Uri) { selfies += uri.toString(); while (selfies.size > MOST) selfies.remove(selfies.first()); saveSets() }
    /** What was made from a photo or video takes over what is known about it. */
    @Synchronized fun carry(from: Uri, to: Uri) { var new = false; for (set in listOf(liked, selfies)) if (from.toString() in set) new = set.add(to.toString()) || new; if (new) saveSets() }
    /** How many photos the gallery shows side by side. */
    var columns: Int get() = store.getInt(COLUMNS, 3); set(value) = store.edit { putInt(COLUMNS, value) }
    /** Forgets photos that no longer exist. */
    @Synchronized fun forget(uris: Collection<Uri>) { val gone = uris.mapTo(HashSet()) { it.toString() }; if (gone.isEmpty()) return
        if (before.entries.removeAll { it.key in gone || it.value in gone }) savePairs(); if (liked.removeAll(gone) or selfies.removeAll(gone)) saveSets() }
    private fun savePairs() { while (before.size > MOST) before.remove(before.keys.first()); store.edit { putString(PAIRS, JSONObject(before as Map<*, *>).toString()) } }
    private fun saveSets() = store.edit { putString(LIKED, JSONArray(liked).toString()); putString(SELFIES, JSONArray(selfies).toString()) }
    companion object {
        private const val PAIRS = "pairs"; private const val LIKED = "liked"; private const val SELFIES = "selfies"; private const val COLUMNS = "columns"; private const val MOST = 5_000
        @android.annotation.SuppressLint("StaticFieldLeak") private var instance: MediaNotes? = null
        fun of(context: Context): MediaNotes = synchronized(this) { instance ?: MediaNotes(context.applicationContext).also { instance = it } }
    }
}
