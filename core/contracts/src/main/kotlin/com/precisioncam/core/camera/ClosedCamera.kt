package com.precisioncam.core.camera

/**
 * Knows one failure of Android itself. When the system takes the camera away while a session is still ending, Android's own thread for that
 * camera talks to it once more, is refused, and does not expect that. The camera is gone by then and nothing of the app is involved, yet the
 * failure would end the whole app, with the photos and videos that it is still improving.
 */
object ClosedCamera {
    private const val CAMERA = "android.hardware.camera2.impl."
    /** Android's own frames only: the end of a session in the middle, and a thread of a pool below. Everything else has to be seen as the failure that it is. */
    fun leftover(error: Throwable): Boolean {
        val frames = error.stackTrace
        return error is SecurityException && frames.any { it.className.startsWith(CAMERA + "CameraCaptureSessionImpl") && it.methodName == "onDrained" } &&
            frames.any { it.className.startsWith("java.util.concurrent.ThreadPoolExecutor") } && frames.lastOrNull()?.className == "java.lang.Thread" &&
            frames.all { it.className.startsWith("android.") || it.className.startsWith("java.") }
    }
}
