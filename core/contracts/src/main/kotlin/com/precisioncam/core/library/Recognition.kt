package com.precisioncam.core.library

import com.precisioncam.core.processing.SmallNetwork
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** What a picture shows, as far as the app is sure of it. The order is the order of the numbers in scenery.kinds. */
enum class Scene { PETS, ANIMALS, FOOD, NATURE, VEHICLES, CITY, SCREENS }

/** A small upright copy of a photo or of one picture of a video, one colour as 0xRRGGBB in each place. */
class Still(val width: Int, val height: Int, val pixels: IntArray) {
    init { require(width > 0 && height > 0 && pixels.size == width * height) }
    /** The part between the four edges, which may lie outside, squeezed into a small picture: three numbers for each place. Outside is black. */
    fun part(left: Float, top: Float, right: Float, bottom: Float, w: Int, h: Int, scale: Float = 127.5f, middle: Float = 127.5f): FloatArray {
        val out = FloatArray(w * h * 3); val stepX = (right - left) / w; val stepY = (bottom - top) / h; val nx = (stepX + 0.999f).toInt().coerceIn(1, 8); val ny = (stepY + 0.999f).toInt().coerceIn(1, 8); val share = 1f / (nx * ny)
        for (y in 0 until h) for (x in 0 until w) { var r = 0f; var g = 0f; var b = 0f
            for (j in 0 until ny) for (i in 0 until nx) { val sx = left + (x + (i + 0.5f) / nx) * stepX; val sy = top + (y + (j + 0.5f) / ny) * stepY; if (sx < 0 || sy < 0) continue
                val px = sx.toInt(); val py = sy.toInt(); if (px >= width || py >= height) continue; val c = pixels[py * width + px]; r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255 }
            val at = (y * w + x) * 3; out[at] = (r * share - middle) / scale; out[at + 1] = (g * share - middle) / scale; out[at + 2] = (b * share - middle) / scale }
        return out
    }
    internal fun light(x: Float, y: Float, plane: Int): Float { val fx = (x - 0.5f).coerceIn(0f, width - 1.001f); val fy = (y - 0.5f).coerceIn(0f, height - 1.001f); val i = fx.toInt(); val j = fy.toInt(); val tx = fx - i; val ty = fy - j
        val i1 = min(i + 1, width - 1); val j1 = min(j + 1, height - 1); fun v(a: Int, b: Int) = (pixels[b * width + a] shr plane and 255).toFloat()
        return (v(i, j) * (1 - tx) + v(i1, j) * tx) * (1 - ty) + (v(i, j1) * (1 - tx) + v(i1, j1) * tx) * ty }
    /** Half as large, each place the mean of four. */
    internal fun half(): Still { val w = max(1, width / 2); val h = max(1, height / 2); val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) { var r = 0; var g = 0; var b = 0; for (j in 0..1) for (i in 0..1) { val c = pixels[min(height - 1, y * 2 + j) * width + min(width - 1, x * 2 + i)]; r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255 }; out[y * w + x] = (r / 4 shl 16) or (g / 4 shl 8) or (b / 4) }
        return Still(w, h, out) }
}

/** One face: where it is, all from 0 to 1, and what it looks like in 128 numbers. [look] is null for a face from the side or too small to tell. */
class Face(val left: Float, val top: Float, val right: Float, val bottom: Float, val look: FloatArray?) { val size get() = max(right - left, bottom - top) }

/** Looks for faces, people and scenery with networks that ship with the app. Nothing leaves the phone. Not thread safe, and it holds some 40 MB while it lives. */
class Recognizer(private val parallel: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }) {
    private val place by lazy { SmallNetwork.facePlace() }; private val looks by lazy { SmallNetwork.faceLook() }; private val scenery by lazy { SmallNetwork.scenery() }
    private val kinds by lazy { checkNotNull(Recognizer::class.java.getResourceAsStream("/scenery.kinds")).use { it.readBytes() } }
    /** A face as the first network sees it, in places of the picture: its edges and the two eyes, the nose and the mouth. */
    private class Found(val sure: Float, val left: Float, val top: Float, val right: Float, val bottom: Float, val points: FloatArray) { val side get() = max(right - left, bottom - top) }

