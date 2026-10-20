package com.precisioncam.core.camera

import com.precisioncam.core.media.MediaKind
import com.precisioncam.core.media.PublishedMedia
import com.precisioncam.core.media.RecoverableMedia
import com.precisioncam.core.processing.PhotoProfile

enum class CameraError { PERMISSION_REVOKED, NO_CAMERA, CAMERA_BUSY, CAMERA_DISCONNECTED, BIND_FAILED, CAPTURE_FAILED, STORAGE_FULL, SAVE_FAILED, THERMAL_LIMIT, CANCELLED }

data class AppliedProcessing(val profile: PhotoProfile, val recipeId: String? = null, val recipeVersion: Int? = null) {
    init {
        if (profile == PhotoProfile.NATURAL) require(recipeId == null && recipeVersion == null)
        else require(!recipeId.isNullOrBlank() && recipeVersion != null && recipeVersion > 0)
    }
}
sealed interface CaptureOutcome {
    data class Published(val media: PublishedMedia, val applied: AppliedProcessing) : CaptureOutcome {
        init { require(media.kind == MediaKind.PHOTO) }
    }
    data class Retained(val media: RecoverableMedia) : CaptureOutcome {
        init { require(media.kind == MediaKind.PHOTO) }
    }
    data class Failed(val error: CameraError) : CaptureOutcome
}

interface CaptureSession {
    val state: CameraState
    /** Adapters emit reducer events, including ExposureCompleted, before this terminal outcome. */
    suspend fun capture(decision: PhotoDecision.Available, onEvent: (CameraEvent) -> Unit): CaptureOutcome
    /** Idempotent, closes all frame leases. Finalize recording before releasing its surfaces. */
    suspend fun close()
}
