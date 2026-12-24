package com.precisioncam.core.camera

enum class ModeReadiness { ACTIVE, BINDING, READY_TO_SWITCH, BLOCKED, UNAVAILABLE, PLANNED }
object ModeReadinessPolicy {
    /** [scene] is the photo mode in use while the photo session is open. */
    fun resolve(mode: CameraMode, state: CameraState, controlsBusy: Boolean, scene: CameraMode = CameraMode.PHOTO): ModeReadiness {
        val session = mode.session ?: return ModeReadiness.PLANNED
        val current = state.mode == session && (session != CameraMode.PHOTO || mode == scene)
        if (!state.foreground || !state.permissionGranted || state.thermalBlocked || state.photo.busy || state.video.busy) return ModeReadiness.BLOCKED
        if (current && state.preview in setOf(PreviewLifecycle.DISCOVERING, PreviewLifecycle.BINDING)) return ModeReadiness.BINDING
        if (controlsBusy) return ModeReadiness.BLOCKED
        if (state.preview == PreviewLifecycle.ACTIVE && state.generation == null) return ModeReadiness.UNAVAILABLE
        if (current && state.preview == PreviewLifecycle.ACTIVE) return ModeReadiness.ACTIVE
        if (!current && state.preview in setOf(PreviewLifecycle.ACTIVE, PreviewLifecycle.ERROR)) return ModeReadiness.READY_TO_SWITCH
        return ModeReadiness.UNAVAILABLE
    }
}
