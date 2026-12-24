package com.precisioncam.core.camera

import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState

/** Stable identities preserve the complete roadmap without dispatching invented captures. */
enum class CameraMode { PHOTO, PORTRAIT, VIDEO, PRO_PHOTO, PRO_VIDEO, NIGHT, PANORAMA, TIME_LAPSE, SLOW_MOTION, MACRO, HIGH_RESOLUTION, RAW_DNG, DOCUMENT }
/** The camera session that a mode runs in, or null while it does not exist. Scenes share the photo session and so open at once. */
val CameraMode.session: CameraMode? get() = when (this) {
    CameraMode.PHOTO, CameraMode.PORTRAIT, CameraMode.NIGHT, CameraMode.PRO_PHOTO -> CameraMode.PHOTO
    CameraMode.VIDEO -> CameraMode.VIDEO
    else -> null
}
enum class ModeImplementation { IMPLEMENTED, PLANNED }
enum class ModeRoute { JPEG, RECORDER, OEM_EXTENSION, MANUAL_STILL, MANUAL_VIDEO, COMPUTATIONAL, INTERVAL_EXPORT, HIGH_SPEED, CLOSE_FOCUS, MAXIMUM_RESOLUTION, RAW, DOCUMENT_REVIEW }
data class ModeRequirements(val features: Set<Feature> = emptySet(), val needsQualifiedWorkload: Boolean = false,
    val activeOutput: OutputFormat? = null)
data class ModeDescriptor(val identity: CameraMode, val implementation: ModeImplementation, val route: ModeRoute,
    val requirements: ModeRequirements)
object ModeCatalog {
    val modes: List<ModeDescriptor> = CameraMode.entries.map { mode ->
        ModeDescriptor(mode, if (mode.session != null) ModeImplementation.IMPLEMENTED else ModeImplementation.PLANNED,
            when (mode) {
                CameraMode.PHOTO -> ModeRoute.JPEG
                CameraMode.VIDEO -> ModeRoute.RECORDER
                CameraMode.PORTRAIT, CameraMode.NIGHT -> ModeRoute.COMPUTATIONAL
                CameraMode.PRO_PHOTO -> ModeRoute.MANUAL_STILL
                CameraMode.PRO_VIDEO -> ModeRoute.MANUAL_VIDEO
                CameraMode.TIME_LAPSE -> ModeRoute.INTERVAL_EXPORT
                CameraMode.SLOW_MOTION -> ModeRoute.HIGH_SPEED
                CameraMode.MACRO -> ModeRoute.CLOSE_FOCUS
                CameraMode.HIGH_RESOLUTION -> ModeRoute.MAXIMUM_RESOLUTION
                CameraMode.RAW_DNG -> ModeRoute.RAW
                CameraMode.DOCUMENT -> ModeRoute.DOCUMENT_REVIEW
                CameraMode.PANORAMA -> ModeRoute.COMPUTATIONAL
            }, when (mode) {
                CameraMode.PHOTO -> ModeRequirements(activeOutput = OutputFormat.JPEG)
                CameraMode.VIDEO -> ModeRequirements(activeOutput = OutputFormat.PRIVATE_ENCODER)
                CameraMode.PORTRAIT -> ModeRequirements(activeOutput = OutputFormat.JPEG)
                CameraMode.NIGHT -> ModeRequirements(activeOutput = OutputFormat.JPEG)
                CameraMode.PRO_PHOTO -> ModeRequirements(activeOutput = OutputFormat.JPEG)
                CameraMode.PRO_VIDEO -> ModeRequirements(setOf(Feature.MANUAL_EXPOSURE))
                CameraMode.RAW_DNG -> ModeRequirements(setOf(Feature.RAW), activeOutput = OutputFormat.RAW_SENSOR)
                CameraMode.SLOW_MOTION -> ModeRequirements(setOf(Feature.HIGH_SPEED), activeOutput = OutputFormat.PRIVATE_ENCODER)
                CameraMode.PANORAMA, CameraMode.TIME_LAPSE, CameraMode.HIGH_RESOLUTION -> ModeRequirements(needsQualifiedWorkload = true)
                CameraMode.MACRO, CameraMode.DOCUMENT -> ModeRequirements(activeOutput = OutputFormat.JPEG)
            })
    }
}
enum class ModeBlock { NOT_IMPLEMENTED, PERMISSION, BACKGROUND, BUSY, THERMAL, SESSION_UNVERIFIED, WRONG_SESSION, STALE_GENERATION }
object ModePolicy {
    /** Entry needs a fresh bind; availability to capture additionally requires exact live evidence. */
    fun blockers(mode: CameraMode, state: CameraState, camera: CameraCapabilities?, thermal: ThermalState): Set<ModeBlock> = buildSet {
        if (ModeCatalog.modes.single { it.identity == mode }.implementation != ModeImplementation.IMPLEMENTED) add(ModeBlock.NOT_IMPLEMENTED)
        if (!state.permissionGranted) add(ModeBlock.PERMISSION)
        if (!state.foreground) add(ModeBlock.BACKGROUND)
        if (state.photo.busy || state.video.busy) add(ModeBlock.BUSY)
        if (state.thermalBlocked || thermal == ThermalState.CRITICAL || mode == CameraMode.VIDEO && thermal == ThermalState.SEVERE) add(ModeBlock.THERMAL)
        val current = state.generation
        if (current == null || camera?.generation != current) add(ModeBlock.STALE_GENERATION)
        if (state.mode != mode.session) add(ModeBlock.WRONG_SESSION)
        val matching = if (mode.session == CameraMode.PHOTO) camera?.sessions?.any { it.configuration.isBaselineStill(OutputFormat.JPEG) && current != null && it.isVerifiedFor(it.configuration, current) }
            else if (mode == CameraMode.VIDEO) camera?.sessions?.any { it.configuration.isBaselineVideo() && current != null && it.isVerifiedFor(it.configuration, current) } else false
        if (state.preview != PreviewLifecycle.ACTIVE || matching != true) add(ModeBlock.SESSION_UNVERIFIED)
    }
}

fun SessionConfiguration.isBaselineVideo(): Boolean = streams.size == 2 && settings == SessionSettings() &&
    streams.any { it.role == StreamRole.PREVIEW && it.format == OutputFormat.PRIVATE_PREVIEW && it.physicalCameraId == null } &&
    streams.any { it.role == StreamRole.VIDEO && it.format == OutputFormat.PRIVATE_ENCODER && it.physicalCameraId == null }
