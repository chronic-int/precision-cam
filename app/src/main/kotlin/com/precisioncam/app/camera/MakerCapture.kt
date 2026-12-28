package com.precisioncam.app.camera

import android.graphics.ImageFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.precisioncam.core.camera.JpegCapturePolicy
import com.precisioncam.core.media.TransferReceipt
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit

/**
 * One photo through a mode of the phone's maker: night, HDR or blurred background. The maker combines the exposures itself and hands over a
 * finished picture. The viewfinder's own session must be closed; [photo] blocks and belongs on a worker thread.
 */
class MakerCapture(private val provider: ProcessCameraProvider, private val selector: CameraSelector, private val view: PreviewView, private val rotation: Int, private val zoom: Float, private val cancelled: () -> Boolean) {
    private class Alive : LifecycleOwner { val registry = LifecycleRegistry(this); override val lifecycle: Lifecycle get() = registry }
    private val main = Handler(Looper.getMainLooper())
    private fun <T : Any> onMain(work: () -> T): T { val answer = ArrayBlockingQueue<Result<T>>(1); main.post { answer.offer(runCatching(work)) }; return checkNotNull(answer.poll(10, TimeUnit.SECONDS)) { "No answer" }.getOrThrow() }
    private fun pause(millis: Long) { val end = SystemClock.elapsedRealtime() + millis; while (SystemClock.elapsedRealtime() < end) { if (cancelled()) throw CancellationException("Capture cancelled"); Thread.sleep(30) } }

    fun photo(file: File, exposing: () -> Unit): SensorPhoto {
        val alive = onMain { Alive().also { it.registry.currentState = Lifecycle.State.RESUMED } }
        val preview = Preview.Builder().build(); val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setJpegQuality(JpegCapturePolicy.JPEG_QUALITY).setTargetRotation(rotation).build()
        try {
            val camera = onMain { preview.surfaceProvider = view.surfaceProvider; provider.bindToLifecycle(alive, selector, preview, capture) }
            val until = SystemClock.elapsedRealtime() + OPENS
            while (onMain { camera.cameraInfo.cameraState.value?.type ?: CameraState.Type.OPENING } != CameraState.Type.OPEN) { check(SystemClock.elapsedRealtime() < until) { "Maker's session did not open" }; pause(60) }
            if (zoom != 1f) onMain { camera.cameraControl.setZoomRatio(zoom) }
            // The maker measures light and focus itself and says nothing about it.
            pause(SETTLES); exposing()
            val answer = ArrayBlockingQueue<Result<Int>>(1)
            onMain { capture.takePicture({ it.run() }, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) { answer.offer(runCatching { image.use { check(it.format == ImageFormat.JPEG) { "Unexpected format ${it.format}" }
                    val buffer = it.planes[0].buffer.duplicate(); java.io.FileOutputStream(file).use { out -> while (buffer.hasRemaining()) out.channel.write(buffer); out.fd.sync() }; it.imageInfo.rotationDegrees } }) }
                override fun onError(exception: ImageCaptureException) { answer.offer(Result.failure(exception)) }
            }) }
            val end = SystemClock.elapsedRealtime() + TAKES
            while (true) { answer.poll(50, TimeUnit.MILLISECONDS)?.let { return SensorPhoto(file, TransferReceipt.of(file), it.getOrThrow()) }; if (cancelled()) throw CancellationException("Capture cancelled"); check(SystemClock.elapsedRealtime() < end) { "Maker's photo did not arrive" } }
        } finally { runCatching { onMain { provider.unbind(preview, capture); alive.registry.currentState = Lifecycle.State.DESTROYED } } }
    }
    private companion object { const val OPENS = 8_000L; const val SETTLES = 1_300L; const val TAKES = 40_000L }
}
