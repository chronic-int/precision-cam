package com.precisioncam.core.video

enum class RecordingState { IDLE, STARTING, RECORDING, FINALIZING, FINALIZED, FAILED }

/** Video has its own encoder/surface ownership, executor and finalize path. */
interface RecordingSession {
    val state: RecordingState
    /** Audio selection is explicit; denied microphone may only start an acknowledged silent recording. */
    suspend fun start(audioEnabled: Boolean)
    /** Waits for recorder finalization before returning; recover partial media only when decodable. */
    suspend fun stop(): RecordingResult
}

sealed interface RecordingResult {
    data class Saved(val contentUri: String, val hasAudio: Boolean) : RecordingResult
    data class Failed(val reason: String, val recoverableContentUri: String? = null) : RecordingResult
}
