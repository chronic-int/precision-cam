package com.precisioncam.core.camera

enum class ModeReadiness { ACTIVE, BINDING, READY_TO_SWITCH, BLOCKED, UNAVAILABLE }
object ModeReadinessPolicy {
    /** [scene] is the mode in use, or the one kept for the photo session while video is open. */
    fun resolve(mode: CameraMode, state: CameraState, controlsBusy: Boolean, scene: CameraMode = CameraMode.PHOTO, offered: Boolean = true): ModeReadiness {
        if (!offered) return ModeReadiness.UNAVAILABLE
        val shown = if (scene.session == state.mode) scene else state.mode; val current = mode == shown
        if (!state.foreground || !state.permissionGranted || state.thermalBlocked || state.photo.busy || state.video.busy) return ModeReadiness.BLOCKED
        if (current && state.preview in setOf(PreviewLifecycle.DISCOVERING, PreviewLifecycle.BINDING)) return ModeReadiness.BINDING
        if (controlsBusy) return ModeReadiness.BLOCKED
        if (state.preview == PreviewLifecycle.ACTIVE && state.generation == null) return ModeReadiness.UNAVAILABLE
        if (current && state.preview == PreviewLifecycle.ACTIVE) return ModeReadiness.ACTIVE
        if (!current && state.preview in setOf(PreviewLifecycle.ACTIVE, PreviewLifecycle.ERROR)) return ModeReadiness.READY_TO_SWITCH
        return ModeReadiness.UNAVAILABLE
    }
}
