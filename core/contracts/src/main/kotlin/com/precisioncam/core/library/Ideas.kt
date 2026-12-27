package com.precisioncam.core.library

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max

enum class IdeaKind { /** A day, or days in a row, with far more photos than usual. */ EVENT, /** Two named people on the same photos. */ TOGETHER, /** The best of a month that is over. */ MONTH, /** The same days of an earlier year. */ YEARS_AGO }
/** An album that the app proposes. [key] stays the same as photos are added, so that an answer is remembered. Newest item first. */
data class Idea(val kind: IdeaKind, val key: String, val items: List<LibraryItem>, /** The most frequent named person of an event, or the two who are together. */ val people: List<Int> = emptyList(), val scene: Scene? = null, val years: Int = 0, /** An event that began in the evening. */ val evening: Boolean = false) {
    val from: Long get() = items.last().millis; val to: Long get() = items.first().millis
}
/** What a small copy of a photo looks like: [bits] are alike for photos that are, and [sharp] is larger the more detail there is. */
data class Look(val bits: Long, val sharp: Float)

/** Finds albums worth proposing, and photos that say the same as the one beside them. Only times and what the phone recognised itself are used. */
object Ideas {
    /** [items] are what the library shows, [named] the people who have a name, [answered] the keys that were accepted or refused. */
    fun of(items: List<LibraryItem>, named: Set<Int>, own: List<OwnAlbum>, answered: Set<String>, now: Long, zone: TimeZone = TimeZone.getDefault(), most: Int = 8): List<Idea> {
        val usable = items.filter { it.tag !in LEFT_OUT && Scene.SCREENS !in it.scenes && it.millis <= now }.sortedByDescending { it.millis }
        val all = events(usable, named, now, zone) + together(usable, named) + months(usable, now, zone) + yearsAgo(usable, now, zone); val albums = own.map { it.items.toHashSet() }
        return all.filter { idea -> idea.key !in answered && albums.none { album -> idea.items.count { it.id in album || it.source in album } >= idea.items.size * 0.7 } }.take(most)
    }
    private fun events(items: List<LibraryItem>, named: Set<Int>, now: Long, zone: TimeZone): List<Idea> {
        // A night out belongs to the day on which it began.
        val days = items.groupBy { day(it.millis - DAWN, zone) }.toSortedMap(); if (days.isEmpty()) return emptyList()
        val usual = days.values.map { it.size }.sorted().let { it[(it.size - 1) / 2] }; val much = if (days.size < 4) FEWEST else max(FEWEST, usual * 2)
        val rows = ArrayList<MutableList<Long>>(); for ((day, list) in days) if (list.size >= much) { val last = rows.lastOrNull(); if (last != null && day - last.last() == 1L && last.size < 14) last += day else rows += mutableListOf(day) }
        return rows.asReversed().map { row -> row.flatMap { days.getValue(it) }.sortedByDescending { it.millis } to row }.filter { (list, _) -> now - list.first().millis > REST }.map { (list, row) ->
            val who = named.associateWith { one -> list.count { one in it.people } }.maxByOrNull { it.value }?.takeIf { it.value * 2 >= list.size }?.key; val scene = Scene.entries.associateWith { one -> list.count { one in it.scenes } }.maxByOrNull { it.value }?.takeIf { it.value * 2 >= list.size }?.key
            Idea(IdeaKind.EVENT, "event:${row.first()}", list, listOfNotNull(who), scene, evening = row.size == 1 && hour(list.last().millis, zone).let { it >= 18 || it < 4 }) }
    }
    private fun together(items: List<LibraryItem>, named: Set<Int>): List<Idea> { val list = named.sorted()
        return list.flatMapIndexed { at, one -> list.drop(at + 1).map { other -> Idea(IdeaKind.TOGETHER, "together:$one:$other", items.filter { one in it.people && other in it.people }, listOf(one, other)) } }.filter { it.items.size >= 5 }.sortedByDescending { it.items.size }.take(3) }
    private fun months(items: List<LibraryItem>, now: Long, zone: TimeZone): List<Idea> { val calendar = Calendar.getInstance(zone); fun month(millis: Long): Int { calendar.timeInMillis = millis; return calendar.get(Calendar.YEAR) * 12 + calendar.get(Calendar.MONTH) }
        val today = month(now); return items.groupBy { month(it.millis) }.filter { (month, list) -> month < today && list.size >= 20 }.toSortedMap(reverseOrder()).entries.take(2).map { (month, list) -> Idea(IdeaKind.MONTH, "month:$month", best(list)) } }
    /** Up to 24, and never many of the same hour. */
    private fun best(items: List<LibraryItem>): List<LibraryItem> { fun worth(item: LibraryItem) = (if (item.liked) 4 else 0) + (if (item.faces > 0) 2 else 0) + (if (item.improved) 1 else 0) + if (item.scenes.isNotEmpty()) 1 else 0
        val hours = HashMap<Long, Int>(); val chosen = HashSet<String>(); for (item in items.sortedByDescending(::worth)) { val hour = item.millis / 3_600_000; val had = hours[hour] ?: 0; if (chosen.size < 24 && (had < 3 || item.liked)) { hours[hour] = had + 1; chosen += item.id } }
        return items.filter { it.id in chosen } }
    private fun yearsAgo(items: List<LibraryItem>, now: Long, zone: TimeZone): List<Idea> = (1..20).mapNotNull { years -> val then = Calendar.getInstance(zone).apply { timeInMillis = now; add(Calendar.YEAR, -years) }.timeInMillis
        val list = items.filter { abs(it.millis - then) <= 3 * DAY }; if (list.size < 4) null else Idea(IdeaKind.YEARS_AGO, "ago:$years:${day(then, zone) / 7}", list, years = years) }.take(2)

