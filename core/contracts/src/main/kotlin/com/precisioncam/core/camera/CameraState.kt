package com.precisioncam.core.camera

import com.precisioncam.core.media.PublishedMedia
import com.precisioncam.core.device.SessionGeneration
import com.precisioncam.core.device.InvalidationReason
import com.precisioncam.core.media.RecoverableMedia
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.RecordingError
import com.precisioncam.core.video.RecordingResult
import com.precisioncam.core.video.RecordingState

enum class PreviewLifecycle { CLOSED, AWAITING_PERMISSION, DISCOVERING, BINDING, ACTIVE, SUSPENDED, ERROR }
enum class ExposureState { IDLE, EXPOSING, COMPLETE, FAILED }
enum class ProcessingState { IDLE, RUNNING, COMPLETE, FAILED }
enum class MediaSavingState { IDLE, WRITING, RECOVERABLE, PUBLISHED, FAILED }
enum class RecoveryState { NONE, PERMISSION_REQUIRED, RETRY_AVAILABLE, USER_ACTION_REQUIRED, COOLING_DOWN }

data class PhotoState(
    val id: String? = null, val exposure: ExposureState = ExposureState.IDLE,
    val processing: ProcessingState = ProcessingState.IDLE, val saving: MediaSavingState = MediaSavingState.IDLE,
    val applied: AppliedProcessing = AppliedProcessing(PhotoProfile.NATURAL), val outcome: CaptureOutcome? = null,
) {
    val busy: Boolean get() = id != null && saving !in setOf(MediaSavingState.RECOVERABLE, MediaSavingState.PUBLISHED, MediaSavingState.FAILED)
}
data class VideoState(
    val id: String? = null, val phase: RecordingState = RecordingState.IDLE,
    val interruption: RecordingError? = null, val result: RecordingResult? = null,
) {
    val busy: Boolean get() = phase in setOf(RecordingState.STARTING, RecordingState.RECORDING, RecordingState.PAUSED, RecordingState.FINALIZING)
}
data class CameraState(
    val mode: CameraMode = CameraMode.PHOTO,
    val preview: PreviewLifecycle = PreviewLifecycle.CLOSED, val foreground: Boolean = false,
    val permissionGranted: Boolean = false, val photo: PhotoState = PhotoState(), val video: VideoState = VideoState(),
    val recovery: RecoveryState = RecoveryState.NONE, val retriesRemaining: Int = 1,
    val releaseAfterFinalization: Boolean = false,
    val thermalBlocked: Boolean = false,
    val generation: SessionGeneration? = null, val recoveryError: CameraError? = null,
)

sealed interface CameraEvent {
    data class ModeRequested(val mode: CameraMode) : CameraEvent
    data class Open(val permissionGranted: Boolean, val generation: SessionGeneration) : CameraEvent
    data class ProbeCompleted(val generation: SessionGeneration) : CameraEvent
    data class PreviewStarted(val generation: SessionGeneration) : CameraEvent
    data class Shutter(val id: String) : CameraEvent
    /** Adapter must observe actual acquisition completion; button press is not exposure evidence. */
    data class ExposureCompleted(val id: String, val processingRequired: Boolean) : CameraEvent
    data class ProcessingCompleted(val id: String, val applied: AppliedProcessing) : CameraEvent
    data class SaveStarted(val id: String) : CameraEvent
    data class MediaPublished(val id: String, val media: PublishedMedia) : CameraEvent
    data class MediaRetained(val id: String, val media: RecoverableMedia) : CameraEvent
    data class PhotoFailed(val id: String, val error: CameraError) : CameraEvent
    data class VideoStartRequested(val id: String) : CameraEvent
    data class VideoStarted(val id: String) : CameraEvent
    data class VideoPaused(val id: String) : CameraEvent
    data class VideoResumed(val id: String) : CameraEvent
    data class VideoInterrupted(val id: String, val error: RecordingError) : CameraEvent
    data object VideoStopRequested : CameraEvent
    data class VideoFinalized(val id: String, val result: RecordingResult) : CameraEvent
    data object Backgrounded : CameraEvent
    data object PermissionRevoked : CameraEvent
    data object CriticalThermal : CameraEvent
    data object ThermalRecovered : CameraEvent
    data class CameraFailed(val error: CameraError) : CameraEvent
    /** A real surface/configuration interruption, or an idle user camera switch. */
    data class SessionInvalidated(val reason: InvalidationReason) : CameraEvent
    data object Retry : CameraEvent
    /** Explicit user action starts a new bounded recovery attempt, never a background loop. */
    data object UserRetry : CameraEvent
}
enum class CameraEffect { INVALIDATE_CAPABILITIES, CANCEL_EXPOSURE, CANCEL_OPTIONAL_PROCESSING, FINALIZE_VIDEO, RELEASE_CAMERA }
sealed interface CameraTransition {
    data class Accepted(val state: CameraState, val effects: Set<CameraEffect> = emptySet()) : CameraTransition
    data class Rejected(val reason: String) : CameraTransition
}

