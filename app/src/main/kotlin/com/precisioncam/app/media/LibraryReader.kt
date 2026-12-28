package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.AtomicFile
import androidx.core.content.edit
import androidx.core.graphics.scale
import androidx.core.net.toUri
import org.json.JSONArray
import org.json.JSONObject
import com.precisioncam.core.library.*
import kotlinx.coroutines.runBlocking
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.Executors

/** How far the app has looked through the photos. [version] grows whenever something new is known. */
data class ReadingState(val left: Int = 0, val version: Int = 0)
/** Somebody who is in several photos, with the clearest face to show. */
class Portrayed(val person: Person, val items: List<String>, val face: KnownFace)

/**
 * Finds out who and what is on the photos, one after the other and only while the phone has nothing better to do. Everything is
 * computed here and stays in the app's private memory; the owner can switch it off, and then it is forgotten.
 */
class LibraryReader private constructor(context: Context) {
    private val app = context.applicationContext; private val main = Handler(Looper.getMainLooper()); private val worker = Executors.newSingleThreadExecutor(); private val store = app.getSharedPreferences("library-reading", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(app.filesDir, "library-reading")); private class Seen(val scenes: Set<Scene>, val faces: Int, /** Null when it was seen by a version that did not compare photos yet. */ val look: Look?)
    private val seen = HashMap<String, Seen>(); private var people = People(); private var loaded = false; private var running = false; private val listeners = LinkedHashSet<(ReadingState) -> Unit>()
    @Volatile var state = ReadingState(); private set
    /** Only while somebody is looking at the gallery: the viewfinder and the shutter need the phone for themselves. */ @Volatile var watched = false
    /** The phone is being charged and nobody uses it: the best time of all, and the only one for the photos of other apps. */ @Volatile private var resting = false; private val may get() = watched || resting
    /** Main thread. */ fun rest(on: Boolean) { resting = on; if (on) start() }
    val busy get() = running
    @Volatile private var wanted: List<Pair<String, LibraryItem>> = emptyList()
    val on: Boolean get() = store.getBoolean(ON, true)
    fun turn(on: Boolean) { store.edit { putBoolean(ON, on) }; if (!on) synchronized(this) { load(); seen.clear(); people = People(); file.delete() }; changed(0) }
    /** Main thread. */
    fun listen(listener: (ReadingState) -> Unit): () -> Unit { listeners += listener; listener(state); return { listeners -= listener } }
    private fun changed(left: Int) { main.post { state = ReadingState(left, state.version + 1); listeners.toList().forEach { it(state) } } }

    @Synchronized private fun load() {
        if (loaded) return; loaded = true
        runCatching { DataInputStream(file.openRead().buffered()).use { input -> val format = input.readInt(); check(format == FORMAT || format == FIRST)
            repeat(input.readInt()) { val id = input.readUTF(); val bits = input.readInt(); seen[id] = Seen(Scene.entries.filterTo(HashSet()) { bits shr it.ordinal and 1 == 1 }, input.readInt(), if (format == FIRST) null else Look(input.readLong(), input.readFloat()).takeIf { it.sharp >= 0 }) }
            val faces = List(input.readInt()) { val id = input.readUTF(); val person = input.readInt(); val box = FloatArray(4) { input.readFloat() }; KnownFace(id, Face(box[0], box[1], box[2], box[3], FloatArray(128) { input.readShort() / SCALE }), person) }
            val persons = List(input.readInt()) { Person(input.readInt(), input.readUTF().ifEmpty { null }, input.readBoolean()) }; val apart = List(input.readInt()) { input.readInt() to input.readInt() }.toSet()
            people = People(faces, persons, apart) } }.onFailure { seen.clear(); people = People() }
    }
    @Synchronized private fun save() { runCatching { val stream = file.startWrite(); try { DataOutputStream(stream.buffered()).also { out -> out.writeInt(FORMAT)
        out.writeInt(seen.size); for ((id, what) in seen) { out.writeUTF(id); out.writeInt(what.scenes.fold(0) { a, s -> a or (1 shl s.ordinal) }); out.writeInt(what.faces); out.writeLong(what.look?.bits ?: 0); out.writeFloat(what.look?.sharp ?: -1f) }
        val faces = people.faces.filter { it.face.look != null }; out.writeInt(faces.size); for (f in faces) { out.writeUTF(f.item); out.writeInt(f.person); for (v in listOf(f.face.left, f.face.top, f.face.right, f.face.bottom)) out.writeFloat(v); for (v in f.face.look!!) out.writeShort((v * SCALE).toInt().coerceIn(-32_768, 32_767)) }
        out.writeInt(people.persons.size); for (p in people.persons) { out.writeInt(p.id); out.writeUTF(p.name.orEmpty()); out.writeBoolean(p.hidden) }; out.writeInt(people.apart.size); for ((a, b) in people.apart) { out.writeInt(a); out.writeInt(b) }; out.flush() }
        file.finishWrite(stream) } catch (error: Exception) { file.failWrite(stream); throw error } } }