    private fun find(still: Still, left: Float, top: Float, side: Float, enough: Float): List<Found> {
        val n = place.width; val (where, sure) = place.runAll(still.part(left, top, left + side, top + side, n, n), parallel).let { if (it[0].size > it[1].size) it[0] to it[1] else it[1] to it[0] }
        val cells = sqrt(sure.size.toDouble()).toInt(); val values = where.size / sure.size; val found = ArrayList<Found>()
        for (i in sure.indices.filter { sure[it] > -ln(1 / enough - 1) }.sortedByDescending { sure[it] }) { val at = i * values
            fun x(v: Float) = left + side * (v / n + (i % cells + 0.5f) / cells)
            fun y(v: Float) = top + side * (v / n + (i / cells + 0.5f) / cells)
            val w = where[at + 2] / n * side / 2; val h = where[at + 3] / n * side / 2; val cx = x(where[at]); val cy = y(where[at + 1])
            val next = Found(1 / (1 + exp(-sure[i])), cx - w, cy - h, cx + w, cy + h, FloatArray(8) { p -> if (p % 2 == 0) x(where[at + 4 + p]) else y(where[at + 4 + p]) })
            if (found.none { overlap(it, next) > 0.3f }) found += next }
        return found
    }
    private fun ln(v: Float) = kotlin.math.ln(v)
    private fun overlap(a: Found, b: Found): Float { val both = max(0f, min(a.right, b.right) - max(a.left, b.left)) * max(0f, min(a.bottom, b.bottom) - max(a.top, b.top)); val area = { f: Found -> (f.right - f.left) * (f.bottom - f.top) }; return both / (area(a) + area(b) - both + 1e-6f) }

