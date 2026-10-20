package com.precisioncam.core.performance

/** Interval observations, not FPS guarantees or a claim that a camera buffer was displayed. */
data class CadenceSnapshot(val intervals: Int, val rejectedTimestamps: Int, val medianNanos: Long?, val p95Nanos: Long?, val maxNanos: Long?)
class FrameCadence(private val capacity: Int = 240) {
    init { require(capacity in 2..4096) }
    private val intervals = LongArray(capacity)
    private var count = 0
    private var index = 0
    private var previous: Long? = null
    private var rejected = 0
    @Synchronized fun reset() { count = 0; index = 0; previous = null; rejected = 0 }
    @Synchronized fun observe(nanos: Long) {
        val before = previous
        if (nanos <= 0 || (before != null && nanos <= before)) { if (rejected < Int.MAX_VALUE) rejected++; return }
        previous = nanos
        if (before == null) return
        intervals[index] = nanos - before
        index = (index + 1) % capacity
        count = minOf(count + 1, capacity)
    }
    @Synchronized fun snapshot(): CadenceSnapshot {
        if (count == 0) return CadenceSnapshot(0, rejected, null, null, null)
        val ordered = intervals.copyOf(count).sorted()
        return CadenceSnapshot(count, rejected, ordered[(count - 1) / 2], ordered[(count * 95 + 99) / 100 - 1], ordered.last())
    }
}
