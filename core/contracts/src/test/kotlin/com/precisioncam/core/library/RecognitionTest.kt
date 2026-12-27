package com.precisioncam.core.library

import com.precisioncam.core.processing.SmallNetwork
import org.junit.Assert.*
import org.junit.Test
import java.io.DataInputStream
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class RecognitionTest {
    private fun golden(name: String, count: Int) = DataInputStream(checkNotNull(javaClass.getResourceAsStream("/$name.golden"))).use { input -> FloatArray(count) { input.readFloat() } }
    private fun pattern(net: SmallNetwork, scale: Float, middle: FloatArray) = FloatArray(net.width * net.height * 3).also { for (y in 0 until net.height) for (x in 0 until net.width) { val at = (y * net.width + x) * 3
        it[at] = ((x * 3 + y) % 256 - middle[0]) / scale; it[at + 1] = ((x * y / 64) % 256 - middle[1]) / scale; it[at + 2] = ((if (abs(x - net.width / 2) + abs(y - net.height * 2 / 5) < net.height / 3) 178 else 0) - middle[2]) / scale } }
    private val half = floatArrayOf(127.5f, 127.5f, 127.5f)
    /** The expected numbers come from an independent implementation with the same rounded weights, which was compared with the original runtime. */
    @Test fun theFaceFinderEqualsTheReference() { val net = SmallNetwork.facePlace(); val started = System.nanoTime(); val out = net.runAll(pattern(net, 127.5f, half)); println("speed face place ${(System.nanoTime() - started) / 1_000_000} ms"); val want = golden("face-place", 1088); var at = 0
        for ((plane, depth) in listOf(out[0] to 16, out[1] to 1)) for (y in 0 until 48 step 6) for (x in 0 until 48 step 6) for (c in 0 until depth) assertEquals(want[at++], plane[(y * 48 + x) * depth + c], 0.02f) }
    @Test fun theFaceNumbersEqualTheReference() { val net = SmallNetwork.faceLook(); val started = System.nanoTime(); val out = net.runAll(pattern(net, 255f, floatArrayOf(122.782f, 117.001f, 104.298f))).single(); println("speed face look ${(System.nanoTime() - started) / 1_000_000} ms")
        val want = golden("face-look", 128); for (i in want.indices) assertEquals(want[i], out[i], 0.002f) }
    @Test fun theSceneryEqualsTheReference() { val net = SmallNetwork.scenery(); val started = System.nanoTime(); val out = net.runAll(pattern(net, 127.5f, half)).single(); println("speed scenery ${(System.nanoTime() - started) / 1_000_000} ms")
        val want = golden("scenery", 125); for (i in want.indices) assertEquals(want[i], out[i * 8], 0.05f) }
    @Test fun anEmptyWallShowsNobodyAndNothing() { val still = Still(400, 300, IntArray(120_000) { 0x8a8f94 }); val seen = Recognizer(); assertTrue(seen.faces(still).isEmpty()); assertTrue(seen.scenes(still).isEmpty()) }

    private val random = Random(7)
    private fun direction(length: Float) = FloatArray(128) { random.nextFloat() - 0.5f }.let { v -> val n = sqrt(v.fold(0f) { a, b -> a + b * b }); FloatArray(128) { v[it] / n * length } }
    /** Faces of one person lie some 0.35 from each other, those of two people some 0.8, as measured on photos. */
    private class Someone(val centre: FloatArray)
    private fun someone() = Someone(direction(0.75f / sqrt(2f)))
    private fun photo(vararg who: Someone) = who.map { person -> val off = direction(0.35f / sqrt(2f)); Face(0.2f, 0.2f, 0.4f, 0.4f, FloatArray(128) { person.centre[it] + off[it] }) }
    @Test fun photosOfOnePersonComeTogetherAndTwoPeopleStayApart() {
        val people = People(); val ana = someone(); val rui = someone(); for (i in 0 until 6) people.learn("ana$i", photo(ana)); for (i in 0 until 4) people.learn("rui$i", photo(rui)); people.learn("both", photo(ana, rui)); people.learn("stranger", photo(someone()))
        val shown = people.shown(); assertEquals(listOf(7, 5), shown.map { it.second.size }); assertTrue(shown.all { (_, faces) -> faces.any { it.item == "both" } }); assertTrue(shown.none { (_, faces) -> faces.any { it.item == "stranger" } })
    }
    @Test fun aNameStaysAndTheSameNameJoins() {
        val people = People(); val ana = someone(); for (i in 0 until 3) people.learn("a$i", photo(ana)); val id = people.shown().single().first.id; people.name(id, " Ana "); people.learn("a3", photo(ana)); assertEquals("Ana", people.shown().single().first.name); assertEquals(4, people.shown().single().second.size)
        val other = someone(); for (i in 0 until 2) people.learn("b$i", photo(other)); assertEquals(2, people.shown().size); people.name(people.shown().last().first.id, "ana"); assertEquals(6, people.shown().single().second.size)
    }
    @Test fun whatTheOwnerToldApartStaysApart() {
        val people = People(); val ana = someone(); for (i in 0 until 5) people.learn("a$i", photo(ana)); val id = people.shown().single().first.id; people.wrong(id, setOf("a1", "a2")); people.learn("a6", photo(ana)); people.learn("a7", photo(ana))
        assertEquals(2, people.shown().size); assertTrue(people.shown().first { it.first.id == id }.second.none { it.item in setOf("a1", "a2") })
    }
    @Test fun aPhotoAndItsBetterVersionCountOnce() { val people = People(); val ana = someone(); people.learn("a", photo(ana)); people.learn("a-improved", photo(ana)); assertEquals(0, people.shown { it.substringBefore('-') }.size); assertEquals(1, people.shown().size)
        people.hide(people.shown().single().first.id, true); assertEquals(0, people.shown().size); people.forget(setOf("a", "a-improved")); assertTrue(people.faces.isEmpty()) }
}
