package com.precisioncam.core.video

import com.precisioncam.core.media.MediaKind
import com.precisioncam.core.media.MediaOutput
import com.precisioncam.core.media.PublishedMedia

enum class RecordingState { IDLE, STARTING, RECORDING, PAUSED, FINALIZING, FINALIZED, FAILED }
enum class RecordingError {
    AUDIO_PERMISSION_DENIED, CAMERA_PERMISSION_REVOKED, STORAGE_FULL, THERMAL_CRITICAL,
    LIFECYCLE_INTERRUPTED, CAMERA_DISCONNECTED, CAMERA_UNAVAILABLE, ENCODER_FAILED, FINALIZATION_FAILED, CANCELLED, UNKNOWN,
    NO_VALID_DATA, SOURCE_INACTIVE, RESOURCE_LIMIT, PUBLICATION_FAILED, AUDIO_CAPTURE_FAILED, THERMAL_THROTTLED,
}

/** Video has its own encoder/surface ownership, executor and finalize path. */
interface RecordingSession {
    val state: RecordingState
    /** Audio selection is explicit; denied microphone may only start an acknowledged silent recording. */
    suspend fun start(audioEnabled: Boolean)
    /** Waits for recorder finalization before returning; recover partial media only when decodable. */
    suspend fun stop(): RecordingResult
}

sealed interface RecordingResult {
    data class Published(val media: PublishedMedia, val hasAudio: Boolean) : RecordingResult {
        init { require(media.kind == MediaKind.VIDEO) }
    }
    /** Cause and preservation are independent: an interrupted clip can still be valid/published. */
    data class Failed(val error: RecordingError, val output: MediaOutput = MediaOutput.None) : RecordingResult {
        init {
            when (output) {
                MediaOutput.None -> Unit
                is MediaOutput.Published -> require(output.media.kind == MediaKind.VIDEO)
                is MediaOutput.Recoverable -> require(output.media.kind == MediaKind.VIDEO)
            }
        }
    }
}
