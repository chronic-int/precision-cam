package com.precisioncam.core.camera

enum class ModeReadiness { ACTIVE, BINDING, READY_TO_SWITCH, BLOCKED, UNAVAILABLE, PLANNED }
object ModeReadinessPolicy {
    fun resolve(mode: CameraMode, state: CameraState, controlsBusy: Boolean): ModeReadiness {
        if (mode !in setOf(CameraMode.PHOTO, CameraMode.VIDEO)) return ModeReadiness.PLANNED
        if (!state.foreground || !state.permissionGranted || state.thermalBlocked || state.photo.busy || state.video.busy) return ModeReadiness.BLOCKED
        if (state.mode == mode && state.preview in setOf(PreviewLifecycle.DISCOVERING, PreviewLifecycle.BINDING)) return ModeReadiness.BINDING
        if (controlsBusy) return ModeReadiness.BLOCKED
        if (state.preview == PreviewLifecycle.ACTIVE && state.generation == null) return ModeReadiness.UNAVAILABLE
        if (state.mode == mode && state.preview == PreviewLifecycle.ACTIVE) return ModeReadiness.ACTIVE
        if (state.mode != mode && state.preview in setOf(PreviewLifecycle.ACTIVE, PreviewLifecycle.ERROR)) return ModeReadiness.READY_TO_SWITCH
        return ModeReadiness.UNAVAILABLE
    }
}
