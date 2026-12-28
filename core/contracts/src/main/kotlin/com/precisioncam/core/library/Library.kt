package com.precisioncam.core.library

import com.precisioncam.core.video.VideoFinish
import java.util.Calendar
import java.util.TimeZone

/** One photo or video of this app. [source] is what it was made from, [tag] and [finish] say which mode or step made it. */
data class LibraryItem(val id: String, val video: Boolean, val millis: Long, val tag: String? = null, val finish: VideoFinish? = null, val source: String? = null,
    val liked: Boolean = false, val selfie: Boolean = false, val lengthMillis: Long = 0,
    /** What the app recognised in it, see [Recognizer]. [faces] also counts people nobody has a group for. */ val scenes: Set<Scene> = emptySet(), val people: Set<Int> = emptySet(), val faces: Int = 0,
    val bytes: Long = 0, val name: String = "", /** Not made by this app; seen only because the owner wanted the whole phone here. */ val foreign: Boolean = false) {
    /** Something was done to it after the exposure. A photo exactly as the phone gave it, and a bare recording, are not. */
    val improved: Boolean get() = if (foreign) false else if (video) finish != null else tag !in PLAIN
    private companion object { val PLAIN = setOf(null, "single", "sensor", "raw", "shared", "still") }
}

/** Albums that fill themselves. The first four hold everything, each photo and video in exactly one of them. */
enum class Album(val main: Boolean = false) {
    IMPROVED_PHOTOS(true), PLAIN_PHOTOS(true), IMPROVED_VIDEOS(true), PLAIN_VIDEOS(true),
    LIKED, SELFIES, PORTRAIT, NIGHT, MACRO, DOCUMENT, PANORAMA, RAW, EDITED, COLLAGE, GROUPS, SLOW_MOTION, TIME_LAPSE, FILM, CUT_VIDEOS, SHARED, OTHERS;

    fun holds(item: LibraryItem): Boolean = when (this) {
        OTHERS -> item.foreign; IMPROVED_PHOTOS -> !item.video && item.improved; PLAIN_PHOTOS -> !item.video && !item.improved && !item.foreign
        IMPROVED_VIDEOS -> item.video && item.improved; PLAIN_VIDEOS -> item.video && !item.improved && !item.foreign
        LIKED -> item.liked; SELFIES -> item.selfie
        PORTRAIT -> item.tag == "portrait"; NIGHT -> item.tag == "night"; MACRO -> item.tag == "macro"; DOCUMENT -> item.tag == "document"
        PANORAMA -> item.tag == "panorama"; RAW -> item.tag == "raw"; EDITED -> item.tag == "edited"; COLLAGE -> item.tag == "collage"; GROUPS -> item.faces >= 3; FILM -> item.finish == VideoFinish.FILM; CUT_VIDEOS -> item.finish == VideoFinish.CUT; SHARED -> item.tag == "shared"
        SLOW_MOTION -> item.finish == VideoFinish.SLOW_MOTION; TIME_LAPSE -> item.finish == VideoFinish.TIME_LAPSE
    }
}
enum class LibraryFilter { ALL, PHOTOS, VIDEOS, LIKED, IMPROVED, PEOPLE, SELFIES; fun shows(item: LibraryItem) = when (this) { ALL -> true; PHOTOS -> !item.video; VIDEOS -> item.video; LIKED -> item.liked; IMPROVED -> item.improved; PEOPLE -> item.faces > 0; SELFIES -> item.selfie } }
/** An album that the owner made. [items] holds what was put into it, in that order. */
data class OwnAlbum(val id: Int, val name: String, val items: List<String>)
enum class LibrarySpan { YEARS, MONTHS, ALL }
/** Everything of one year, month or day, newest first. */
data class LibraryPeriod(val millis: Long, val items: List<LibraryItem>) { val cover: LibraryItem get() = Library.cover(items) }

