package com.precisioncam.app

import android.media.*
import android.net.Uri
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.*
import com.precisioncam.core.camera.*
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.hypot
import kotlin.math.sqrt

/** Films made here, with a known movement, go through the phone's own codecs and graphics. The virtual camera proves the way from the shutter to the gallery, never quality. */
@RunWith(AndroidJUnit4::class)
class VideoFinishLabTest {
    private val context = advancedLabContext()
    private var last: CameraUiState? = null; private var keep = false
    /** The public log shows no messages, so a failure leaves its place and the camera's state as numbers. */
    @JvmField @org.junit.Rule val report = object : org.junit.rules.TestWatcher() {
        override fun failed(error: Throwable, description: org.junit.runner.Description) { advancedLabLog(org.json.JSONObject().put("kind", "VIDEO").put("camera_ordinal", 0).put("status", "FAILED")
            .put("failed_line", error.stackTrace.lastOrNull { it.className.startsWith(VideoFinishLabTest::class.java.name) }?.lineNumber ?: 0).put("mode_ordinal", last?.shownMode?.ordinal ?: 99).put("notice_ordinal", last?.notice?.ordinal ?: 99)
            .put("preview_ordinal", last?.camera?.preview?.ordinal ?: 99).put("finish_ordinal", last?.finishing?.kind?.ordinal ?: 99).put("finish_percent", ((last?.finishing?.progress ?: 0f) * 100).toInt())) }
    }
    private val width = 480; private val height = 368; private val span = 1_700; private val tall = 460
    /** One wide scene with detail of several sizes, of which every frame shows a part. */
    private val scene = ByteArray(span * tall).also { scene ->
        fun grain(x: Int, y: Int, seed: Int): Int { var h = x * 374_761_393 + y * 668_265_263 + seed * 69_069; h = (h xor (h ushr 13)) * 1_274_126_177; return (h xor (h ushr 16)) and 255 }
        for (y in 0 until tall) for (x in 0 until span) { var sum = 0f; for ((k, cell) in intArrayOf(12, 37, 90).withIndex()) { val fx = x % cell / cell.toFloat(); val fy = y % cell / cell.toFloat(); val gx = x / cell; val gy = y / cell
            sum += (grain(gx, gy, k) * (1 - fx) + grain(gx + 1, gy, k) * fx) * (1 - fy) + (grain(gx, gy + 1, k) * (1 - fx) + grain(gx + 1, gy + 1, k) * fx) * fy }
            scene[y * span + x] = (20 + sum / 3 * 0.85f).toInt().toByte() }
    }
    private fun film(frames: Int, light: Float = 1f, gap: Long = 33_333L, pump: (Int) -> Float = { 1f }, place: (Int) -> Pair<Int, Int>): File {
        val file = File.createTempFile("film", ".mp4", context.cacheDir); val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC); val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            codec.configure(MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply { setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000); setInteger(MediaFormat.KEY_FRAME_RATE, 30); setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1) }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start(); val info = MediaCodec.BufferInfo(); var fed = 0; var track = -1; val end = SystemClock.elapsedRealtime() + 40_000
            while (true) { check(SystemClock.elapsedRealtime() < end) { "Encoder stands still" }
                if (fed <= frames) { val slot = codec.dequeueInputBuffer(1_000); if (slot >= 0) {
                    if (fed == frames) codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    else { val (left, top) = place(fed); val own = pump(fed); val image = checkNotNull(codec.getInputImage(slot))
                        for ((k, plane) in image.planes.withIndex()) { val w = if (k == 0) width else width / 2; val h = if (k == 0) height else height / 2
                            for (y in 0 until h) for (x in 0 until w) plane.buffer.put(y * plane.rowStride + x * plane.pixelStride, if (k == 0) (16 + (scene[(y + top) * span + x + left].toInt() and 255) * light * own).toInt().coerceAtMost(255).toByte() else 128.toByte()) }
                        codec.queueInputBuffer(slot, 0, width * height * 3 / 2, fed * gap, 0) }
                    fed++ } }
                val ready = codec.dequeueOutputBuffer(info, 1_000)
                if (ready == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = muxer.addTrack(codec.outputFormat); muxer.start() }
                if (ready < 0) continue
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) muxer.writeSampleData(track, checkNotNull(codec.getOutputBuffer(ready)), info)
                codec.releaseOutputBuffer(ready, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break }
            muxer.stop()
        } finally { codec.release(); muxer.release() }
        return file
    }
    /** The middle brightness of every single frame. */
    private fun VideoFinisher.levels(file: File): List<Double> { val facts = recorded(file.toUri()); return VideoGl(null).use { gl -> val greys = VideoFinisher.Greys(gl, facts.width, facts.height)
        FrameReader(context, file.toUri(), gl.input, false).use { reader -> buildList { while (reader.next() != null) { gl.receive(); val grey = greys.take(); add(grey.data.sumOf { it.toInt() and 255 } / grey.data.size.toDouble()) } } } } }
    private fun VideoFinisher.moves(file: File) = watch(file.toUri(), recorded(file.toUri()), false, {}, { false })
    /** How much the speed changes from frame to frame: what the eye sees as shaking. */
    private fun shaking(motions: List<FrameMotion>): Double = motions.drop(1).zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.let { changes -> sqrt(changes.sumOf { it * it } / changes.size) }

    @Test fun aShakingFilmBecomesCalmAndKeepsItsLength() {
        val random = java.util.Random(7); val source = film(75) { 200 + it * 2 + random.nextInt(9) - 4 to 45 + random.nextInt(9) - 4 }; val result = File.createTempFile("calm", ".mp4", context.cacheDir)
        try {
            val finisher = VideoFinisher(context); val before = finisher.moves(source); assertEquals(75, before.times.size); val began = SystemClock.elapsedRealtime()
            val made = finisher.finish(source.toUri(), VideoFinish.STEADY, SteadyChoice.STRONG, result, {}, { false }); val millis = SystemClock.elapsedRealtime() - began
            val after = finisher.moves(result); val was = shaking(before.motions); val now = shaking(after.motions)
            advancedLabLog(org.json.JSONObject().put("kind", "VIDEO").put("camera_ordinal", 0).put("status", "FINISHED").put("frames", made.frames).put("processing_ms", millis.toInt()).put("shaking_before_millionths", (was * 1e6).toInt()).put("shaking_after_millionths", (now * 1e6).toInt()))
            assertEquals(75, after.times.size); assertTrue("Shaking $was, afterwards $now", now < was * 0.4)
            val facts = finisher.recorded(result.toUri()); assertEquals(width to height, facts.width to facts.height)
        } finally { source.delete(); result.delete() }
    }
    /** Two plain photos become a film. It shows the first, then the second, upright, and an interrupted one goes on where it stopped. */
    @Test fun photosBecomeAFilmThatCanBeInterrupted() {
        val result = File.createTempFile("photos", ".mp4", context.cacheDir); val folder = File(context.cacheDir, "photo-film-${System.nanoTime()}")
        val photos = listOf(android.graphics.Color.rgb(200, 70, 40), android.graphics.Color.rgb(40, 70, 200)).map { shade -> File.createTempFile("photo", ".jpg", context.cacheDir).also { file -> val picture = android.graphics.Bitmap.createBitmap(900, 1200, android.graphics.Bitmap.Config.ARGB_8888); picture.eraseColor(shade); file.outputStream().use { picture.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }; picture.recycle() } }
        try {
            val chosen = photos.map { Chosen(it.toUri().toString(), 0.5f, 0.5f) }; var reached = 0f; val began = SystemClock.elapsedRealtime()
            try { FilmMaker(context).make(chosen, "", result, folder, { reached = it }, { reached > 0.3f }); fail("Not interrupted") } catch (_: java.util.concurrent.CancellationException) { }
            var first = -1f; FilmMaker(context).make(chosen, "", result, folder, { if (first < 0) first = it }, { false }); val millis = SystemClock.elapsedRealtime() - began
            val plan = com.precisioncam.core.library.FilmPlan(chosen.map { it.x to it.y }); val facts = VideoFinisher(context).recorded(result.toUri())
            advancedLabLog(org.json.JSONObject().put("kind", "VIDEO").put("camera_ordinal", 0).put("status", "FINISHED").put("frames", plan.frames).put("processing_ms", millis.toInt()))
            assertTrue("Went on at $first", first > 0.1f); assertEquals(90, facts.rotation); assertTrue(facts.width > facts.height)
            MediaMetadataRetriever().apply { setDataSource(result.path) }.let { film -> try {
                val length = film.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong(); assertEquals(plan.frames * 1_000.0 / 30, length.toDouble(), 120.0)
                val early = checkNotNull(film.getFrameAtTime(1_500_000, MediaMetadataRetriever.OPTION_CLOSEST)); val late = checkNotNull(film.getFrameAtTime((length - 1_500) * 1_000, MediaMetadataRetriever.OPTION_CLOSEST)); assertTrue(early.height > early.width)
                for ((frame, warm) in listOf(early to true, late to false)) { val shade = frame.getPixel(frame.width / 2, frame.height / 2); val red = android.graphics.Color.red(shade); val blue = android.graphics.Color.blue(shade); assertTrue("Red $red, blue $blue", if (warm) red > blue + 80 else blue > red + 80) }
            } finally { film.release() } }
        } finally { result.delete(); photos.forEach { it.delete() }; folder.deleteRecursively() }
    }
    /** Nobody is in this film, so it only shows that the light follows the recording through the phone's own graphics. */
    @Test fun aDarkFilmIsOpenedAndABrightOneIsLeftAlone() {
        val finisher = VideoFinisher(context); val result = File.createTempFile("light", ".mp4", context.cacheDir)
        try { for ((light, wanted) in listOf(0.22f to 1.12..1.6, 1f to 0.94..1.09)) {
            val source = film(40, light) { 200 + it * 2 to 45 }
            try { finisher.finish(source.toUri(), VideoFinish.STEADY, SteadyChoice.NORMAL, result, {}, { false }); val before = finisher.levels(source); val after = finisher.levels(result); assertEquals(before.size, after.size); val gains = before.zip(after) { a, b -> b / a }
                advancedLabLog(org.json.JSONObject().put("kind", "VIDEO").put("camera_ordinal", 0).put("status", "FINISHED").put("frames", after.size).put("light_least_millionths", (gains.min() * 1e6).toInt()).put("light_most_millionths", (gains.max() * 1e6).toInt()))
                assertTrue("Light $light became ${gains.min()} to ${gains.max()} times as bright", gains.all { it in wanted }) } finally { source.delete() } }
        } finally { result.delete() }
    }
    /** The camera suddenly takes more light in the middle of a pan. Afterwards that takes its time, and thirty frames a second have become sixty. */
    @Test fun aPumpingFilmBecomesEvenAndSmooth() {
        val source = film(80, 0.7f, pump = { if (it < 40) 1f else if (it < 46) 1 + (it - 39) * 0.08f else 1.48f }) { 200 + it * 2 to 45 }; val result = File.createTempFile("even", ".mp4", context.cacheDir)
        try {
            val finisher = VideoFinisher(context); val before = finisher.levels(source); finisher.finish(source.toUri(), VideoFinish.STEADY, SteadyChoice.NORMAL, result, {}, { false }, smooth = true); val after = finisher.levels(result)
            // Over a tenth of a second, which is three frames before and six afterwards.
            fun quickest(of: List<Double>, step: Int) = of.indices.drop(step).maxOf { kotlin.math.abs(kotlin.math.ln(of[it] / of[it - step])) }
            val was = quickest(before, 3); val now = quickest(after, 6)
            advancedLabLog(org.json.JSONObject().put("kind", "VIDEO").put("camera_ordinal", 0).put("status", "FINISHED").put("frames", after.size).put("light_least_millionths", (now * 1e6).toInt()).put("light_most_millionths", (was * 1e6).toInt()))
            assertEquals(159, after.size); assertTrue("Light jumped by $was, afterwards by $now", now < was * 0.5); assertEquals(finisher.recorded(source.toUri()).durationMillis.toDouble(), finisher.recorded(result.toUri()).durationMillis.toDouble(), 60.0)
        } finally { source.delete(); result.delete() }
    }
    /** Android ends the app in the middle. Afterwards nothing that was finished is made again, and the film has neither a gap nor a repeated picture. */
    @Test fun interruptedWorkGoesOnWhereItStopped() {
        val source = film(75) { 200 + it * 2 to 45 }; val result = File.createTempFile("resumed", ".mp4", context.cacheDir); val folder = File(context.cacheDir, "unfinished-test").apply { deleteRecursively() }
        try {
            for (part in listOf(0.2f, 0.6f, 0.8f)) { var reached = 0f
                // A new finisher each time, because a new process remembers nothing.
                try { VideoFinisher(context).finish(source.toUri(), VideoFinish.STEADY, SteadyChoice.NORMAL, result, { reached = it }, { reached > part }, folder = folder); fail("Not interrupted") } catch (_: java.util.concurrent.CancellationException) { } }
            val held = File(folder, "index").length() / 16; var first = -1f; val finisher = VideoFinisher(context)
            val made = finisher.finish(source.toUri(), VideoFinish.STEADY, SteadyChoice.NORMAL, result, { if (first < 0) first = it }, { false }, folder = folder); val seen = finisher.moves(result)
            advancedLabLog(org.json.JSONObject().put("kind", "VIDEO").put("camera_ordinal", 0).put("status", "FINISHED").put("frames", seen.times.size).put("held_frames", held).put("finish_percent", (first * 100).toInt()))
            assertTrue("Only $held pictures were kept", held > 20); assertTrue("Started over at $first", first > 0.5f); assertEquals(75, made.frames); assertEquals(75, seen.times.size)
            val steps = seen.times.toList().zipWithNext { a, b -> b - a }; assertTrue("$steps", steps.all { it in 30_000L..37_000L })
            // The pan goes on evenly over the places where the work was interrupted.
            assertTrue(seen.motions.drop(8).dropLast(4).all { kotlin.math.abs(it.x) * width in 0.8..3.5 })
        } finally { source.delete(); result.delete(); folder.deleteRecursively() }
    }
    /** The owner leaves the app while a recording is still being worked on. */
    @Test fun workGoesOnAfterTheAppIsClosed() {
        val videos = VideoRepository(context); val old = videos.published().map { it.uri }.toSet(); val queue = VideoFinishQueue.of(context)
        try {
            withCamera { scenario, _, _ -> scenario.onActivity { camera(it).selectMode(CameraMode.VIDEO) }; await(scenario, "Video") { it.shownMode == CameraMode.VIDEO && idle(it) }
                scenario.onActivity { camera(it).setVideoSteady(SteadyChoice.NORMAL) }; record(scenario, CameraMode.VIDEO); keep = true }
            val began = SystemClock.elapsedRealtime(); var left = 1; var served = false
            while (left > 0 && SystemClock.elapsedRealtime() - began < 120_000) { androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync { left = queue.left; served = served || Processing.service != null }; Thread.sleep(100) }
            advancedLabLog(org.json.JSONObject().put("kind", "VIDEO").put("camera_ordinal", 0).put("status", "FINISHED").put("processing_ms", SystemClock.elapsedRealtime() - began).put("service_seen", if (served) 1 else 0).put("jobs_left", left))
            assertEquals(0, left); assertTrue("No service held the app", served); assertTrue(videos.published().any { it.uri !in old && it.finish == VideoFinish.STEADY })
        } finally { keep = false; videos.published().filter { it.uri !in old }.forEach { context.contentResolver.delete(it.uri, null, null) } }
    }
    /** The copy of a long recording can wait for the charger. Whatever is short, and whatever the owner asks for, goes on. */
    @Test fun aLongVideoWaitsForTheCharger() {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation(); val queue = VideoFinishQueue.of(context); val videos = VideoRepository(context); val old = videos.published().map { it.uri }.toSet()
        fun battery(words: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("dumpsys battery $words")).use { it.readBytes() }
        fun <T> main(read: () -> T): T { var value: T? = null; instrumentation.runOnMainSync { value = read() }; @Suppress("UNCHECKED_CAST") return value as T }
        fun until(what: String, met: () -> Boolean) { val end = SystemClock.elapsedRealtime() + 60_000; while (!main(met)) { assertTrue("$what: ${main { queue.state }}", SystemClock.elapsedRealtime() < end); Thread.sleep(100) } }
        val long = film(66, gap = 2_000_000L) { 200 to 45 }; val short = film(40) { 200 to 45 }; val before = main { queue.onlyCharging }
        try {
            battery("unplug"); Thread.sleep(2_500); main { queue.onlyCharging = true; queue.add(FinishJob(long.toUri(), VideoFinish.STEADY, SteadyChoice.NORMAL)) }
            until("It should rest") { queue.state.resting == 1 && queue.left == 0 && queue.state.active == null }
            val done = main { queue.state.done }; main { queue.add(FinishJob(short.toUri(), VideoFinish.STEADY, SteadyChoice.NORMAL)) }
            until("The short one should pass it") { queue.state.done > done }; assertEquals(1, main { queue.state.resting }); assertEquals(setOf(long.toUri()), main { queue.sources() })
            main { queue.hurry() }; until("Now it should be made") { queue.sources().isEmpty() }
        } finally { battery("reset"); main { queue.onlyCharging = before }; long.delete(); short.delete(); videos.published().filter { it.uri !in old }.forEach { context.contentResolver.delete(it.uri, null, null) } }
    }
    @Test fun timeLapseAndSlowMotionChangeTheLengthOnly() {
        val source = film(60) { 200 + it * 3 to 45 }; val result = File.createTempFile("speed", ".mp4", context.cacheDir)
        try {
            val finisher = VideoFinisher(context); val length = finisher.recorded(source.toUri()).durationMillis
            val fast = finisher.finish(source.toUri(), VideoFinish.TIME_LAPSE, SteadyChoice.NORMAL, result, {}, { false }); assertTrue(fast.speed > 1); assertEquals(length / fast.speed.toDouble(), finisher.recorded(result.toUri()).durationMillis.toDouble(), 200.0)
            val slow = finisher.finish(source.toUri(), VideoFinish.SLOW_MOTION, SteadyChoice.NORMAL, result, {}, { false }); assertEquals(2, slow.speed); val seen = finisher.moves(result); assertEquals(length * 2.0, finisher.recorded(result.toUri()).durationMillis.toDouble(), 200.0)
            // Made pictures lie halfway: the scene keeps moving and does not stand still on every second one.
            val steps = seen.motions.drop(8).dropLast(4).map { kotlin.math.abs(it.x) * width }; assertTrue("$steps", steps.count { it in 0.5..2.8 } > steps.size * 0.8)
        } finally { source.delete(); result.delete() }
    }
    @Test fun aSweepBecomesOneWidePicture() {
        val source = film(90) { 20 + it * 12 to 45 }
        try { val picture = checkNotNull(VideoFinisher(context).panorama(source.toUri(), 50.0, 3_000_000, {}, { false }))
            assertTrue("${picture.width} × ${picture.height}", picture.width > picture.height * 2.5) } finally { source.delete() }
    }

    private fun camera(activity: MainActivity) = ViewModelProvider(activity)[CameraViewModel::class.java].camera
    /** Gives up after ninety seconds in which [step] did not change, or four minutes in all: work that goes on slowly is not work that stands still. */
    private fun await(scenario: ActivityScenario<MainActivity>, what: String, step: (CameraUiState) -> Any = {}, check: (CameraUiState) -> Boolean): CameraUiState {
        val latest = SystemClock.elapsedRealtime() + 240_000; var end = SystemClock.elapsedRealtime() + 90_000; var now: CameraUiState? = null; var reached: Any? = null
        while (SystemClock.elapsedRealtime() < minOf(end, latest)) { scenario.onActivity { now = camera(it).ui }; last = now; if (check(now!!)) return now!!
            val here = step(now!!); if (here != reached) { reached = here; end = SystemClock.elapsedRealtime() + 90_000 }; Thread.sleep(100) }
        throw AssertionError("$what: preview=${now!!.camera.preview} mode=${now!!.shownMode} notice=${now!!.notice} finishing=${now!!.finishing.kind} recording=${now!!.recording.error}")
    }
    private fun idle(s: CameraUiState) = s.camera.preview == PreviewLifecycle.ACTIVE && !s.controlsBusy && !s.ioBusy && !s.captureInFlight && s.sensor == null && s.processing == null && s.improvement.active == null && s.improvement.waiting == 0 && !s.recording.storageBusy && !s.camera.video.busy
    private fun <T> withCamera(test: (ActivityScenario<MainActivity>, () -> Set<Uri>, () -> List<PublishedVideo>) -> T): T {
        val photos = PhotoRepository(context); val videos = VideoRepository(context); val oldPhotos = photos.published().map { it.uri }.toSet(); val oldVideos = videos.published().map { it.uri }.toSet()
        fun newPhotos() = photos.published().map { it.uri }.toSet() - oldPhotos
        fun newVideos() = videos.published().filterNot { it.uri in oldVideos }
        try { return ActivityScenario.launch(MainActivity::class.java).use { scenario -> await(scenario, "Ready", check = ::idle); scenario.onActivity { camera(it).selectProfile(PhotoProfile.NATURAL); camera(it).setKeepOriginals(true) }; test(scenario, ::newPhotos, ::newVideos) } }
        finally { if (!keep) (newPhotos() + newVideos().map { it.uri }).forEach { context.contentResolver.delete(it, null, null) } }
    }
    @Test fun everyPhotoModeOfTheLibraryTakesAPhoto() = withCamera { scenario, photos, _ ->
        for (mode in listOf(CameraMode.MACRO, CameraMode.DOCUMENT, CameraMode.HIGH_RESOLUTION, CameraMode.RAW_DNG)) {
            var offered = false; scenario.onActivity { offered = camera(it).ui.offered(mode); if (offered) camera(it).selectMode(mode) }
            if (!offered) { assertEquals("Only RAW depends on the maker", CameraMode.RAW_DNG, mode); continue }
            await(scenario, "$mode chosen") { it.shownMode == mode && idle(it) }; val before = photos(); val negatives = negatives()
            // Macro has just asked for its zoom, and the shutter waits for the lens.
            await(scenario, "$mode shoots") { var taken = false; scenario.onActivity { taken = camera(it).shoot() }; taken }
            await(scenario, "$mode stored") { idle(it) && photos().size > before.size }
            if (mode == CameraMode.RAW_DNG) { val made = negatives() - negatives; try { assertEquals("A DNG beside the photo", 1, made.size) } finally { made.forEach { context.contentResolver.delete(it, null, null) } } }
        }
    }
    private fun negatives(): Set<Uri> { val base = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return context.contentResolver.query(base, arrayOf("_id"), "mime_type = ?", arrayOf("image/x-adobe-dng"), null)!!.use { rows -> buildSet { while (rows.moveToNext()) add(android.content.ContentUris.withAppendedId(base, rows.getLong(0))) } } }
    private fun record(scenario: ActivityScenario<MainActivity>, mode: CameraMode) {
        scenario.onActivity { camera(it).selectMode(mode) }; await(scenario, "$mode chosen") { it.shownMode == mode && idle(it) }
        // Stopped from the main thread itself. Asked from outside, a busy machine stopped only after up to twenty seconds, and all of them had to be finished.
        val recorded = java.util.concurrent.CountDownLatch(1); val main = android.os.Handler(android.os.Looper.getMainLooper()); val end = SystemClock.elapsedRealtime() + 90_000
        scenario.onActivity { activity ->
            val camera = camera(activity); camera.startVideo()
            main.post(object : Runnable { override fun run() { val now = camera.ui
                if (now.camera.video.phase == RecordingState.RECORDING && now.recording.elapsedNanos > 1_500_000_000) { camera.stopVideo(); recorded.countDown() } else if (SystemClock.elapsedRealtime() < end) main.postDelayed(this, 50) } })
        }
        assertTrue("$mode records", recorded.await(95, java.util.concurrent.TimeUnit.SECONDS)); val stored = await(scenario, "$mode stored") { !it.camera.video.busy && !it.recording.storageBusy }
        assertTrue("${stored.camera.video.result}", stored.camera.video.result is RecordingResult.Published)
    }
    @Test fun recordingsAreFinishedInTheBackgroundAndStored() = withCamera { scenario, _, videos ->
        scenario.onActivity { camera(it).selectMode(CameraMode.VIDEO) }; await(scenario, "Video") { it.shownMode == CameraMode.VIDEO && idle(it) }
        scenario.onActivity { camera(it).setVideoSteady(SteadyChoice.STRONG); assertEquals(SteadyChoice.STRONG, camera(it).ui.recording.steady) }
        for ((mode, finish) in listOf(CameraMode.VIDEO to VideoFinish.STEADY, CameraMode.SLOW_MOTION to VideoFinish.SLOW_MOTION, CameraMode.TIME_LAPSE to VideoFinish.TIME_LAPSE)) {
            record(scenario, mode)
            val left = SystemClock.elapsedRealtime()
            await(scenario, "$mode finished", { it.finishing.progress to it.finishing.done }) { state -> check(state.finishing.failed == null) { "${state.finishing}" }; state.finishing.active == null && state.finishing.waiting == 0 && videos().any { it.finish == finish } }
            advancedLabLog(org.json.JSONObject().put("kind", "VIDEO").put("camera_ordinal", 0).put("status", "FINISHED").put("mode_ordinal", mode.ordinal).put("processing_ms", SystemClock.elapsedRealtime() - left))
            val made = videos().single { it.finish == finish }; val source = checkNotNull(made.source); assertTrue(VideoRepository(context).inspect(made.uri).durationMillis > 0)
            assertEquals("Only a time-lapse replaces its recording", mode != CameraMode.TIME_LAPSE, videos().any { it.uri == source })
        }
    }
}