/** Pure protocol reducer only: it performs no Android camera, permission, processing or IO work. */
object CameraReducer {
    fun reduce(state: CameraState, event: CameraEvent): CameraTransition {
        // Generic adapter errors must not bypass the dedicated permission/thermal safety paths.
        if (event is CameraEvent.CameraFailed) {
            if (event.error == CameraError.PERMISSION_REVOKED) return reduce(state, CameraEvent.PermissionRevoked)
            if (event.error == CameraError.THERMAL_LIMIT) return reduce(state, CameraEvent.CriticalThermal)
        }
        fun accept(next: CameraState, effects: Set<CameraEffect> = emptySet()) = CameraTransition.Accepted(next, effects)
        fun reject() = CameraTransition.Rejected("Event is stale or invalid for the current operation")
        fun photoMatches(id: String) = state.photo.id == id
        when (event) {
            is CameraEvent.ModeRequested -> {
                if (event.mode == state.mode || ModeCatalog.modes.single { it.identity == event.mode }.implementation != ModeImplementation.IMPLEMENTED ||
                    state.photo.busy || state.video.busy || !state.foreground || !state.permissionGranted || state.thermalBlocked) return reject()
                return accept(state.copy(mode = event.mode, preview = PreviewLifecycle.SUSPENDED,
                    video = if (event.mode == CameraMode.VIDEO) VideoState() else state.video,
                    generation = state.generation?.invalidate(InvalidationReason.CONFIGURATION_CHANGED)?.current,
                    recovery = RecoveryState.NONE, recoveryError = null, retriesRemaining = 1),
                    setOf(CameraEffect.INVALIDATE_CAPABILITIES, CameraEffect.RELEASE_CAMERA))
            }
            is CameraEvent.Open -> {
                if (state.video.busy || state.thermalBlocked || state.preview !in setOf(PreviewLifecycle.CLOSED, PreviewLifecycle.SUSPENDED, PreviewLifecycle.AWAITING_PERMISSION)) return reject()
                val previous = state.generation
                if (previous != null && (previous.processNonce != event.generation.processNonce ||
                    event.generation.number < previous.number ||
                    (previous.cameraId != event.generation.cameraId && event.generation.number <= previous.number))) return reject()
                return accept(state.copy(foreground = true, permissionGranted = event.permissionGranted,
                    preview = if (event.permissionGranted) PreviewLifecycle.DISCOVERING else PreviewLifecycle.AWAITING_PERMISSION,
                    recovery = if (event.permissionGranted) RecoveryState.NONE else RecoveryState.PERMISSION_REQUIRED,
                    generation = event.generation, recoveryError = if (event.permissionGranted) null else CameraError.PERMISSION_REVOKED),
                    setOf(CameraEffect.INVALIDATE_CAPABILITIES))
            }
            is CameraEvent.ProbeCompleted -> return if (state.preview == PreviewLifecycle.DISCOVERING && state.generation == event.generation) accept(state.copy(preview = PreviewLifecycle.BINDING)) else reject()
            is CameraEvent.PreviewStarted -> return if (state.preview == PreviewLifecycle.BINDING && state.generation == event.generation && state.foreground && state.permissionGranted && !state.thermalBlocked)
                accept(state.copy(preview = PreviewLifecycle.ACTIVE, recovery = RecoveryState.NONE, recoveryError = null)) else reject()
            is CameraEvent.Shutter -> {
                if (state.mode != CameraMode.PHOTO || event.id.isBlank() || event.id == state.photo.id || state.preview != PreviewLifecycle.ACTIVE || !state.permissionGranted || state.photo.busy || state.video.busy) return reject()
                return accept(state.copy(photo = PhotoState(id = event.id, exposure = ExposureState.EXPOSING)))
            }
            is CameraEvent.ExposureCompleted -> {
                if (!photoMatches(event.id) || state.photo.exposure != ExposureState.EXPOSING) return reject()
                return accept(state.copy(photo = state.photo.copy(exposure = ExposureState.COMPLETE,
                    processing = if (event.processingRequired) ProcessingState.RUNNING else ProcessingState.COMPLETE)))
            }
            is CameraEvent.ProcessingCompleted -> {
                if (!photoMatches(event.id) || state.photo.processing != ProcessingState.RUNNING) return reject()
                return accept(state.copy(photo = state.photo.copy(processing = ProcessingState.COMPLETE, applied = event.applied)))
            }
            is CameraEvent.SaveStarted -> {
                if (!photoMatches(event.id) || state.photo.processing != ProcessingState.COMPLETE || state.photo.saving != MediaSavingState.IDLE) return reject()
                return accept(state.copy(photo = state.photo.copy(saving = MediaSavingState.WRITING)))
            }
            is CameraEvent.MediaPublished -> {
                if (!photoMatches(event.id) || state.photo.saving != MediaSavingState.WRITING) return reject()
                return accept(state.copy(photo = state.photo.copy(saving = MediaSavingState.PUBLISHED,
                    outcome = CaptureOutcome.Published(event.media, state.photo.applied))))
            }
            is CameraEvent.MediaRetained -> {
                if (!photoMatches(event.id) || state.photo.saving != MediaSavingState.WRITING) return reject()
                return accept(state.copy(photo = state.photo.copy(saving = MediaSavingState.RECOVERABLE, outcome = CaptureOutcome.Retained(event.media))))
            }
            is CameraEvent.PhotoFailed -> {
                if (!photoMatches(event.id) || !state.photo.busy) return reject()
                return accept(state.copy(photo = state.photo.copy(exposure = if (state.photo.exposure == ExposureState.EXPOSING) ExposureState.FAILED else state.photo.exposure,
                    processing = if (state.photo.processing == ProcessingState.RUNNING) ProcessingState.FAILED else state.photo.processing,
                    saving = MediaSavingState.FAILED, outcome = CaptureOutcome.Failed(event.error))))
            }
            is CameraEvent.VideoStartRequested -> {
                if (state.mode != CameraMode.VIDEO || event.id.isBlank() || event.id == state.video.id || state.preview != PreviewLifecycle.ACTIVE || !state.permissionGranted || state.photo.busy || state.video.busy) return reject()
                return accept(state.copy(video = VideoState(event.id, RecordingState.STARTING)))
            }
            is CameraEvent.VideoStarted -> return if (state.video.id == event.id && state.video.phase == RecordingState.STARTING)
                accept(state.copy(video = state.video.copy(phase = RecordingState.RECORDING))) else reject()
            is CameraEvent.VideoPaused -> return if (state.video.id == event.id && state.video.phase == RecordingState.RECORDING)
                accept(state.copy(video = state.video.copy(phase = RecordingState.PAUSED))) else reject()
            is CameraEvent.VideoResumed -> return if (state.video.id == event.id && state.video.phase == RecordingState.PAUSED)
                accept(state.copy(video = state.video.copy(phase = RecordingState.RECORDING))) else reject()
            is CameraEvent.VideoInterrupted -> return if (state.video.id == event.id && state.video.phase in setOf(RecordingState.STARTING, RecordingState.RECORDING, RecordingState.PAUSED))
                accept(state.copy(video = state.video.copy(phase = RecordingState.FINALIZING, interruption = event.error)), setOf(CameraEffect.FINALIZE_VIDEO)) else reject()
            CameraEvent.VideoStopRequested -> return if (state.video.phase in setOf(RecordingState.STARTING, RecordingState.RECORDING, RecordingState.PAUSED))
                accept(state.copy(video = state.video.copy(phase = RecordingState.FINALIZING)), setOf(CameraEffect.FINALIZE_VIDEO)) else reject()
            is CameraEvent.VideoFinalized -> {
                if (state.video.id != event.id || state.video.phase != RecordingState.FINALIZING) return reject()
                return accept(state.copy(video = state.video.copy(phase = if (event.result is RecordingResult.Published) RecordingState.FINALIZED else RecordingState.FAILED,
                    result = event.result), releaseAfterFinalization = false),
                    if (state.releaseAfterFinalization) setOf(CameraEffect.RELEASE_CAMERA) else emptySet())
            }
            CameraEvent.ThermalRecovered -> return if (state.thermalBlocked && !state.video.busy)
                accept(state.copy(thermalBlocked = false, recovery = when {
                    state.recovery != RecoveryState.COOLING_DOWN -> state.recovery
                    !state.permissionGranted -> RecoveryState.PERMISSION_REQUIRED
                    state.preview == PreviewLifecycle.ERROR -> if (state.retriesRemaining > 0) RecoveryState.RETRY_AVAILABLE else RecoveryState.USER_ACTION_REQUIRED
                    else -> RecoveryState.NONE
                })) else reject()
            CameraEvent.Retry -> return if (state.preview == PreviewLifecycle.ERROR && state.foreground && state.permissionGranted && !state.thermalBlocked && !state.video.busy && state.retriesRemaining > 0)
                accept(state.copy(preview = PreviewLifecycle.DISCOVERING, recovery = RecoveryState.NONE, recoveryError = null, retriesRemaining = state.retriesRemaining - 1),
                    setOf(CameraEffect.INVALIDATE_CAPABILITIES)) else reject()
            CameraEvent.UserRetry -> return if (state.preview == PreviewLifecycle.ERROR && state.foreground && state.permissionGranted && !state.thermalBlocked && !state.video.busy && !state.photo.busy)
                accept(state.copy(preview = PreviewLifecycle.DISCOVERING, recovery = RecoveryState.NONE, recoveryError = null, retriesRemaining = 1,
                    generation = state.generation?.invalidate(InvalidationReason.BIND_FAILED)?.current),
                    setOf(CameraEffect.INVALIDATE_CAPABILITIES, CameraEffect.RELEASE_CAMERA)) else reject()
            is CameraEvent.SessionInvalidated -> if (event.reason == InvalidationReason.CAMERA_SWITCH && (state.photo.busy || state.video.busy)) return reject()
            else -> Unit
        }
        // These interruptions leave background processing/media writes independent of viewfinder state.
        val target = when (event) {
            CameraEvent.PermissionRevoked -> PreviewLifecycle.AWAITING_PERMISSION
            is CameraEvent.CameraFailed -> PreviewLifecycle.ERROR
            else -> PreviewLifecycle.SUSPENDED
        }
        val recovery = when (event) {
            CameraEvent.PermissionRevoked -> RecoveryState.PERMISSION_REQUIRED
            CameraEvent.CriticalThermal -> RecoveryState.COOLING_DOWN
            is CameraEvent.CameraFailed -> when {
                state.thermalBlocked -> RecoveryState.COOLING_DOWN
                state.retriesRemaining > 0 -> RecoveryState.RETRY_AVAILABLE
                else -> RecoveryState.USER_ACTION_REQUIRED
            }
            is CameraEvent.SessionInvalidated -> when {
                state.thermalBlocked -> RecoveryState.COOLING_DOWN
                !state.permissionGranted -> RecoveryState.PERMISSION_REQUIRED
                else -> RecoveryState.NONE
            }
            else -> state.recovery
        }
        val interruption = when (event) {
            CameraEvent.PermissionRevoked -> RecordingError.CAMERA_PERMISSION_REVOKED
            CameraEvent.CriticalThermal -> RecordingError.THERMAL_CRITICAL
            is CameraEvent.CameraFailed -> when (event.error) {
                CameraError.PERMISSION_REVOKED -> RecordingError.CAMERA_PERMISSION_REVOKED
                CameraError.CAMERA_DISCONNECTED -> RecordingError.CAMERA_DISCONNECTED
                CameraError.NO_CAMERA, CameraError.CAMERA_BUSY, CameraError.BIND_FAILED -> RecordingError.CAMERA_UNAVAILABLE
                CameraError.STORAGE_FULL -> RecordingError.STORAGE_FULL
                CameraError.THERMAL_LIMIT -> RecordingError.THERMAL_CRITICAL
                CameraError.CANCELLED -> RecordingError.CANCELLED
                else -> RecordingError.UNKNOWN
            }
            else -> RecordingError.LIFECYCLE_INTERRUPTED
        }
        val effects = mutableSetOf(CameraEffect.INVALIDATE_CAPABILITIES)
        val invalidation = when (event) {
            CameraEvent.PermissionRevoked -> InvalidationReason.PERMISSION_LOST
            is CameraEvent.CameraFailed -> InvalidationReason.BIND_FAILED
            is CameraEvent.SessionInvalidated -> event.reason
            else -> InvalidationReason.SURFACE_RECREATED
        }
        if (event == CameraEvent.CriticalThermal && state.photo.processing == ProcessingState.RUNNING) effects += CameraEffect.CANCEL_OPTIONAL_PROCESSING
        val exposing = state.photo.exposure == ExposureState.EXPOSING
        if (exposing) effects += CameraEffect.CANCEL_EXPOSURE
        val photo = if (exposing) state.photo.copy(exposure = ExposureState.FAILED, saving = MediaSavingState.FAILED,
            outcome = CaptureOutcome.Failed(CameraError.CANCELLED)) else state.photo
        val video = if (state.video.busy) state.video.copy(phase = RecordingState.FINALIZING, interruption = state.video.interruption ?: interruption) else state.video
        if (state.video.busy) {
            if (state.video.phase != RecordingState.FINALIZING) effects += CameraEffect.FINALIZE_VIDEO
        } else effects += CameraEffect.RELEASE_CAMERA
        return accept(state.copy(preview = target, foreground = if (event == CameraEvent.Backgrounded) false else state.foreground,
            permissionGranted = if (event == CameraEvent.PermissionRevoked) false else state.permissionGranted,
            photo = photo, video = video, recovery = recovery, releaseAfterFinalization = state.video.busy,
            thermalBlocked = state.thermalBlocked || event == CameraEvent.CriticalThermal,
            generation = state.generation?.invalidate(invalidation)?.current,
            recoveryError = when (event) {
                CameraEvent.PermissionRevoked -> CameraError.PERMISSION_REVOKED
                CameraEvent.CriticalThermal -> CameraError.THERMAL_LIMIT
                is CameraEvent.CameraFailed -> event.error
                else -> state.recoveryError
            }), effects)
    }
}
