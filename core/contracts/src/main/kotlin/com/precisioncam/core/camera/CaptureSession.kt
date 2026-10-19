package com.precisioncam.core.camera

enum class CameraState { CLOSED, AWAITING_PERMISSION, DISCOVERING, BINDING, PREVIEWING, CAPTURING, SAVING, RECORDING, FINALIZING, SUSPENDED, ERROR }
enum class CameraError { PERMISSION_REVOKED, CAMERA_BUSY, BIND_FAILED, CAPTURE_FAILED, STORAGE_FULL, SAVE_FAILED, THERMAL_LIMIT, CANCELLED }

sealed interface CaptureOutcome {
    /** Report success only after final media publication, with a content URI, never a raw path. */
    data class Saved(val contentUri: String) : CaptureOutcome
    data class Failed(val error: CameraError, val recoverable: Boolean) : CaptureOutcome
}

interface CaptureSession {
    val state: CameraState
    suspend fun capture(decision: PhotoDecision.Available): CaptureOutcome
    /** Idempotent, closes all frame leases. Finalize recording before releasing its surfaces. */
    suspend fun close()
}
