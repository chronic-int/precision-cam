package com.precisioncam.core.performance

data class FrameDeliverySnapshot(val samples: Int, val rejected: Int, val p95DispatchLagNanos: Long?,
    val maxCallbackGapNanos: Long?, val cpuDuringMaxGapNanos: Long?, val dispatchLagAtMaxGapNanos: Long?)

/** Correlated callback observations, not rendered-frame timing or a diagnosis of a stall's cause. */
class FrameDelivery(private val capacity: Int = 240) {
    init { require(capacity in 2..4096) }
    private val lags = LongArray(capacity)
    private var count = 0; private var index = 0; private var rejected = 0
    private var lastWall: Long? = null; private var lastCpu: Long? = null
    private var maxGap: Long? = null; private var cpuAtMax: Long? = null; private var lagAtMax: Long? = null
    @Synchronized fun reset() { count = 0; index = 0; rejected = 0; lastWall = null; lastCpu = null; maxGap = null; cpuAtMax = null; lagAtMax = null }
    @Synchronized fun observe(wallNanos: Long, frameTimeNanos: Long, callbackNanoTime: Long, threadCpuNanos: Long) {
        // Frame time and callbackNanoTime share nanoTime; elapsedRealtime is used only for wall gaps.
        if (wallNanos <= 0 || frameTimeNanos < 0 || callbackNanoTime < frameTimeNanos ||
            (lastWall != null && wallNanos <= lastWall!!)) { if (rejected < Int.MAX_VALUE) rejected++; return }
        val lag = callbackNanoTime - frameTimeNanos
        lags[index] = lag; index = (index + 1) % capacity; count = minOf(count + 1, capacity)
        lastWall?.let { previous ->
            val gap = wallNanos - previous
            if (maxGap == null || gap > maxGap!!) {
                maxGap = gap; lagAtMax = lag
                cpuAtMax = lastCpu?.takeIf { it >= 0 && threadCpuNanos >= it }?.let { threadCpuNanos - it }
            }
        }
        lastWall = wallNanos; lastCpu = threadCpuNanos.takeIf { it >= 0 }
    }
    @Synchronized fun snapshot(): FrameDeliverySnapshot {
        val p95 = if (count == 0) null else lags.copyOf(count).sorted()[(count * 95 + 99) / 100 - 1]
        return FrameDeliverySnapshot(count, rejected, p95, maxGap, cpuAtMax, lagAtMax)
    }
}
