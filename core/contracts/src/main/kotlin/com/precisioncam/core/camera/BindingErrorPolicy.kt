package com.precisioncam.core.camera

/** CameraX may recover opening errors itself. Waiting never establishes session evidence,
 * extends the existing bind deadline, or masks an interruption of an active preview/recorder. */
object BindingErrorPolicy {
    /** A critical framework failure never receives a generic opening retry. A rejected
     * stream may use only an independently available, bounded alternative candidate. */
    fun automaticRetry(criticalFrameworkError: Boolean, rejectedStream: Boolean, alternativeCandidate: Boolean) =
        !criticalFrameworkError || (rejectedStream && alternativeCandidate)

    fun awaitExistingDeadline(preview: PreviewLifecycle, frameworkRecoverable: Boolean): Boolean =
        preview == PreviewLifecycle.BINDING && frameworkRecoverable
    fun failure(streamConfigurationRejected: Boolean): CameraError =
        if (streamConfigurationRejected) CameraError.BIND_FAILED else CameraError.CAMERA_DISCONNECTED
}
