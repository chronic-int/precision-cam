package com.precisioncam.core.performance

/**
 * How long work will still take, from how far it came lately. It says nothing until it knows enough, because a number that
 * jumps about is worse than none, and it forgets the pace of a phone that has meanwhile become warmer or busier.
 */
class TimeLeft(private val window: Long = 20_000, private val least: Long = 3_000) {
    private val seen = ArrayDeque<Pair<Long, Float>>()
    private var said: Double? = null
    fun next(nowMillis: Long, progress: Float): Long? {
        if (seen.isNotEmpty() && (progress < seen.last().second || nowMillis < seen.last().first)) { seen.clear(); said = null }
        seen += nowMillis to progress.coerceIn(0f, 1f)
        while (seen.size > 2 && nowMillis - seen[1].first >= window) seen.removeFirst()
        val span = nowMillis - seen.first().first; val way = seen.last().second - seen.first().second
        if (span < least || way < 0.01f) return said?.toLong()
        val found = (1 - seen.last().second) / way.toDouble() * span; val before = said
        return (if (before == null) found else before + (found - before) * 0.3).also { said = it }.toLong()
    }
}
