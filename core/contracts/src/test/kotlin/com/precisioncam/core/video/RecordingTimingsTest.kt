package com.precisioncam.core.video

import org.junit.Assert.*
import org.junit.Test

class RecordingTimingsTest {
    @Test fun workerQueueRepositoryInventoryDeliveryAndComposeAreIndependent() {
        val t = RecordingTimings(0, publicationNanos = 4_000_000, storageQueuedNanos = 1_000_000,
            storageStartedNanos = 2_000_000, repositoryCompletedNanos = 5_000_000,
            inventoryCompletedNanos = 8_000_000, storageResultNanos = 9_000_000, savedCompositionNanos = 10_000_000)
        assertEquals(1.0, t.storageQueueMillis!!, 0.0); assertEquals(3.0, t.repositoryMillis!!, 0.0)
        assertEquals(3.0, t.retainedInventoryMillis!!, 0.0); assertEquals(1.0, t.mainDeliveryMillis!!, 0.0)
        assertEquals(6.0, t.acknowledgementToCompositionMillis!!, 0.0)
        assertNull(t.copy(publicationNanos = null).acknowledgementToCompositionMillis)
    }
    @Test fun cancelledAndUnpublishedWorkCannotInventStartOrPublicationMeasurements() {
        val cancelled = RecordingTimings(100, stopRequestNanos = 200, storageResultNanos = 300)
        assertNull(cancelled.requestToStartMillis)
        assertNull(cancelled.stopToFinalizeMillis)
        assertNull(cancelled.finalizeToStorageResultMillis)
        assertNull(cancelled.requestToPublicationMillis)
    }
    @Test fun monotonicAndOverflowBoundariesPreserveSeparateStages() {
        val trace = RecordingTimings(0, 1_000_000, 10_000_000, 12_000_000, 15_000_000, 15_000_000)
        assertEquals(1.0, trace.requestToStartMillis!!, 0.0)
        assertEquals(2.0, trace.stopToFinalizeMillis!!, 0.0)
        assertEquals(3.0, trace.finalizeToStorageResultMillis!!, 0.0)
        assertEquals(15.0, trace.requestToPublicationMillis!!, 0.0)
        assertNull(trace.copy(stopRequestNanos = Long.MAX_VALUE).stopToFinalizeMillis)
        assertNull(trace.copy(requestNanos = Long.MIN_VALUE).requestToStartMillis)
        assertTrue(RecordingTimings(0, startCallbackNanos = Long.MAX_VALUE).requestToStartMillis!!.isFinite())
    }
}
