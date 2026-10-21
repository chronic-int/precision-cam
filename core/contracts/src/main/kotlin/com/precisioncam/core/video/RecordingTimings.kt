package com.precisioncam.core.video

/** Monotonic observations. Missing native/publication callbacks remain unknown, never zero. */
data class RecordingTimings(val requestNanos: Long, val startCallbackNanos: Long? = null,
    val stopRequestNanos: Long? = null, val finalizeCallbackNanos: Long? = null,
    val storageResultNanos: Long? = null, val publicationNanos: Long? = null) {
    private fun interval(start: Long?, end: Long?): Double? =
        if (start != null && end != null && start >= 0 && end >= start) (end - start) / 1_000_000.0 else null
    val requestToStartMillis get() = interval(requestNanos, startCallbackNanos)
    val stopToFinalizeMillis get() = interval(stopRequestNanos, finalizeCallbackNanos)
    val finalizeToStorageResultMillis get() = interval(finalizeCallbackNanos, storageResultNanos)
    val requestToPublicationMillis get() = interval(requestNanos, publicationNanos)
}
