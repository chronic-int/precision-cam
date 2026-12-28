package com.precisioncam.app.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.*
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.Surface
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.app.burst.BurstImages
import com.precisioncam.core.camera.*
import com.precisioncam.core.media.TransferReceipt
import com.precisioncam.core.processing.YuvFrame
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CancellationException
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** What the photographer had set in the viewfinder when the shutter was pressed. */
data class SensorSettings(val cameraId: String, val displayDegrees: Int, val zoom: Float, val exposureIndex: Int, val flash: FlashSetting, val torch: Boolean,
    /** How much of the middle is kept afterwards: light and focus are measured there. */ val interest: Float = 1f,
    /** The touched point or face that the viewfinder focused on, on the sensor as it was shown with [subjectZoom]. */ val subject: SubjectBox? = null, val subjectZoom: Float = 1f,
    /** Nothing moves the phone, so that a burst may expose for longer. */ val resting: Boolean = false)
/** Written into processed pictures, which otherwise would carry no capture data at all. */
data class SensorMetadata(val exposureNanos: Long?, val iso: Int?, val aperture: Float?, val focalLength: Float?, val takenMillis: Long)
class SensorPhoto(val file: File, val receipt: TransferReceipt, val rotation: Int)
/** One exposure as the sensor's own data and as the phone's finished photo. */
class SensorRaw(val photo: SensorPhoto, val negative: File)
class SensorStills(val files: List<File>, val rotation: Int, val metadata: SensorMetadata)
class SensorBurst(val frames: MutableList<YuvFrame>, val rotation: Int, val metadata: SensorMetadata)

/**
 * One exposure or one burst through a Camera2 session of its own, for what a viewfinder session cannot deliver:
 * the full sensor, and full-size unprocessed-format frames on every hardware level.
 * CameraX must have released the camera. Calls block and belong on a worker thread.
 */
class SensorCapture(private val context: Context, private val settings: SensorSettings, private val cancelled: () -> Boolean) : AutoCloseable {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val facts = manager.getCameraCharacteristics(settings.cameraId)
    private val thread = HandlerThread("sensor-capture").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { handler.post(it) }
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private val readers = mutableListOf<ImageReader>()
    private val closed = ArrayBlockingQueue<Unit>(1)
    private val lost = AtomicBoolean(false)
    private val latest = AtomicReference<TotalCaptureResult?>(null)

    private val rotation: Int get() {
        val sensor = facts.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val front = facts.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
        return if (front) (sensor + settings.displayDegrees) % 360 else (sensor - settings.displayDegrees + 360) % 360
    }
    private fun checkpoint() {
        if (cancelled()) throw CancellationException("Capture cancelled")
        check(!lost.get()) { "Camera disconnected" }
    }
    private fun <T : Any> await(queue: ArrayBlockingQueue<T>, millis: Long, what: String): T {
        val end = SystemClock.elapsedRealtime() + millis
        while (SystemClock.elapsedRealtime() < end) { checkpoint(); queue.poll(50, TimeUnit.MILLISECONDS)?.let { return it } }
        error("$what did not arrive")
    }

