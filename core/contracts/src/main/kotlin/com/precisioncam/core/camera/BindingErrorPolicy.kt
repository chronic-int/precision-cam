package com.precisioncam.core.camera

/**
 * How long the app waits before it opens a lost camera again by itself. Another app, a call or the encoder may hold it for a while, so the
 * attempts come further and further apart, and after the last one the photographer decides.
 */
object Reopening {
    private val waits = longArrayOf(900, 2_000, 4_000, 8_000)
    fun wait(attempt: Int): Long? = waits.getOrNull(attempt)
    /** A viewfinder that has lived this long shows that the camera is well again. */ const val HEALTHY_MILLIS = 10_000L
}

/** CameraX may recover opening errors itself. Waiting never establishes session evidence,
 * extends the existing bind deadline, or masks an interruption of an active preview/recorder. */
object BindingErrorPolicy {
    /** A critical framework failure never receives an immediate opening retry, only [Reopening]. A rejected
     * stream may use only an independently available, bounded alternative candidate. */
    fun automaticRetry(criticalFrameworkError: Boolean, rejectedStream: Boolean, alternativeCandidate: Boolean) =
        !criticalFrameworkError || (rejectedStream && alternativeCandidate)

    fun awaitExistingDeadline(preview: PreviewLifecycle, frameworkRecoverable: Boolean): Boolean =
        preview == PreviewLifecycle.BINDING && frameworkRecoverable
    fun failure(streamConfigurationRejected: Boolean): CameraError =
        if (streamConfigurationRejected) CameraError.BIND_FAILED else CameraError.CAMERA_DISCONNECTED
}

/**
 * What a photo session that did not open says about its size. A refusal is about the size. Silence may only mean that the phone was busy,
 * so the same session is tried once more, a smaller one then serves until the app closes, and only silence in a second run is remembered.
 */
object SilentSizes {
    enum class Answer { TRY_AGAIN, SMALLER_FOR_NOW, SMALLER_FROM_NOW_ON }
    /** [silences] counts the sessions in a row that never answered, this one included; [earlierRuns] the runs of the app that ended that way. */
    fun answer(refused: Boolean, silences: Int, earlierRuns: Int): Answer = when {
        refused -> Answer.SMALLER_FROM_NOW_ON
        silences < 2 -> Answer.TRY_AGAIN
        earlierRuns < 1 -> Answer.SMALLER_FOR_NOW
        else -> Answer.SMALLER_FROM_NOW_ON
    }
}
