package com.precisioncam.core.camera

import kotlin.math.abs
import kotlin.math.max

/** What the lens is doing, from Android's own focus mode and state numbers. */
enum class FocusPhase {
    /** Nothing to wait for: no moving lens, a manual distance, or a phone that does not say. */ SETTLED,
    SEARCHING, FOCUSED,
    /** The phone finished its search without a sharp picture. */ MISSED;
    companion object {
        fun of(mode: Int?, state: Int?): FocusPhase = when {
            mode == null || state == null || mode == 0 || mode == 5 -> SETTLED
            state == 1 || state == 3 -> SEARCHING
            state == 2 || state == 4 -> FOCUSED
            state == 5 || state == 6 -> MISSED
            else -> SETTLED
        }
    }
}
/** A photograph taken while the lens moves is blurred for good, but no camera may make its owner wait for long. */
object ShutterFocus {
    enum class Step { SHOOT, WAIT, SWEEP }
    const val SEARCH_MILLIS = 700L
    const val SWEEP_MILLIS = 1_300L
    fun step(phase: FocusPhase, waitedMillis: Long, swept: Boolean): Step = when (phase) {
        FocusPhase.SETTLED, FocusPhase.FOCUSED -> Step.SHOOT
        FocusPhase.SEARCHING -> if (waitedMillis < if (swept) SWEEP_MILLIS else SEARCH_MILLIS) Step.WAIT else Step.SHOOT
        FocusPhase.MISSED -> if (swept) Step.SHOOT else Step.SWEEP
    }
}
/** A rectangle on the sensor. */
data class SubjectBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    init { require(right > left && bottom > top) }
    val width get() = right - left; val height get() = bottom - top
}
/**
 * Decides when focus and light follow a face. Every change makes the phone measure again, so small movements and
 * faces that vanish for a moment are ignored. Not thread safe.
 */
class FaceFollower {
    sealed interface Change { data class Follow(val face: SubjectBox) : Change; data object Release : Change }
    private var current: SubjectBox? = null
    private var changedAt = Long.MIN_VALUE / 2
    private var seenAt = 0L
    fun reset() { current = null; changedAt = Long.MIN_VALUE / 2 }
    fun seen(faces: List<SubjectBox>, nowMillis: Long): Change? {
        val old = current; val face = faces.maxByOrNull { it.width.toLong() * it.height }
        if (face == null) {
            if (old == null || nowMillis - seenAt < LOST_MILLIS) return null
            current = null; changedAt = nowMillis; return Change.Release
        }
        seenAt = nowMillis
        if (old != null) {
            val moved = max(abs(face.left + face.right - old.left - old.right) / 2, abs(face.top + face.bottom - old.top - old.bottom) / 2)
            val resized = abs(face.width - old.width)
            if (nowMillis - changedAt < CALM_MILLIS || moved * 4 < old.width && resized * 3 < old.width) return null
        }
        current = face; changedAt = nowMillis; return Change.Follow(face)
    }
    private companion object { const val CALM_MILLIS = 400L; const val LOST_MILLIS = 1_000L }
}
