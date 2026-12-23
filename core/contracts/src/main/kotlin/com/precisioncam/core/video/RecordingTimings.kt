package com.precisioncam.core.video

/** Monotonic observations. Missing native/publication callbacks remain unknown, never zero. */
data class RecordingTimings(val requestNanos: Long, val startCallbackNanos: Long? = null,
    val stopRequestNanos: Long? = null, val finalizeCallbackNanos: Long? = null,
    val storageResultNanos: Long? = null, val publicationNanos: Long? = null,
    val storageQueuedNanos: Long? = null, val storageStartedNanos: Long? = null,
    val repositoryCompletedNanos: Long? = null, val inventoryCompletedNanos: Long? = null,
    val savedCompositionNanos: Long? = null) {
    private fun interval(start: Long?, end: Long?): Double? =
        if (start != null && end != null && start >= 0 && end >= start) (end - start) / 1_000_000.0 else null
    val requestToStartMillis get() = interval(requestNanos, startCallbackNanos)
    val stopToFinalizeMillis get() = interval(stopRequestNanos, finalizeCallbackNanos)
    val finalizeToStorageResultMillis get() = interval(finalizeCallbackNanos, storageResultNanos)
    val requestToPublicationMillis get() = interval(requestNanos, publicationNanos)
    val storageQueueMillis get() = interval(storageQueuedNanos, storageStartedNanos)
    val repositoryMillis get() = interval(storageStartedNanos, repositoryCompletedNanos)
    val retainedInventoryMillis get() = interval(repositoryCompletedNanos, inventoryCompletedNanos)
    val mainDeliveryMillis get() = interval(inventoryCompletedNanos, storageResultNanos)
    /** Compose commit proxy, not proof that a pixel reached the display. */
    val acknowledgementToCompositionMillis get() = interval(publicationNanos, savedCompositionNanos)
}
