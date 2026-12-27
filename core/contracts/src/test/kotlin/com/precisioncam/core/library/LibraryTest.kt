package com.precisioncam.core.library

import com.precisioncam.core.video.VideoFinish
import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class LibraryTest {
    private val token = "0123456789abcdef0123456789abcdef"; private val film = "01234567-89ab-cdef-0123-456789abcdef"; private val zone = TimeZone.getTimeZone("Africa/Maputo")
    @Test fun theFileNameTellsWhatMadeIt() {
        assertEquals("portrait", Library.tag("PCLAB_20261227_101112_123_${token}_portrait.jpg")); assertEquals("night", Library.tag("PC_20261227_101112_123_${token}_night (2).jpg"))
        assertNull(Library.tag("PCLAB_20261227_101112_123_$token.jpg")); assertNull(Library.tag("holiday_portrait.jpg"))
        assertEquals(VideoFinish.TIME_LAPSE, Library.finish("PCVID_LAB_${film}_TIME_LAPSE.mp4")); assertEquals(VideoFinish.STEADY, Library.finish("PCVID_${film}_STEADY.mp4")); assertNull(Library.finish("PCVID_LAB_$film.mp4"))
    }
    @Test fun everythingIsInExactlyOneMainAlbum() {
        val items = listOf(null, "single", "sensor", "raw", "improved", "burst", "night", "portrait", "merged", "edited", "macro", "document", "panorama").map { LibraryItem("$it", false, 0, it) } + LibraryItem("v", true, 0) + VideoFinish.entries.map { LibraryItem("v$it", true, 0, finish = it) }
        for (item in items) assertEquals("$item", 1, Album.entries.count { it.main && it.holds(item) })
        assertEquals(listOf("null", "single", "sensor", "raw"), items.filter(Album.PLAIN_PHOTOS::holds).map { it.id }); assertEquals(listOf("v"), items.filter(Album.PLAIN_VIDEOS::holds).map { it.id })
    }
    @Test fun aFinishedVideoStandsWhereItsRecordingStands() {
        val items = listOf(LibraryItem("recording", true, 1_000), LibraryItem("photo", false, 2_000), LibraryItem("steady", true, 9_000, finish = VideoFinish.STEADY, source = "recording"), LibraryItem("alone", true, 500, finish = VideoFinish.SLOW_MOTION, source = "deleted"))
        val arranged = Library.arrange(items); assertEquals(listOf("photo", "steady", "recording", "alone"), arranged.map { it.id }); assertEquals(1_000, arranged[1].millis)
        assertEquals(listOf("photo", "steady", "alone"), Library.front(arranged).map { it.id })
        // Without the better version the original is back.
        assertEquals(listOf("photo", "recording", "alone"), Library.front(arranged.filterNot { it.id == "steady" }).map { it.id })
    }
    @Test fun aChainShowsOnlyItsEndAndACircleDoesNotHang() {
        val chain = listOf(LibraryItem("a", false, 5), LibraryItem("b", false, 7, "improved", source = "a"), LibraryItem("c", false, 9, "edited", source = "b"))
        assertEquals(listOf("c", "b", "a"), Library.arrange(chain).map { it.id }); assertEquals(listOf("c"), Library.front(Library.arrange(chain)).map { it.id })
        assertEquals(2, Library.arrange(listOf(LibraryItem("x", false, 1, source = "y"), LibraryItem("y", false, 2, source = "x"))).size)
    }
    @Test fun daysFollowTheOwnersClock() {
        // 23:30 and 00:30 in Maputo, which are the same day in Greenwich.
        val evening = 1_798_407_000_000L; val items = Library.arrange(listOf(LibraryItem("evening", false, evening), LibraryItem("night", false, evening + 3_600_000), LibraryItem("later", false, evening + 7_200_000, "night", liked = true)))
        val days = Library.days(items, zone); assertEquals(listOf(listOf("later", "night"), listOf("evening")), days.map { day -> day.items.map { it.id } }); assertEquals("later", days[0].cover.id)
        assertEquals(1, Library.months(items, zone).size); assertEquals(1, Library.years(items, zone).size); assertEquals(1, Library.days(items, TimeZone.getTimeZone("UTC")).size)
    }
}
