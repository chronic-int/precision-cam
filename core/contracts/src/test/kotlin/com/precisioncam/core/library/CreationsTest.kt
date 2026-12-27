package com.precisioncam.core.library

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class CreationsTest {
    @Test fun everyCollageFillsItsSheetOnce() { for (count in Collage.FEWEST..Collage.MOST) { val layouts = Collage.layouts(count); assertTrue(layouts.size >= 2)
        for (cells in layouts) { assertEquals(count, cells.size); assertEquals(1f, cells.fold(0f) { a, c -> a + c.width * c.height }, 1e-4f)
            for (a in cells) { assertTrue(a.x >= 0 && a.y >= 0 && a.x + a.width < 1.0001f && a.y + a.height < 1.0001f && min(a.width, a.height) > 0.1f)
                for (b in cells) if (a !== b) assertTrue(max(0f, min(a.x + a.width, b.x + b.width) - max(a.x, b.x)) * max(0f, min(a.y + a.height, b.y + b.height) - max(a.y, b.y)) < 1e-5f) } } } }
    @Test fun aPlaceIsFilledWithoutStretchingAndKeepsWhatMatters() { for (photo in listOf(0.75f, 1.333f)) for (place in listOf(0.5f, 1f, 2f)) for (zoom in listOf(1f, 2f)) { val part = Collage.part(photo, place, 0.9f, 0.1f, zoom)
        assertEquals(place, part.width * photo / part.height, 1e-3f); assertTrue(part.x >= 0 && part.y >= 0 && part.x + part.width <= 1.0001f && part.y + part.height <= 1.0001f) }
        assertEquals(0.5f to 0.5f, Collage.middle(emptyList())); val (x, y) = Collage.middle(listOf(Cell(0.6f, 0.2f, 0.2f, 0.2f))); assertEquals(0.7f, x, 1e-4f); assertTrue(y in 0.3f..0.4f) }
    @Test fun aFilmMovesWithoutJumpsAndShowsEveryPhoto() { val plan = FilmPlan(List(5) { 0.3f + it * 0.1f to 0.4f }); val seen = HashSet<Int>(); var before: FilmMoment? = null
        for (frame in 0 until plan.frames) { val now = plan.at(frame); seen += now.index; now.next?.let { seen += it }; val last = before; before = now; if (last == null) continue
            assertTrue(now.light in 0f..1f && now.mix in 0f..1f); assertTrue(abs(now.light - last.light) < 0.15f); if (now.index == last.index) assertTrue(abs(now.view.x - last.view.x) < 0.01f)
            // A photo changes places only when it is all that is seen.
            if (now.index != last.index) { assertEquals(last.next, now.index); assertTrue(last.mix > 0.97f); assertTrue(abs(now.view.x - last.nextView!!.x) < 0.01f) } }
        assertEquals(5, seen.size); assertEquals(0f, plan.at(0).light, 1e-4f); assertTrue(plan.at(plan.frames - 1).light < 0.02f); assertTrue(plan.seconds in 12f..15f) }
    @Test fun wordsAreFoundWithoutAccentsAndFromTheirBeginning() { val words = Library.plain("Retrato Natureza e mar Março 2026 João"); assertTrue(Library.finds(words, "joao")); assertTrue(Library.finds(words, "Mar 2026")); assertTrue(Library.finds(words, "retr")); assertFalse(Library.finds(words, "trato")); assertFalse(Library.finds(words, "joao abril")); assertFalse(Library.finds(words, "  ")) }
    @Test fun aPhotoKnowsWhatItWasMadeFrom() { val a = LibraryItem("a", false, 1); val b = LibraryItem("b", false, 2, "improved", source = "a"); val c = LibraryItem("c", false, 3, "edited", source = "b"); val d = LibraryItem("d", false, 4)
        assertEquals(listOf("b", "a"), Library.before(listOf(c, d), listOf(a, b, c, d)).map { it.id }); assertEquals(emptyList<LibraryItem>(), Library.before(listOf(a), listOf(a, b, c, d))); assertEquals("a", Library.root("c", mapOf("c" to "b", "b" to "a"))) }
}
