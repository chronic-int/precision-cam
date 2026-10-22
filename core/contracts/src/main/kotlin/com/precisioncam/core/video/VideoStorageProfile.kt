package com.precisioncam.core.video

/** Fixed stages only: no tokens, paths, media content or device identifiers. */
enum class VideoStorageStage { PRIVATE_SYNC, PRIVATE_INSPECTION, SOURCE_HASH, COPY_AND_SYNC, READBACK_HASH, DESTINATION_INSPECTION, PROVIDER_COMMIT, JOURNAL_ACK, ORIGINAL_CLEANUP }
data class StorageStageTiming(val calls: Int, val elapsedMillis: Double?)
data class VideoStorageProfile(val totalMillis: Double?, val stages: Map<VideoStorageStage, StorageStageTiming>,
    val durableAcknowledgementNanos: Long? = null)

/** One worker operation, monotonic clock supplied by Android. Failed work is timed too. */
class VideoStorageRecorder(private val clock: () -> Long) {
    private val started = clock()
    private val stages = linkedMapOf<VideoStorageStage, StorageStageTiming>()
    private var acknowledged: Long? = null
    fun <T> measure(stage: VideoStorageStage, action: () -> T): T {
        val before = clock()
        try { return action() } finally {
            val duration = interval(before, clock())
            val old = stages[stage]
            stages[stage] = StorageStageTiming((old?.calls ?: 0) + 1,
                if (old == null) duration else if (old.elapsedMillis != null && duration != null) old.elapsedMillis + duration else null)
        }
    }
    fun acknowledge() { acknowledged = clock().takeIf { it >= started && started >= 0 } }
    fun snapshot() = VideoStorageProfile(interval(started, clock()), stages.toMap(), acknowledged)
    private fun interval(start: Long, end: Long): Double? =
        if (start >= 0 && end >= start) (end - start) / 1_000_000.0 else null
}