    fun faces(still: Still): List<Face> {
        val side = max(still.width, still.height).toFloat(); val first = find(still, (still.width - side) / 2, (still.height - side) / 2, side, FIRST).take(MOST)
        return first.mapNotNull { seen ->
            // A second look from close up knows a finger or a pattern from a face, and places the eyes better.
            val room = seen.side * 2.5f; val cx = (seen.left + seen.right) / 2; val cy = (seen.top + seen.bottom) / 2
            val close = find(still, cx - room / 2, cy - room / 2, room, SECOND).firstOrNull { overlap(it, seen) > 0.2f } ?: return@mapNotNull null
            val p = close.points; val ex = p[2] - p[0]; val ey = p[3] - p[1]; val apart = hypot(ex, ey); if (apart < 1e-3f) return@mapNotNull null
            // From the side the eyes stand close together and the nose beyond them.
            val turned = ((p[4] - p[0]) * ex + (p[5] - p[1]) * ey) / (apart * apart); val frontal = turned in 0.05f..0.95f && apart / (close.right - close.left) > 0.28f
            Face(close.left / still.width, close.top / still.height, close.right / still.width, close.bottom / still.height, if (frontal && apart >= SMALLEST) look(still, p) else null) }
    }
    /** The face set upright, as large as the network knows faces, and turned into its 128 numbers. */
    private fun look(still: Still, p: FloatArray): FloatArray {
        val from = floatArrayOf(p[0], p[1], p[2], p[3], p[6], p[7]); val mx = (from[0] + from[2] + from[4]) / 3; val my = (from[1] + from[3] + from[5]) / 3; val tx = (EYES[0] + EYES[2] + EYES[4]) / 3; val ty = (EYES[1] + EYES[3] + EYES[5]) / 3
        // From places of the face picture back to places of the photo.
        var size = 0f; var c = 0f; var s = 0f; for (i in 0 until 3) { val a = EYES[i * 2] - tx; val b = EYES[i * 2 + 1] - ty; val u = from[i * 2] - mx; val v = from[i * 2 + 1] - my; size += u * u + v * v; c += a * u + b * v; s += u * b - v * a }
        // The best turn and size towards the face picture, turned round.
        c /= size; s /= size; val n = c * c + s * s; val ic = c / n; val si = s / n; var source = still; var shrink = 1f; var step = 1 / sqrt(n); while (step > 1.7f && source.width > 64 && source.height > 64) { source = source.half(); shrink *= 2; step /= 2 }
        val side = looks.width; val input = FloatArray(side * side * 3)
        for (y in 0 until side) for (x in 0 until side) { val a = x + 0.5f - tx; val b = y + 0.5f - ty; val u = (mx + ic * a + si * b) / shrink; val v = (my - si * a + ic * b) / shrink; val at = (y * side + x) * 3
            if (u < 0 || v < 0 || u > source.width || v > source.height) { for (k in 0..2) input[at + k] = -MEAN[k] / 255; continue }
            for (k in 0..2) input[at + k] = (source.light(u, v, 16 - 8 * k) - MEAN[k]) / 255 }
        return looks.runAll(input, parallel).single()
    }
    /** Empty when nothing stands out. */
    fun scenes(still: Still): Set<Scene> {
        val n = scenery.width; val chance = FloatArray(kinds.size); val w = still.width.toFloat(); val h = still.height.toFloat(); val side = min(w, h)
        for ((l, t, r, b) in listOf(listOf(0f, 0f, w, h), listOf((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2))) {
            val out = scenery.runAll(still.part(l, t, r, b, n, n), parallel).single(); val top = out.max(); var sum = 0f; for (i in out.indices) { out[i] = exp(out[i] - top); sum += out[i] }; for (i in out.indices) chance[i] += out[i] / sum / 2 }
        val sums = FloatArray(Scene.entries.size + 1); for (i in chance.indices) sums[kinds[i].toInt()] += chance[i]
        return Scene.entries.filterTo(LinkedHashSet()) { sums[it.ordinal + 1] >= if (it == Scene.PETS || it == Scene.ANIMALS) 0.7f else 0.5f }
    }
    private companion object {
        const val FIRST = 0.55f; const val SECOND = 0.6f; const val MOST = 12; /** Eyes closer together than this many places tell too little. */ const val SMALLEST = 14f
        val MEAN = floatArrayOf(122.782f, 117.001f, 104.298f)
        /** Where the network expects the two eyes and the mouth in its picture of 150 places. */ val EYES = floatArrayOf(47.73f, 47.14f, 100.28f, 47.12f, 74f, 105f)
    }
}

/** A face that belongs to [person]. */
class KnownFace(val item: String, val face: Face, var person: Int)
/** What the owner says about a person. */
data class Person(val id: Int, val name: String? = null, val hidden: Boolean = false)

/**
 * Puts the faces of the same person together. A new face goes to the person it is on average nearest to, if it is near enough;
 * groups that turn out to be alike are joined. What the owner said, names above all, is never undone.
 */
class People(faces: List<KnownFace> = emptyList(), persons: List<Person> = emptyList(), /** Pairs that the owner has told apart. */ apart: Set<Pair<Int, Int>> = emptySet()) {
    private val all = ArrayList(faces); private val about = LinkedHashMap<Int, Person>().apply { persons.forEach { put(it.id, it) } }; private val different = LinkedHashSet(apart)
    private var next = max(all.maxOfOrNull { it.person } ?: 0, about.keys.maxOrNull() ?: 0) + 1
    val faces: List<KnownFace> get() = all; val persons: Collection<Person> get() = about.values; val apart: Set<Pair<Int, Int>> get() = different
    fun person(id: Int) = about[id] ?: Person(id)
    private fun pair(a: Int, b: Int) = min(a, b) to max(a, b)
    private fun distance(a: FloatArray, b: FloatArray): Float { var sum = 0f; for (i in a.indices) { val d = a[i] - b[i]; sum += d * d }; return sqrt(sum) }
    /** Not all of a hundred photos need to be asked; the most recent ones are most like the next. */
    private fun sample(id: Int) = all.filter { it.person == id && it.face.look != null }.takeLast(SAMPLE)
    private fun apart(a: List<KnownFace>, b: List<KnownFace>): Float { if (a.isEmpty() || b.isEmpty()) return Float.MAX_VALUE; var sum = 0f; for (x in a) for (y in b) sum += distance(x.face.look!!, y.face.look!!); return sum / (a.size * b.size) }

