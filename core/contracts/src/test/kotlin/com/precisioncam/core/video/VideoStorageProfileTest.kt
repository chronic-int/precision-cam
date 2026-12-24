package com.precisioncam.core.video

import org.junit.Assert.*
import org.junit.Test

class VideoStorageProfileTest {
    @Test fun repeatedStagesAccumulateAndFailuresRemainMeasured() {
        var now = 0L; val trace = VideoStorageRecorder { now }
        trace.measure(VideoStorageStage.PRIVATE_INSPECTION) { now += 2_000_000 }
        runCatching { trace.measure(VideoStorageStage.PRIVATE_INSPECTION) { now += 3_000_000; error("fixture") } }
        val stage = trace.snapshot().stages.getValue(VideoStorageStage.PRIVATE_INSPECTION)
        assertEquals(2, stage.calls); assertEquals(5.0, stage.elapsedMillis!!, 0.0)
        assertNull(trace.snapshot().durableAcknowledgementNanos)
        trace.acknowledge(); assertEquals(now, trace.snapshot().durableAcknowledgementNanos)
    }
    @Test fun unknownOrBackwardsClockIsNeverReportedAsZeroOrSuccess() {
        var now = 5L; val trace = VideoStorageRecorder { now }
        trace.measure(VideoStorageStage.COPY_AND_SYNC) { now = 4 }
        assertNull(trace.snapshot().totalMillis)
        assertNull(trace.snapshot().stages.getValue(VideoStorageStage.COPY_AND_SYNC).elapsedMillis)
        trace.acknowledge(); assertNull(trace.snapshot().durableAcknowledgementNanos)
    }
    @Test fun snapshotsDoNotChangeWhenMoreWorkIsRecorded() {
        var now = 0L; val trace = VideoStorageRecorder { now }; val before = trace.snapshot()
        trace.measure(VideoStorageStage.PRIVATE_SYNC) { now = Long.MAX_VALUE }
        assertTrue(before.stages.isEmpty()); assertTrue(trace.snapshot().totalMillis!!.isFinite())
    }
}