    /** Adds what is known to [items]. What was made from a photo shows the same people, so each family is looked at only once. Not on the main thread. */
    fun tell(items: List<LibraryItem>): List<LibraryItem> { if (!on) return items
        val sources = items.mapNotNull { item -> item.source?.let { item.id to it } }.toMap(); val known = items.mapTo(HashSet()) { it.id }
        // A photo whose original was deleted is its own beginning.
        val roots = items.associate { it.id to Library.root(it.id, sources.filterValues(known::contains)) }
        val told = synchronized(this) { load(); val groups = people.faces.groupBy({ it.item }, { it.person }); items.map { item -> val root = roots.getValue(item.id); val what = seen[root]; if (what == null) item else item.copy(scenes = what.scenes, faces = what.faces, people = groups[root].orEmpty().toSet()) } }
        val first = LinkedHashMap<String, LibraryItem>(); for (item in items) { val root = roots.getValue(item.id); if (item.tag !in SKIPPED && (root !in first || item.id == root)) first[root] = item }
        wanted = synchronized(this) { roots.values.toSet().forEach(::introduce); first.filter { (root, item) -> seen[root].let { it == null || it.look == null && !item.video } }.toList() }; main.post { start() }; return told
    }
    /** Names out of a kept copy, each with the photo and the place of a face that has it. They wait until that photo has been looked at. */
    class Introduced(val photo: String, val x: Float, val y: Float, val name: String)
    private val introduced: MutableList<Introduced> by lazy { runCatching { val all = JSONArray(store.getString(INTRODUCED, "[]")); MutableList(all.length()) { all.getJSONObject(it).let { one -> Introduced(one.getString("photo"), one.getDouble("x").toFloat(), one.getDouble("y").toFloat(), one.getString("name")) } } }.getOrDefault(mutableListOf()) }
    fun introduce(all: List<Introduced>) { synchronized(this) { load(); introduced += all; keepIntroduced(); all.map { it.photo }.distinct().forEach(::introduce); save() }; changed(state.left) }
    private fun keepIntroduced() = store.edit { putString(INTRODUCED, JSONArray(introduced.map { JSONObject().put("photo", it.photo).put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("name", it.name) }).toString()) }
    @Synchronized private fun introduce(root: String) { if (introduced.none { it.photo == root } || root !in seen) return
        for (one in introduced.filter { it.photo == root }) people.faces.filter { it.item == root }.firstOrNull { one.x in it.face.left..it.face.right && one.y in it.face.top..it.face.bottom }?.let { if (people.person(it.person).name == null) people.name(it.person, one.name) }
        introduced.removeAll { it.photo == root }; keepIntroduced() }
    /** Everybody who has a name, with up to three faces to know them by. */
    @Synchronized fun named(): List<Introduced> { load(); return people.persons.filter { it.name != null }.flatMap { one -> people.faces.filter { it.person == one.id }.sortedByDescending { it.face.size }.take(3).map { Introduced(it.item, (it.face.left + it.face.right) / 2, (it.face.top + it.face.bottom) / 2, one.name!!) } } + introduced }
    /** Everybody with a group of their own, and where to find a face for them. */
    @Synchronized fun shown(): List<Portrayed> { load(); return people.shown().map { (person, faces) -> Portrayed(person, faces.map { it.item }, faces.maxBy { it.face.size * if (it.item.startsWith(PHOTOS)) 1f else 0.3f }) } }
    @Synchronized fun boxes(root: String): List<Face> { load(); return people.faces.filter { it.item == root }.map { it.face } }
    /** What a photo looks like, by the first picture it was made from. */
    @Synchronized fun looks(): Map<String, Look> { if (!on) return emptyMap(); load(); return seen.mapNotNull { (id, what) -> what.look?.takeIf { it.sharp > 0 }?.let { id to it } }.toMap() }
    fun name(person: Int, name: String?) = change { it.name(person, name) }
    fun hide(person: Int) = change { it.hide(person, true) }
    fun wrong(person: Int, roots: Set<String>) = change { it.wrong(person, roots) }
    fun forget(ids: Collection<Uri>) { worker.execute { synchronized(this) { load(); val gone = ids.mapTo(HashSet()) { it.toString() }; if (gone.any(seen::containsKey)) { seen.keys.removeAll(gone); people.forget(gone); save() } } } }
    private fun change(what: (People) -> Unit) { synchronized(this) { load(); what(people); }; worker.execute { save() }; changed(state.left) }