object Library {
    /** The step that made a photo stands at the end of its file name, also after Android has numbered a name that existed twice. */
    fun tag(fileName: String): String? = PHOTO.matchEntire(fileName)?.groupValues?.get(1)?.takeIf { it.isNotEmpty() }
    fun finish(fileName: String): VideoFinish? = VIDEO.matchEntire(fileName)?.groupValues?.get(1)?.let { name -> VideoFinish.entries.firstOrNull { it.name == name } }
    /** Newest first. What was made from something stands where that stands, however long the work took. */
    fun arrange(items: List<LibraryItem>): List<LibraryItem> {
        val known = items.associateBy { it.id }
        fun time(item: LibraryItem): Long { var now = item; var steps = 0; while (steps++ < 8) now = now.source?.let(known::get) ?: break; return now.millis }
        fun depth(item: LibraryItem): Int { var now = item; var steps = 0; while (steps < 8) { now = now.source?.let(known::get) ?: break; steps++ }; return steps }
        return items.map { Triple(it.copy(millis = time(it)), depth(it), it.millis) }.sortedWith(compareByDescending<Triple<LibraryItem, Int, Long>> { it.first.millis }.thenByDescending { it.second }.thenByDescending { it.third }).map { it.first }
    }
    /** Leaves out what a better version of itself stands for. Nothing is lost: the albums of plain photos and videos still show it. */
    fun front(items: List<LibraryItem>): List<LibraryItem> { val replaced = items.mapNotNullTo(HashSet()) { it.source }; return items.filterNot { it.id in replaced } }
    /** The first of all the pictures that [id] was made from, as far as they are still there. */
    fun root(id: String, sources: Map<String, String>): String { var now = id; var steps = 0; while (steps++ < 8) now = sources[now] ?: break; return now }
    /** Everything that [chosen] was made from, for deleting a photo together with its original. */
    fun before(chosen: List<LibraryItem>, all: List<LibraryItem>): List<LibraryItem> { val known = all.associateBy { it.id }; val found = LinkedHashMap<String, LibraryItem>()
        for (item in chosen) { var now = item; var steps = 0; while (steps++ < 8) { now = now.source?.let(known::get) ?: break; found[now.id] = now } }; for (item in chosen) found.remove(item.id); return found.values.toList() }
    /** Small letters without accents, so that nobody has to type them. */
    fun plain(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(MARKS, "").lowercase()
    /** True when every word that was typed begins one of [words], which are [plain] and stand between spaces. */
    fun finds(words: String, typed: String): Boolean { val list = plain(typed).split(' ', ',').filter { it.isNotBlank() }; return list.isNotEmpty() && list.all { words.startsWith(it) || " $it" in words } }
    /** What deserves to stand for the others: what the owner likes, then a finished photo, then whatever is newest. */
    fun cover(items: List<LibraryItem>): LibraryItem = items.firstOrNull { it.liked } ?: items.firstOrNull { !it.video && it.improved && it.tag != "document" } ?: items.first()
    fun years(items: List<LibraryItem>, zone: TimeZone = TimeZone.getDefault()) = split(items, zone) { it.get(Calendar.YEAR) }
    fun months(items: List<LibraryItem>, zone: TimeZone = TimeZone.getDefault()) = split(items, zone) { it.get(Calendar.YEAR) * 12 + it.get(Calendar.MONTH) }
    fun days(items: List<LibraryItem>, zone: TimeZone = TimeZone.getDefault()) = split(items, zone) { it.get(Calendar.YEAR) * 1_000 + it.get(Calendar.DAY_OF_YEAR) }
    private fun split(items: List<LibraryItem>, zone: TimeZone, key: (Calendar) -> Int): List<LibraryPeriod> { val calendar = Calendar.getInstance(zone)
        return items.groupBy { calendar.timeInMillis = it.millis; key(calendar) }.values.map { LibraryPeriod(it.first().millis, it) } }
    private val MARKS = Regex("\\p{Mn}+")
    private val PHOTO = Regex("PC(?:LAB)?_\\d{8}_\\d{6}_\\d{3}_[0-9a-f]{32}(?:_([a-z]{1,12}))?(?: ?\\(\\d+\\))?\\.jpe?g")
    private val VIDEO = Regex("PCVID_(?:LAB_)?[0-9a-f-]{36}(?:_([A-Z_]+))?(?: ?\\(\\d+\\))?\\.mp4")
}
