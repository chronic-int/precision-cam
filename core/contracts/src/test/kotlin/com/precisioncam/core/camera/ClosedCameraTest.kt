package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test

class ClosedCameraTest {
    /** As an emulator with Android 15 reported it. */
    private val seen = listOf("android.hardware.camera2.utils.ExceptionUtils" to "throwAsPublicException", "android.hardware.camera2.impl.ICameraDeviceUserWrapper" to "endConfigure",
        "android.hardware.camera2.impl.CameraDeviceImpl" to "configureStreamsChecked", "android.hardware.camera2.impl.CameraCaptureSessionImpl\$IdleDrainListener" to "onDrained",
        "android.hardware.camera2.utils.TaskDrainer" to "lambda\$postDrained\$0", "java.util.concurrent.ThreadPoolExecutor" to "runWorker", "java.util.concurrent.ThreadPoolExecutor\$Worker" to "run", "java.lang.Thread" to "run")
    private fun <T : Throwable> T.at(frames: List<Pair<String, String>>) = apply { stackTrace = frames.map { StackTraceElement(it.first, it.second, null, 1) }.toTypedArray() }

    @Test fun androidsOwnFailureAtTheEndOfASessionIsKnown() = assertTrue(ClosedCamera.leftover(SecurityException("Attempt to use camera from a different process than original client").at(seen)))
    @Test fun everythingElseStaysAFailure() {
        assertFalse("Another kind", ClosedCamera.leftover(IllegalStateException().at(seen)))
        assertFalse("Not the end of a session", ClosedCamera.leftover(SecurityException().at(seen.filter { it.second != "onDrained" })))
        assertFalse("Code of this app takes part", ClosedCamera.leftover(SecurityException().at(seen.toMutableList().apply { add(4, "com.precisioncam.app.camera.CameraCoordinator" to "bind") })))
        assertFalse("The main thread", ClosedCamera.leftover(SecurityException().at(seen.take(5) + listOf("android.os.Handler" to "dispatchMessage", "android.os.Looper" to "loop", "android.app.ActivityThread" to "main"))))
        assertFalse(ClosedCamera.leftover(SecurityException().at(emptyList())))
    }
}