    private fun start() { if (running || next() == null || !on || !may || broken) return; running = true
        worker.execute { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); try { work() } finally { main.post { running = false; if (may && !broken) start() } } } }
    @Volatile private var broken = false
    private fun next() = wanted.firstOrNull { resting || !it.second.foreign }
    private fun waiting() = PhotoFinishQueue.of(app).state.active != null || PhotoWorkers.burst.availablePermits() == 0 || Processing.hot(app)
    private fun work() {
        var recognizer: Recognizer? = null; var since = 0
        try { while (on && may) {
            // Whatever the owner is waiting for comes first, and a phone at rest is not kept awake for this.
            while (may && waiting()) { recognizer = null; Thread.sleep(700) }
            if (!may) break; val (root, item) = next() ?: break
            val before = synchronized(this) { seen[root] }; val still = runCatching { still(item) }.getOrNull(); val look = still?.let(Ideas::look) ?: Look(0, 0f)
            if (before != null) { synchronized(this) { if (on) seen[root] = Seen(before.scenes, before.faces, look) }; wanted = wanted.filterNot { it.first == root }; if (++since >= 24 || wanted.isEmpty()) { since = 0; save(); changed(wanted.size) }; continue }
            val known = recognizer ?: Recognizer().also { recognizer = it }; val faces = still?.let(known::faces).orEmpty(); val scenes = still?.let(known::scenes).orEmpty()
            synchronized(this) { if (on) { seen[root] = Seen(scenes, faces.size, look); people.learn(root, faces.filter { it.look != null }); introduce(root) } }
            wanted = wanted.filterNot { it.first == root }; if (++since >= 6 || wanted.isEmpty()) { since = 0; save(); changed(wanted.size) }
            Thread.sleep(30)
        }; if (since > 0) save() } catch (_: OutOfMemoryError) { broken = true; save() } catch (_: InterruptedException) { }
    }
    private fun still(item: LibraryItem): Still? { val uri = item.id.toUri(); val bitmap = (if (item.video) runBlocking { VideoThumbnail.load(app, uri) } else PhotoThumbnail.load(app, uri, SIDE)) ?: return null
        val plain = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        val side = maxOf(plain.width, plain.height); val small = if (side <= SIDE * 5 / 4) plain else plain.scale((plain.width.toLong() * SIDE / side).toInt().coerceAtLeast(1), (plain.height.toLong() * SIDE / side).toInt().coerceAtLeast(1))
        return Still(small.width, small.height, IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }) }
    companion object {
        private const val ON = "on"; private const val INTRODUCED = "introduced"; private const val FIRST = 0x50434c31; private const val FORMAT = 0x50434c32; private const val SCALE = 32_000f; private const val SIDE = 1024; private const val PHOTOS = "content://media/external/images"
        /** What the app itself put together from photos that were already looked at. */ private val SKIPPED = setOf("collage")
        @android.annotation.SuppressLint("StaticFieldLeak") private var instance: LibraryReader? = null
        fun of(context: Context): LibraryReader = synchronized(this) { instance ?: LibraryReader(context.applicationContext).also { instance = it } }
    }
}