    /** Photos taken one right after the other that show the same, each group with the best one first. */
    fun alike(items: List<LibraryItem>, look: (LibraryItem) -> Look?): List<List<LibraryItem>> {
        val groups = ArrayList<MutableList<Pair<LibraryItem, Look>>>()
        for (item in items.filter { !it.video && it.tag !in LEFT_OUT && it.tag != "raw" }.sortedBy { it.millis }) { val seen = look(item) ?: continue; val group = groups.lastOrNull(); val (first, how) = group?.first() ?: (null to null)
            if (first != null && item.millis - group!!.last().first.millis <= 20_000 && (item.faces > 0) == (first.faces > 0) && java.lang.Long.bitCount(seen.bits xor how!!.bits) <= 10) group += item to seen else groups += mutableListOf(item to seen) }
        return groups.filter { it.size > 1 }.map { group -> group.sortedWith(compareByDescending<Pair<LibraryItem, Look>> { it.first.liked }.thenByDescending { it.second.sharp * if (it.first.improved) 1.1f else 1f }).map { it.first } }.asReversed()
    }
    /** What could go: everything in a group but its best one, and nothing that the owner likes or has put into an album. */
    fun spare(groups: List<List<LibraryItem>>, own: List<OwnAlbum>): List<LibraryItem> { val kept = own.flatMapTo(HashSet()) { it.items }; return groups.flatMap { it.drop(1) }.filterNot { it.liked || it.id in kept || it.source in kept } }
    /** Eight rows of nine places: each bit says whether it becomes lighter to the right. */
    fun look(still: Still): Look { val part = still.part(0f, 0f, still.width.toFloat(), still.height.toFloat(), 9, 8)
        fun grey(x: Int, y: Int): Float { val at = (y * 9 + x) * 3; return part[at] * 0.3f + part[at + 1] * 0.59f + part[at + 2] * 0.11f }
        var bits = 0L; for (y in 0 until 8) for (x in 0 until 8) { bits = bits shl 1; if (grey(x + 1, y) > grey(x, y)) bits = bits or 1L }
        var sum = 0.0; var count = 0; val p = still.pixels; val w = still.width; fun g(i: Int) = p[i] shr 8 and 255
        for (y in 1 until still.height - 1 step 3) for (x in 1 until w - 1 step 3) { val at = y * w + x; sum += abs(4 * g(at) - g(at - 1) - g(at + 1) - g(at - w) - g(at + w)); count++ }
        return Look(bits, if (count == 0) 0f else (sum / count).toFloat()) }

    private fun day(millis: Long, zone: TimeZone) = Math.floorDiv(millis + zone.getOffset(millis), DAY)
    private fun hour(millis: Long, zone: TimeZone) = (Math.floorMod(millis + zone.getOffset(millis), DAY) / 3_600_000).toInt()
    private const val DAY = 86_400_000L; private const val DAWN = 4 * 3_600_000L; /** Nothing is proposed while it still goes on. */ private const val REST = 2 * 3_600_000L; private const val FEWEST = 8
    private val LEFT_OUT = setOf("document", "collage")
}