    /** Forgets what was known about [item] and learns its faces anew. */
    fun learn(item: String, faces: List<Face>) {
        all.removeAll { it.item == item }; val taken = HashSet<Int>()
        for (face in faces.sortedByDescending { it.size }) { if (face.look == null) continue; val new = listOf(KnownFace(item, face, 0))
            // Nobody is twice in one picture.
            val best = all.map { it.person }.distinct().filter { it !in taken }.map { it to apart(new, sample(it)) }.minByOrNull { it.second }
            val id = if (best != null && best.second < NEAR) best.first else next++
            new[0].person = id; all += new; taken += id; join(id) }
    }
    /** A group that has grown may now be close to another one. */
    private fun join(id: Int) {
        val mine = sample(id); for (other in all.map { it.person }.distinct()) { if (other == id || pair(id, other) in different || person(id).name != null && person(other).name != null) continue
            if (all.filter { it.person == id }.any { a -> all.any { it.person == other && it.item == a.item } }) continue
            if (apart(mine, sample(other)) < SAME) { unite(if (person(id).name != null) id else other, if (person(id).name != null) other else id); return } }
    }
    private fun unite(keep: Int, gone: Int) { for (face in all) if (face.person == gone) face.person = keep; about.remove(gone); val moved = different.filter { gone in listOf(it.first, it.second) }; different.removeAll(moved.toSet()); for ((a, b) in moved) { val x = if (a == gone) keep else a; val y = if (b == gone) keep else b; if (x != y) different += pair(x, y) } }
    /** Two people with the same name are the same person. */
    fun name(id: Int, name: String?) { val clean = name?.trim()?.take(60)?.ifEmpty { null }; val same = clean?.let { n -> about.values.firstOrNull { it.id != id && it.name.equals(n, true) } }
        about[id] = person(id).copy(name = clean); if (same != null) unite(id, same.id) }
    fun hide(id: Int, hidden: Boolean) { about[id] = person(id).copy(hidden = hidden) }
    /** The owner says that these pictures do not show [id]. Their faces become somebody else, and stay so. */
    fun wrong(id: Int, items: Set<String>) { val faces = all.filter { it.person == id && it.item in items }; if (faces.isEmpty()) return; val fresh = next++; for (face in faces) face.person = fresh; different += pair(id, fresh) }
    fun forget(items: Set<String>) { all.removeAll { it.item in items }; val left = all.mapTo(HashSet()) { it.person }; about.values.removeAll { it.id !in left && it.name == null } }
    /** Everybody worth showing, those in most pictures first: whoever has a name, and whoever is in at least two pictures. [root] names the picture that another version was made from. */
    fun shown(root: (String) -> String = { it }): List<Pair<Person, List<KnownFace>>> = all.groupBy { it.person }.map { (id, faces) -> person(id) to faces }
        .filter { (who, faces) -> !who.hidden && (who.name != null || faces.mapTo(HashSet()) { root(it.item) }.size >= 2) }.sortedWith(compareByDescending<Pair<Person, List<KnownFace>>> { it.first.name != null }.thenByDescending { it.second.size })
    private companion object { const val NEAR = 0.5f; const val SAME = 0.47f; const val SAMPLE = 24 }
}