    /** CameraX closes asynchronously, so the camera may stay busy for a moment after it was released. */
    @SuppressLint("MissingPermission") // The coordinator only reaches this with a live preview, which needed the permission.
    fun open() {
        val end = SystemClock.elapsedRealtime() + 5_000
        while (true) {
            checkpoint()
            val answer = ArrayBlockingQueue<Any>(1); val abandoned = AtomicBoolean(false)
            val opened = try {
                manager.openCamera(settings.cameraId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) { if (abandoned.get() || !answer.offer(camera)) camera.close() }
                    override fun onDisconnected(camera: CameraDevice) { lost.set(device === camera); camera.close(); answer.offer(Unit) }
                    override fun onError(camera: CameraDevice, error: Int) { lost.set(device === camera); camera.close(); answer.offer(Unit) }
                    override fun onClosed(camera: CameraDevice) { if (device === camera) closed.offer(Unit) }
                }, handler)
                answer.poll(3, TimeUnit.SECONDS) as? CameraDevice
            } catch (error: CameraAccessException) {
                if (error.reason != CameraAccessException.CAMERA_IN_USE && error.reason != CameraAccessException.MAX_CAMERAS_IN_USE) throw error
                null
            }
            if (opened != null) { device = opened; return }
            abandoned.set(true)
            check(SystemClock.elapsedRealtime() < end) { "Camera stayed busy" }
            Thread.sleep(120)
        }
    }

    private fun reader(size: PhotoDimensions, format: Int, images: Int) = ImageReader.newInstance(size.width, size.height, format, images).also(readers::add)
    private fun configure(metering: Surface, still: Surface?, maximum: Boolean, raw: Surface? = null) {
        val answer = ArrayBlockingQueue<Any>(1)
        val callback = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(value: CameraCaptureSession) { answer.offer(value) }
            override fun onConfigureFailed(value: CameraCaptureSession) { answer.offer(Unit) }
        }
        val camera = checkNotNull(device)
        if (Build.VERSION.SDK_INT >= 28) {
            val outputs = listOfNotNull(OutputConfiguration(metering), still?.let { OutputConfiguration(it).apply {
                if (maximum && Build.VERSION.SDK_INT >= 31) addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
            } }, raw?.let(::OutputConfiguration))
            camera.createCaptureSession(SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outputs, executor, callback))
        } else @Suppress("DEPRECATION") camera.createCaptureSession(listOfNotNull(metering, still, raw), callback, handler)
        session = await(answer, 6_000, "Session") as? CameraCaptureSession ?: error("This phone refused the requested size")
    }

    /** Automatic focus until [holdFocus] had to change it. */
    private var focusMode = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
    private fun modes(key: CameraCharacteristics.Key<IntArray>) = facts.get(key) ?: intArrayOf()
    private fun builder(template: Int) = checkNotNull(device).createCaptureRequest(template).apply {
        set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
        if (focusMode in modes(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)) set(CaptureRequest.CONTROL_AF_MODE, focusMode)
        set(CaptureRequest.CONTROL_AE_MODE, when {
            settings.torch || facts.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) != true -> CameraMetadata.CONTROL_AE_MODE_ON
            settings.flash == FlashSetting.ON -> CameraMetadata.CONTROL_AE_MODE_ON_ALWAYS_FLASH
            settings.flash == FlashSetting.AUTO -> CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH
            else -> CameraMetadata.CONTROL_AE_MODE_ON
        })
        if (settings.torch) set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_TORCH)
        facts.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)?.let { set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, it.clamp(settings.exposureIndex)) }
        // The slowest lower bound lets the camera expose longer in the dark instead of raising noise.
        facts.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)?.filter { it.upper in 15..30 }
            ?.sortedWith(compareByDescending<android.util.Range<Int>> { it.upper }.thenBy { it.lower })?.firstOrNull()?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
        val subject = subjectRegion()
        if (subject != null) {
            if ((facts.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0) > 0) set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(subject))
            if ((facts.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0) > 0) set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(subject))
        } else if (settings.interest > 1.05f) facts.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)?.let { array ->
            // Without the ratio control, regions refer to the same array that the crop is taken from.
            val shown = settings.interest * if (Build.VERSION.SDK_INT >= 30 && facts.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) != null) 1f else settings.zoom.coerceAtLeast(1f)
            val w = (array.width() / shown).toInt(); val h = (array.height() / shown).toInt()
            val region = arrayOf(android.hardware.camera2.params.MeteringRectangle((array.width() - w) / 2, (array.height() - h) / 2, w, h, android.hardware.camera2.params.MeteringRectangle.METERING_WEIGHT_MAX - 1))
            if ((facts.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0) > 0) set(CaptureRequest.CONTROL_AE_REGIONS, region)
            if ((facts.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0) > 0) set(CaptureRequest.CONTROL_AF_REGIONS, region)
        }
        if (settings.zoom !in 0.99f..1.01f) {
            val range = if (Build.VERSION.SDK_INT >= 30) facts.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) else null
            if (range != null && Build.VERSION.SDK_INT >= 30) set(CaptureRequest.CONTROL_ZOOM_RATIO, range.clamp(settings.zoom))
            else facts.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)?.let { array ->
                val zoom = settings.zoom.coerceIn(1f, facts.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f)
                val w = (array.width() / zoom).toInt(); val h = (array.height() / zoom).toInt(); val x = (array.width() - w) / 2; val y = (array.height() - h) / 2
                set(CaptureRequest.SCALER_CROP_REGION, Rect(x, y, x + w, y + h))
            }
        }
    }
    private fun subjectRegion(): android.hardware.camera2.params.MeteringRectangle? {
        val box = settings.subject ?: return null; val array = facts.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return null
        // With the ratio control, positions refer to what the zoom shows; this session may show more than the viewfinder did.
        val scale = if (Build.VERSION.SDK_INT >= 30 && facts.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) != null) settings.zoom / settings.subjectZoom.coerceAtLeast(0.1f) else 1f
        fun at(value: Int, size: Int) = ((value - size / 2f) * scale + size / 2f).toInt().coerceIn(0, size)
        val left = at(box.left, array.width()); val top = at(box.top, array.height()); val width = at(box.right, array.width()) - left; val height = at(box.bottom, array.height()) - top
        if (width < 8 || height < 8) return null
        return android.hardware.camera2.params.MeteringRectangle(left, top, width, height, android.hardware.camera2.params.MeteringRectangle.METERING_WEIGHT_MAX - 1)
    }
    /**
     * Stops the lens where the picture is sharp, so that it cannot start to search again between the frames of one photograph.
     * Where the phone's continuous focus found nothing, one full search follows. A scene without contrast is photographed anyway.
     */
    private fun holdFocus(active: CameraCaptureSession, repeating: CaptureRequest.Builder) {
        val available = modes(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
        if (CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE !in available) return
        fun trigger(value: Int) { repeating.set(CaptureRequest.CONTROL_AF_TRIGGER, value); active.capture(repeating.build(), watcher, handler); repeating.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE) }
        fun state() = latest.get()?.get(CaptureResult.CONTROL_AF_STATE)
        val ended = setOf(CameraMetadata.CONTROL_AF_STATE_FOCUSED_LOCKED, CameraMetadata.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED)
        trigger(CameraMetadata.CONTROL_AF_TRIGGER_START)
        settle(900, 0) { it.get(CaptureResult.CONTROL_AF_STATE) in ended }
        if (state() != CameraMetadata.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED || CameraMetadata.CONTROL_AF_MODE_AUTO !in available) return
        focusMode = CameraMetadata.CONTROL_AF_MODE_AUTO; repeating.set(CaptureRequest.CONTROL_AF_MODE, focusMode)
        active.setRepeatingRequest(repeating.build(), watcher, handler)
        settle(400, 0) { it.get(CaptureResult.CONTROL_AF_MODE) == focusMode }
        trigger(CameraMetadata.CONTROL_AF_TRIGGER_START)
        settle(1_500, 200) { it.get(CaptureResult.CONTROL_AF_STATE) in ended }
    }
    private val watcher = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) { latest.set(result) }
    }
    /** Waits until exposure and focus settle. A scene that never settles is photographed anyway, as every camera does. */
    private fun settle(millis: Long, minimum: Long = 250, done: (TotalCaptureResult) -> Boolean) {
        val started = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - started < millis) {
            checkpoint()
            if (SystemClock.elapsedRealtime() - started >= minimum && latest.get()?.let(done) == true) return
            Thread.sleep(15)
        }
        checkNotNull(latest.get()) { "No frame arrived" }
    }
    private fun exposed(result: TotalCaptureResult) = result.get(CaptureResult.CONTROL_AE_STATE).let { it == null || it in setOf(CameraMetadata.CONTROL_AE_STATE_CONVERGED, CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED, CameraMetadata.CONTROL_AE_STATE_LOCKED) }
    private fun focused(result: TotalCaptureResult) = result.get(CaptureResult.CONTROL_AF_STATE).let { it == null || it in setOf(CameraMetadata.CONTROL_AF_STATE_PASSIVE_FOCUSED, CameraMetadata.CONTROL_AF_STATE_FOCUSED_LOCKED) ||
        (it == CameraMetadata.CONTROL_AF_STATE_INACTIVE && result.get(CaptureResult.CONTROL_AF_MODE) == CameraMetadata.CONTROL_AF_MODE_OFF) }

    /** The phone's own finished JPEG at [option]'s size, streamed to [file] so that it never occupies the app's heap. */
    fun photo(option: ResolutionOption, file: File, exposing: () -> Unit): SensorPhoto = expose(option, file, null, exposing)
    /** The same exposure also as a DNG in [negative], with everything that a raw developer needs. */
    fun raw(option: ResolutionOption, file: File, negative: File, exposing: () -> Unit): SensorRaw = SensorRaw(expose(option, file, negative, exposing), negative)
    private fun expose(option: ResolutionOption, file: File, negative: File?, exposing: () -> Unit): SensorPhoto {
        val map = checkNotNull(facts.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP))
        val small = map.getOutputSizes(ImageFormat.YUV_420_888).filter { it.width <= 1280 }.maxByOrNull { if (it.width * 3 == it.height * 4 && it.width <= 640) 10_000 + it.width else -it.width } ?: error("No metering size")
        val metering = reader(PhotoDimensions(small.width, small.height), ImageFormat.YUV_420_888, 3)
        metering.setOnImageAvailableListener({ runCatching { it.acquireLatestImage()?.close() } }, handler)
        val still = reader(option.size, ImageFormat.JPEG, 1)
        val answer = ArrayBlockingQueue<Any>(2)
        still.setOnImageAvailableListener({ source ->
            runCatching { source.acquireNextImage().use { answer.offer(store(it, file)) } }.onFailure { answer.offer(it) }
        }, handler)
        val maximum = option.route == SensorRoute.MAXIMUM_SENSOR
        val images = ArrayBlockingQueue<Any>(1); val results = ArrayBlockingQueue<Any>(1)
        val sensor = if (negative == null) null else reader(checkNotNull(map.getOutputSizes(ImageFormat.RAW_SENSOR)?.maxByOrNull { it.width.toLong() * it.height }).let { PhotoDimensions(it.width, it.height) }, ImageFormat.RAW_SENSOR, 1)
        sensor?.setOnImageAvailableListener({ source -> runCatching { images.offer(source.acquireNextImage()) } }, handler)
        configure(metering.surface, still.surface, maximum, sensor?.surface)
        val active = checkNotNull(session)
        val repeating = builder(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(metering.surface) }
        active.setRepeatingRequest(repeating.build(), watcher, handler)
        settle(2_500) { exposed(it) && focused(it) }
        holdFocus(active, repeating)
        val flash = settings.flash == FlashSetting.ON || (settings.flash == FlashSetting.AUTO && latest.get()?.get(CaptureResult.CONTROL_AE_STATE) == CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED)
        if (flash && !settings.torch) {
            // The metering flash decides how strong the real one must be.
            repeating.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_START)
            active.capture(repeating.build(), watcher, handler)
            settle(2_500, 500) { it.get(CaptureResult.CONTROL_AE_STATE) != CameraMetadata.CONTROL_AE_STATE_PRECAPTURE }
        }
        exposing()
        val request = builder(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
            addTarget(still.surface); set(CaptureRequest.JPEG_QUALITY, JpegCapturePolicy.JPEG_QUALITY.toByte())
            sensor?.let { addTarget(it.surface); set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE, CameraMetadata.STATISTICS_LENS_SHADING_MAP_MODE_ON) }
            if (maximum && Build.VERSION.SDK_INT >= 31) set(CaptureRequest.SENSOR_PIXEL_MODE, CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION)
        }
        active.capture(request.build(), object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) { results.offer(result) }
            override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) { answer.offer(IllegalStateException("Capture failed ${failure.reason}")) }
        }, handler)
        val stored = await(answer, 25_000, "Photo")
        if (stored is Throwable) throw stored
        if (negative != null) {
            val turned = when (rotation) { 90 -> ExifInterface.ORIENTATION_ROTATE_90; 180 -> ExifInterface.ORIENTATION_ROTATE_180; 270 -> ExifInterface.ORIENTATION_ROTATE_270; else -> ExifInterface.ORIENTATION_NORMAL }
            (await(images, 10_000, "Raw data") as Image).use { image -> DngCreator(facts, await(results, 5_000, "Raw description") as TotalCaptureResult).use { creator -> creator.setOrientation(turned)
                FileOutputStream(negative).use { creator.writeImage(it, image); it.fd.sync() } } }
        }
        return SensorPhoto(file, stored as TransferReceipt, rotation)
    }
    private fun store(image: Image, file: File): TransferReceipt {
        val buffer = image.planes[0].buffer.duplicate()
        // Some phones pad the buffer after the end marker; the padding is not part of the photograph.
        var end = buffer.limit(); val lowest = maxOf(buffer.position() + 4, end - 4 * 1024 * 1024)
        while (end > lowest && !(buffer.get(end - 1) == 0xd9.toByte() && buffer.get(end - 2) == 0xff.toByte())) end--
        check(end > lowest) { "Incomplete JPEG" }
        buffer.limit(end)
        val digest = MessageDigest.getInstance("SHA-256"); val chunk = ByteArray(64 * 1024); val length = buffer.remaining().toLong()
        FileOutputStream(file).use { output ->
            while (buffer.hasRemaining()) { val count = minOf(chunk.size, buffer.remaining()); buffer.get(chunk, 0, count); digest.update(chunk, 0, count); output.write(chunk, 0, count) }
            output.fd.sync()
        }
        return TransferReceipt(length, digest.digest().joinToString("") { "%02x".format(it) })
    }

    /** Same-exposure full-size frames. A single stream at any size is guaranteed on every hardware level. */
    fun burst(size: PhotoDimensions, frames: MutableList<YuvFrame>, exposing: () -> Unit): SensorBurst {
        val source = reader(size, ImageFormat.YUV_420_888, 3)
        val from = AtomicReference<Long?>(null); val count = AtomicInteger(); val done = ArrayBlockingQueue<Any>(2)
        source.setOnImageAvailableListener({ reader ->
            runCatching { reader.acquireNextImage()?.use { image ->
                val start = from.get()
                if (start != null && image.timestamp >= start && count.get() < frames.size) { BurstImages.copy(image, frames[count.get()]); if (count.incrementAndGet() == frames.size) done.offer(Unit) }
            } }.onFailure { done.offer(it) }
        }, handler)
        configure(source.surface, null, false)
        val active = checkNotNull(session)
        val request = builder(CameraDevice.TEMPLATE_PREVIEW).apply {
            addTarget(source.surface)
            // The engine measures and removes noise itself; strong smoothing before it would destroy detail for good.
            val noise = modes(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
            listOf(CameraMetadata.NOISE_REDUCTION_MODE_MINIMAL, CameraMetadata.NOISE_REDUCTION_MODE_FAST).firstOrNull { it in noise }?.let { set(CaptureRequest.NOISE_REDUCTION_MODE, it) }
            if (CameraMetadata.EDGE_MODE_OFF in modes(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)) set(CaptureRequest.EDGE_MODE, CameraMetadata.EDGE_MODE_OFF)
        }
        active.setRepeatingRequest(request.build(), watcher, handler)
        settle(2_500) { exposed(it) && focused(it) }
        holdFocus(active, request)
        // One exposure and white balance for the whole burst; frames that still differ are rejected by the engine.
        val longer = if (settings.resting) unhurried() else null
        if (longer != null) { request.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF); request.set(CaptureRequest.SENSOR_SENSITIVITY, longer.first); request.set(CaptureRequest.SENSOR_EXPOSURE_TIME, longer.second); request.set(CaptureRequest.SENSOR_FRAME_DURATION, longer.second) }
        else if (facts.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true) request.set(CaptureRequest.CONTROL_AE_LOCK, true)
        if (facts.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) == true) request.set(CaptureRequest.CONTROL_AWB_LOCK, true)
        val locked = AtomicReference<TotalCaptureResult?>(null)
        exposing()
        active.setRepeatingRequest(request.build(), object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                if (locked.compareAndSet(null, result)) from.set(result.get(CaptureResult.SENSOR_TIMESTAMP) ?: 0)
            }
        }, handler)
        val answer = await(done, if (longer != null) 40_000 else 15_000, "Burst")
        if (answer is Throwable) throw answer
        return SensorBurst(frames, rotation, metadata(locked.get()))
    }

    /** The light of this moment with less sensitivity and more time, where the phone lets an app choose both. */
    private fun unhurried(): Pair<Int, Long>? {
        val seen = latest.get() ?: return null; val isos = facts.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE) ?: return null; val times = facts.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) ?: return null
        if (CameraMetadata.CONTROL_AE_MODE_OFF !in modes(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES) || CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR !in modes(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)) return null
        val boost = (if (android.os.Build.VERSION.SDK_INT >= 24) seen.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) else null) ?: 100
        return Resting.exposure(((seen.get(CaptureResult.SENSOR_SENSITIVITY) ?: return null).toLong() * boost / 100).toInt(), seen.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: return null, isos.lower..isos.upper, times.upper)
    }
    /**
     * Several finished photos with one exposure, for phones that give their full picture only as a JPEG. They go to files,
     * because a phone may need a second for each and compressed they take little room.
     */
    fun stills(size: PhotoDimensions, files: List<File>, exposing: () -> Unit): SensorStills {
        val map = checkNotNull(facts.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP))
        val small = map.getOutputSizes(ImageFormat.YUV_420_888).filter { it.width <= 1280 }.maxByOrNull { if (it.width * 3 == it.height * 4 && it.width <= 640) 10_000 + it.width else -it.width } ?: error("No metering size")
        val metering = reader(PhotoDimensions(small.width, small.height), ImageFormat.YUV_420_888, 3)
        metering.setOnImageAvailableListener({ runCatching { it.acquireLatestImage()?.close() } }, handler)
        val still = reader(size, ImageFormat.JPEG, 2); val answers = ArrayBlockingQueue<Any>(files.size * 2); val count = AtomicInteger()
        still.setOnImageAvailableListener({ source ->
            runCatching { source.acquireNextImage().use { store(it, files[count.getAndIncrement()]) } }.onSuccess { answers.offer(Unit) }.onFailure { answers.offer(it) }
        }, handler)
        configure(metering.surface, still.surface, false)
        val active = checkNotNull(session)
        val repeating = builder(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(metering.surface) }
        active.setRepeatingRequest(repeating.build(), watcher, handler)
        settle(2_500) { exposed(it) && focused(it) }
        holdFocus(active, repeating)
        fun lock(request: CaptureRequest.Builder) {
            if (facts.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true) request.set(CaptureRequest.CONTROL_AE_LOCK, true)
            if (facts.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) == true) request.set(CaptureRequest.CONTROL_AWB_LOCK, true)
        }
        lock(repeating); active.setRepeatingRequest(repeating.build(), watcher, handler)
        exposing()
        val request = builder(CameraDevice.TEMPLATE_STILL_CAPTURE).apply { addTarget(still.surface); lock(this); set(CaptureRequest.JPEG_QUALITY, 97.toByte()) }.build()
        val first = AtomicReference<TotalCaptureResult?>(null)
        // One after the other: a queue of full-size photos would exceed what such phones can hold.
        for (index in files.indices) {
            active.capture(request, object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) { first.compareAndSet(null, result) }
                override fun onCaptureFailed(session: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) { answers.offer(IllegalStateException("Capture failed ${failure.reason}")) }
            }, handler)
            val answer = await(answers, 12_000, "Photo ${index + 1}")
            if (answer is Throwable) throw answer
        }
        return SensorStills(files, rotation, metadata(first.get()))
    }
    private fun metadata(result: TotalCaptureResult?) = SensorMetadata(result?.get(CaptureResult.SENSOR_EXPOSURE_TIME), result?.get(CaptureResult.SENSOR_SENSITIVITY),
        result?.get(CaptureResult.LENS_APERTURE), result?.get(CaptureResult.LENS_FOCAL_LENGTH), System.currentTimeMillis())

    /** Returns only after the camera is free again, so that the viewfinder can reopen it. */
    override fun close() {
        runCatching { session?.close() }
        device?.let { camera -> camera.close(); closed.poll(3, TimeUnit.SECONDS) }
        readers.forEach { runCatching { it.close() } }
        thread.quitSafely()
    }
}
