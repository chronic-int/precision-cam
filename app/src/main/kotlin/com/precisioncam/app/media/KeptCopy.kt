package com.precisioncam.app.media

import android.content.Context
import androidx.core.net.toUri
import com.precisioncam.core.library.LibraryItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Albums, hearts, names and edits in one small file that the owner keeps wherever they like. It holds no photo. Files are named in it
 * and not numbered, because the phone gives them new numbers once the app is installed anew.
 */
class KeptCopy(private val context: Context) {
    class Restored(val albums: Int, val items: Int, val people: Int)
    private val notes = MediaNotes.of(context); private val reader = LibraryReader.of(context)
    private fun items() = MediaLibrary(context).load().filter { it.name.isNotEmpty() }
    /** Call it off the main thread, like [read]. */
    fun write(): JSONObject { val items = items(); val names = items.associate { it.id to it.name }; val known = names.keys
        fun list(ids: Collection<String>) = JSONArray(ids.mapNotNull(names::get))
        val edits = notes.edits()
        return JSONObject().put("precisionCam", FORMAT).put("written", System.currentTimeMillis())
            .put("liked", list(items.filter { it.liked }.map { it.id })).put("selfies", list(items.filter { it.selfie }.map { it.id }))
            .put("albums", JSONArray(notes.albums().map { JSONObject().put("name", it.name).put("items", list(it.items)) }))
            .put("pairs", JSONObject().apply { for (item in items) item.source?.let(names::get)?.let { put(item.name, it) } })
            .put("edits", JSONObject().apply { for ((id, edit) in edits) names[id]?.let { put(it, JSONObject(edit)) } })
            .put("people", JSONArray(reader.named().filter { it.photo in known }.map { JSONObject().put("name", it.name).put("photo", names.getValue(it.photo)).put("x", it.x.toDouble()).put("y", it.y.toDouble()) })) }
    /** Fails with an exception when the file is something else. What is known already stays as it is. */
    fun read(from: JSONObject): Restored { require(from.getInt("precisionCam") in 1..FORMAT) { "Unknown copy" }; val ids = items().groupBy(LibraryItem::name).mapValues { it.value.first().id }
        fun list(all: JSONArray) = List(all.length()) { all.getString(it) }
        fun found(all: JSONArray) = list(all).mapNotNull(ids::get)
        val liked = found(from.getJSONArray("liked")); val albums = from.getJSONArray("albums").let { all -> List(all.length()) { all.getJSONObject(it).let { one -> one.getString("name") to found(one.getJSONArray("items")) } } }
        val pairs = from.getJSONObject("pairs").let { all -> all.keys().asSequence().mapNotNull { after -> val a = ids[after]; val b = ids[all.getString(after)]; if (a != null && b != null) a to b else null }.toMap() }
        // An edit that cannot be read any more is left out by itself.
        val edits = from.getJSONObject("edits").let { all -> all.keys().asSequence().mapNotNull { name -> ids[name]?.let { id -> all.getJSONObject(name).takeIf { runCatching { PhotoEdit.of(it) }.isSuccess }?.let { id to it.toString() } } }.toMap() }
        val people = from.getJSONArray("people").let { all -> List(all.length()) { all.getJSONObject(it) } }.mapNotNull { one -> ids[one.getString("photo")]?.let { LibraryReader.Introduced(it, one.getDouble("x").toFloat(), one.getDouble("y").toFloat(), one.getString("name")) } }
        notes.restore(liked, found(from.getJSONArray("selfies")), pairs, edits, albums); if (people.isNotEmpty()) reader.introduce(people)
        return Restored(albums.size, (liked + albums.flatMap { it.second } + edits.keys).distinct().size, people.map { it.name }.distinct().size) }
    fun save(to: android.net.Uri) { val bytes = write().toString().toByteArray(); checkNotNull(context.contentResolver.openOutputStream(to, "wt")).use { it.write(bytes) } }
    fun load(from: android.net.Uri): Restored = read(JSONObject(checkNotNull(context.contentResolver.openInputStream(from)).use { input -> val bytes = input.readNBytesAtMost(MOST); require(bytes.size < MOST) { "Too large" }; String(bytes) }))
    private fun java.io.InputStream.readNBytesAtMost(most: Int): ByteArray { val out = java.io.ByteArrayOutputStream(); val part = ByteArray(16_384); while (out.size() < most) { val n = read(part); if (n < 0) break; out.write(part, 0, n) }; return out.toByteArray() }
    companion object { const val NAME = "Precision Cam.json"; private const val FORMAT = 1; private const val MOST = 24 shl 20 }
}

/** Clears away recordings that a finished video has stood for long enough, if the owner chose so. They go to the phone's own bin where there is one. */
object Tidy {
    /** Call it off the main thread. Gives what has gone. */
    fun run(context: Context): List<LibraryItem> { val notes = MediaNotes.of(context); val days = notes.tidyDays; if (days <= 0) return emptyList(); val library = MediaLibrary(context); val waiting = VideoFinishQueue.of(context).sources()
        val gone = com.precisioncam.core.library.Storing.older(com.precisioncam.core.library.Storing.replaced(library.load(), true), days, System.currentTimeMillis()).filter { it.id.toUri() !in waiting && library.remove(it.id) }
        if (gone.isNotEmpty()) notes.tidied(gone.map { it.id }); return gone }
}
