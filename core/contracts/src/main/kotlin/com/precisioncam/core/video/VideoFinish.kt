package com.precisioncam.core.video

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** What the app does with a recording after it is finished. */
enum class VideoFinish { STEADY, TIME_LAPSE, SLOW_MOTION, PANORAMA, /** Made from photos. */ FILM, /** Shortened, silenced or played at another speed by hand. */ CUT }
/** How a recording is steadied. APP gives up a little of the picture's edge, STRONG more of it. */
enum class SteadyChoice { OFF, NORMAL, STRONG }

/** One frame of the finished video: which frames of the recording it shows, and when. */
data class FinishedFrame(/** Frames that are averaged, or the later one of the pair for a frame in between. */ val sources: IntRange,
    /** Place between the source before and this one; 1 is the source itself. */ val part: Float, val timeMicros: Long)

object VideoFinishPolicy {
    /** A steadied copy of a long recording is worth having but not urgent, and costs the most battery. The other kinds are what the owner wanted in the first place. */
    fun canWait(kind: VideoFinish, durationMillis: Long) = kind == VideoFinish.STEADY && durationMillis >= LONG
    private const val LONG = 120_000L
    /** Largest margin on each side that the app's own stabilisation may use. A face at arm's length fills the picture already, so a [selfie] gives up less. */
    fun margin(choice: SteadyChoice, selfie: Boolean = false): Double = (if (selfie) 0.85 else 1.0) * when (choice) { SteadyChoice.OFF -> 0.0; SteadyChoice.NORMAL -> 0.09; SteadyChoice.STRONG -> 0.15 }
    /** A finished time-lapse lasts about half a minute, whatever was recorded. Short recordings stay slow enough to follow. */
    fun lapseSpeed(durationMillis: Long): Int = SPEEDS.firstOrNull { durationMillis / 1000.0 / it <= 32 } ?: SPEEDS.last()
    /** From here on only the frames that stand on their own are read, one per second, which makes an hour as quick as a few minutes. */
    fun keyFramesOnly(speed: Int) = speed >= 30
    /** [times] are those of the frames that are read. Up to [AVERAGED] frames melt into one, which removes noise and gives movement a natural blur. */
    fun lapse(times: LongArray, speed: Int): List<FinishedFrame> {
        require(speed >= 2); if (times.isEmpty()) return emptyList()
        val frame = 1_000_000L / 30; val list = mutableListOf<FinishedFrame>(); var from = 0; var at = 0
        while (from < times.size) { val end = times[0] + (at + 1).toLong() * frame * speed; var until = from; while (until < times.size && times[until] < end) until++
            // A gap in the recording must not leave a gap in the film.
            if (until > from) { list += FinishedFrame(from..minOf(until - 1, from + AVERAGED - 1), 1f, list.size * frame); from = until }
            at++ }
        return list
    }
    /** [slower] times as long at 30 frames per second, with frames calculated in between where the recording has none. */
    fun slow(times: LongArray, slower: Int): List<FinishedFrame> {
        require(slower >= 1); if (times.size < 2) return times.indices.map { FinishedFrame(it..it, 1f, times[it] - times[0]) }
        val frame = 1_000_000.0 / 30; val length = (times.last() - times[0]).toDouble() * slower; val list = mutableListOf<FinishedFrame>(); var next = 1; var n = 0
        while (n * frame <= length + 1) { val source = times[0] + n * frame / slower; while (next < times.size - 1 && times[next] < source) next++
            val gap = (times[next] - times[next - 1]).coerceAtLeast(1); val part = ((source - times[next - 1]) / gap).toFloat().coerceIn(0f, 1f)
            // A frame that is almost there is shown as it is, because a real one is always sharper.
            list += when { part < 0.12f -> FinishedFrame(next - 1..next - 1, 1f, (n * frame).toLong()); part > 0.88f -> FinishedFrame(next..next, 1f, (n * frame).toLong()); else -> FinishedFrame(next..next, part, (n * frame).toLong()) }
            n++ }
        return list
    }
    /** How much slower a recording may be played. Fast recordings need no invented frames; for others doubling them is convincing, more is not. */
    fun slower(framesPerSecond: Double): Int = (if (framesPerSecond >= 90) framesPerSecond / 30 else framesPerSecond * 2 / 30).roundToInt().coerceIn(2, 8)
    /**
     * Where a calculated frame before each frame would convince. While the hand swings, or a person and the room behind them move apart, it
     * would show torn edges and double outlines; there the recording's own frames are better. Short calm moments are left out too.
     */
    fun calm(scenery: List<FrameMotion>, person: List<FrameMotion?>): BooleanArray {
        val n = scenery.size; val rough = BooleanArray(n) { i -> val m = scenery[i]; val p = person.getOrNull(i); m.trust < 0.3 || hypot(m.x, m.y) > 0.02 || p != null && hypot(p.x - m.x, p.y - m.y) > 0.005 }
        val calm = BooleanArray(n) { i -> (maxOf(0, i - 6)..minOf(n - 1, i + 6)).none { rough[it] && it > 0 } }; var from = 0
        while (from < n) { if (!calm[from]) { from++; continue }; var until = from; while (until < n && calm[until]) until++; if (until - from < 30 && until - from < n) calm.fill(false, from, until); from = until }
        return calm
    }
    /** Every frame at its own time. With [smooth], one more is calculated in the middle of every gap that is too long for 60 a second. */
    fun steady(times: LongArray, smooth: Boolean = false, calm: BooleanArray? = null): List<FinishedFrame> = buildList(times.size * if (smooth) 2 else 1) { for (i in times.indices) {
        // After a pause there is nothing that could lie in between.
        if (smooth && i > 0 && calm?.get(i) != false && times[i] - times[i - 1] in 25_000L..75_000L) add(FinishedFrame(i..i, 0.5f, (times[i] + times[i - 1]) / 2 - times[0]))
        add(FinishedFrame(i..i, 1f, times[i] - times[0])) } }
    /** Frames per second of a recording, from the middle of all intervals, so that a pause or a slow start does not count. */
    fun rate(times: LongArray): Double { if (times.size < 2) return 30.0; val gaps = LongArray(times.size - 1) { times[it + 1] - times[it] }; gaps.sort(); return 1_000_000.0 / gaps[gaps.size / 2].coerceAtLeast(1) }
    /** Whether a recording is worth steadying at all. */
    fun moved(plan: SteadyPlan) = plan.margin > 0 && abs(plan.before) > SteadyPath.STILL
    val SPEEDS = listOf(5, 10, 15, 30, 60, 120, 240)
    const val AVERAGED = 8
}
