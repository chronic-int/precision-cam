package com.precisioncam.core.library

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class IdeasTest {
    private val zone = TimeZone.getTimeZone("Africa/Maputo")
    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0) = Calendar.getInstance(zone).apply { clear(); set(year, month - 1, day, hour, minute) }.timeInMillis
    private var next = 0
    private fun day(year: Int, month: Int, day: Int, hour: Int, count: Int, how: (LibraryItem) -> LibraryItem = { it }) = List(count) { how(LibraryItem("i${next++}", false, at(year, month, day, hour, it * 3), "improved")) }
    private val now = at(2026, 12, 27, 20)
    private fun ideas(items: List<LibraryItem>, named: Set<Int> = emptySet(), own: List<OwnAlbum> = emptyList(), answered: Set<String> = emptySet(), time: Long = now) = Ideas.of(items, named, own, answered, time, zone)

    @Test fun aBusyDayBecomesAnAlbumAndOrdinaryDaysDoNot() {
        val quiet = (1..9).flatMap { day(2026, 12, it, 12, 3) }; val party = day(2026, 12, 19, 22, 12) + day(2026, 12, 20, 1, 6)
        val found = ideas(quiet + party); assertEquals(1, found.size); assertEquals(IdeaKind.EVENT, found[0].kind); assertEquals("The hours after midnight belong to it", 18, found[0].items.size); assertTrue(found[0].evening); assertEquals(at(2026, 12, 19, 22), found[0].from)
        assertTrue(ideas(quiet).isEmpty()); assertTrue("Answered once", ideas(quiet + party, answered = setOf(found[0].key)).isEmpty())
        assertTrue("It has an album already", ideas(quiet + party, own = listOf(OwnAlbum(1, "x", party.map { it.id }))).isEmpty())
        assertTrue("It still goes on", ideas(quiet + day(2026, 12, 27, 19, 12)).isEmpty())
    }
    @Test fun daysInARowAreOneJourneyWithWhoAndWhatWasThere() {
        val trip = (12..14).flatMap { day(2026, 12, it, 10, 9) { item -> item.copy(scenes = setOf(Scene.NATURE), people = setOf(4)) } }; val one = ideas(trip, setOf(4)).single()
        assertEquals(27, one.items.size); assertEquals(Scene.NATURE, one.scene); assertEquals(listOf(4), one.people); assertFalse(one.evening)
        assertTrue("Nobody is named by the app", ideas(trip).single().people.isEmpty())
        assertTrue("Papers are no memories", ideas(day(2026, 12, 12, 10, 20) { it.copy(tag = "document") }).isEmpty())
    }
    @Test fun twoPeopleTheLastMonthAndTheSameDaysOfAnotherYear() {
        val both = (1..6).flatMap { day(2026, 12, it, 9, 1) { item -> item.copy(people = setOf(1, 2)) } }; assertEquals(listOf(1, 2), ideas(both, setOf(1, 2)).single { it.kind == IdeaKind.TOGETHER }.people)
        val november = (1..25).flatMap { day(2026, 11, it, 9, 2) }; val liked = november[7].copy(liked = true); val month = ideas(november.map { if (it.id == liked.id) liked else it }).single(); assertEquals(IdeaKind.MONTH, month.kind); assertEquals(24, month.items.size); assertTrue(liked in month.items); assertEquals(month.items.sortedByDescending { it.millis }, month.items)
        val ago = ideas(day(2024, 12, 26, 9, 5)).single(); assertEquals(IdeaKind.YEARS_AGO, ago.kind); assertEquals(2, ago.years)
    }
    @Test fun ofPhotosThatShowTheSameTheSharpestStays() {
        val a = LibraryItem("a", false, 1_000, "improved"); val b = LibraryItem("b", false, 4_000, "improved"); val c = LibraryItem("c", false, 7_000, "improved", liked = true); val other = LibraryItem("d", false, 9_000, "improved"); val later = LibraryItem("e", false, 90_000, "improved")
        val looks = mapOf("a" to Look(0b1111, 5f), "b" to Look(0b1110, 9f), "c" to Look(0b1100, 4f), "d" to Look(-1L, 9f), "e" to Look(0b1111, 5f)); val all = listOf(a, b, c, other, later)
        val groups = Ideas.alike(all) { looks[it.id] }; assertEquals(listOf(listOf("c", "b", "a")), groups.map { g -> g.map { it.id } }); assertEquals(listOf("b", "a"), Ideas.spare(groups, emptyList()).map { it.id })
        assertEquals("What is in an album stays", listOf("b"), Ideas.spare(groups, listOf(OwnAlbum(1, "x", listOf("a")))).map { it.id }); assertTrue(Ideas.alike(all) { null }.isEmpty())
    }
    @Test fun aLookSurvivesAStepAsideAndTellsBlurFromDetail() {
        fun still(shift: Int, soft: Int) = Still(180, 160, IntArray(180 * 160) { i -> val x = i % 180 + shift; val y = i / 180; val v = (128 + 60 * kotlin.math.sin(x / 23.0) * kotlin.math.cos(y / 17.0) + (if ((x / 2 + y / 2) % 2 == 0) 20 else -20) / soft).toInt().coerceIn(0, 255); v * 0x10101 })
        val plain = Ideas.look(still(0, 1)); val moved = Ideas.look(still(1, 1)); val soft = Ideas.look(still(0, 8)); val elsewhere = Ideas.look(still(36, 1))
        assertTrue(java.lang.Long.bitCount(plain.bits xor moved.bits) <= 10); assertTrue(java.lang.Long.bitCount(plain.bits xor elsewhere.bits) > 10); assertTrue(plain.sharp > soft.sharp * 2)
    }
}
