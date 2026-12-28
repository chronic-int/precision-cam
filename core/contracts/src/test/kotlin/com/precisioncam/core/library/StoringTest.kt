package com.precisioncam.core.library

import com.precisioncam.core.video.VideoFinish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoringTest {
    private fun photo(id: String, tag: String? = null, source: String? = null, liked: Boolean = false, bytes: Long = 1, millis: Long = 1) = LibraryItem(id, false, millis, tag, source = source, liked = liked, bytes = bytes)
    private fun video(id: String, finish: VideoFinish? = null, source: String? = null, liked: Boolean = false, millis: Long = 1, bytes: Long = 1) = LibraryItem(id, true, millis, finish = finish, source = source, liked = liked, bytes = bytes)
    @Test fun onlyWhatAWholeBetterVersionStandsForCanGo() {
        val items = listOf(photo("a"), photo("a+", "improved", "a"), photo("b"), photo("b+", "edited", "b"), photo("c", liked = true), photo("c+", "improved", "c"), photo("d"), photo("e"), photo("e+", "improved", "e"), photo("e#", "edited", "e"))
        assertEquals("An edit can be changed again only while its original is there", listOf("a"), Storing.replaced(items, false).map { it.id })
        val films = listOf(video("v"), video("v+", VideoFinish.STEADY, "v"), video("w"), video("w+", VideoFinish.CUT, "w"), video("x"), video("x+", VideoFinish.SLOW_MOTION, "x"), video("x-", VideoFinish.CUT, "x"), video("y"))
        assertEquals(listOf("v"), Storing.replaced(films, true).map { it.id }); assertTrue(Storing.replaced(films, false).isEmpty())
    }
    @Test fun ageCountsFromTheRecordingAndAnUnknownDateNeverCounts() {
        val now = 100 * Storing.DAY; val items = listOf(video("old", millis = now - 8 * Storing.DAY), video("new", millis = now - 6 * Storing.DAY), video("unknown", millis = 0))
        assertEquals(listOf("old"), Storing.older(items, 7, now).map { it.id })
    }
    @Test fun everyFileIsCountedOnce() {
        val shares = Storing.shares(listOf(photo("a", bytes = 5), photo("b", "improved", bytes = 7), video("c", bytes = 100), video("d", VideoFinish.FILM, bytes = 40), photo("e", bytes = 2).copy(foreign = true)))
        assertEquals(listOf(StoredKind.Kind.RECORDINGS to 100L, StoredKind.Kind.FINISHED_VIDEOS to 40L, StoredKind.Kind.FINISHED_PHOTOS to 7L, StoredKind.Kind.PHOTOS to 5L, StoredKind.Kind.OTHERS to 2L), shares.map { it.kind to it.bytes })
    }
}
