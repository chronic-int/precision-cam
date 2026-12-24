package com.precisioncam.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Test APK only, exclusive disposable-emulator Camera2 session, no production CameraX interop. */
@SuppressLint("MissingPermission")
internal class Camera2Fixture(context: Context, id: String, format: Int, size: Size) : AutoCloseable {
    private val thread=HandlerThread("IsolatedCamera2Fixture").apply { start() }
    private val handler=Handler(thread.looper)
    private val active=AtomicBoolean(true)
    private val deviceClosed=CountDownLatch(1)
    val reader=ImageReader.newInstance(size.width,size.height,format,2)
    private var openIssued=false
    private var device: CameraDevice?=null
    private var session: CameraCaptureSession?=null
    private val raw=AtomicReference<Image?>()
    private val imageReady=CountDownLatch(1)
    init {
        try {
            reader.setOnImageAvailableListener({ source ->
                val image=runCatching { source.acquireNextImage() }.getOrNull() ?: return@setOnImageAvailableListener
                if (!active.get() || format != ImageFormat.RAW_SENSOR || !raw.compareAndSet(null,image)) image.close() else imageReady.countDown()
            },handler)
            val opened=CountDownLatch(1)
            context.getSystemService(CameraManager::class.java).openCamera(id,object:CameraDevice.StateCallback() {
                override fun onOpened(camera:CameraDevice) { if (active.get()) device=camera else camera.close();opened.countDown() }
                override fun onDisconnected(camera:CameraDevice) { camera.close();opened.countDown() }
                override fun onError(camera:CameraDevice,error:Int) { camera.close();opened.countDown() }
                override fun onClosed(camera:CameraDevice) { deviceClosed.countDown() }
            },handler)
            openIssued=true
            check(opened.await(10,TimeUnit.SECONDS) && device != null) { "LAB_OPEN_FAILED" }
            val configured=CountDownLatch(1)
            @Suppress("DEPRECATION")
            device!!.createCaptureSession(listOf(reader.surface),object:CameraCaptureSession.StateCallback() {
                override fun onConfigured(value:CameraCaptureSession) { if(active.get()) session=value else value.close();configured.countDown() }
                override fun onConfigureFailed(value:CameraCaptureSession) { value.close();configured.countDown() }
            },handler)
            check(configured.await(10,TimeUnit.SECONDS) && session != null) { "LAB_CONFIGURATION_FAILED" }
        } catch (error:Exception) { close();throw error }
    }
    fun builder() = checkNotNull(device).createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply { addTarget(reader.surface) }
    fun capture(builder:CaptureRequest.Builder):TotalCaptureResult {
        check(active.get());val done=CountDownLatch(1);val result=AtomicReference<TotalCaptureResult?>()
        checkNotNull(session).capture(builder.build(),object:CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(session:CameraCaptureSession,request:CaptureRequest,total:TotalCaptureResult) { if(active.get()) result.set(total);done.countDown() }
            override fun onCaptureFailed(session:CameraCaptureSession,request:CaptureRequest,failure:CaptureFailure) { done.countDown() }
            override fun onCaptureSequenceAborted(session:CameraCaptureSession,sequenceId:Int) { done.countDown() }
        },handler)
        check(done.await(10,TimeUnit.SECONDS)) { "LAB_CAPTURE_DEADLINE" }
        return checkNotNull(result.get()) { "LAB_CAPTURE_FAILED" }
    }
    fun rawImage():Image { check(imageReady.await(10,TimeUnit.SECONDS)) { "LAB_RAW_DEADLINE" };return checkNotNull(raw.getAndSet(null)) }
    override fun close() {
        if (!active.getAndSet(false)) return
        runCatching { session?.close() };runCatching { device?.close() }
        val closed = !openIssued || deviceClosed.await(5,TimeUnit.SECONDS)
        raw.getAndSet(null)?.close();reader.close();thread.quitSafely();thread.join(2_000)
        check(closed) { "LAB_RELEASE_UNCONFIRMED" }
    }
}
