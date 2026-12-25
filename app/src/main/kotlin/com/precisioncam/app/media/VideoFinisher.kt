package com.precisioncam.app.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.precisioncam.core.processing.PersonFinder
import com.precisioncam.core.processing.PersonMap
import com.precisioncam.core.processing.Reduced
import com.precisioncam.core.video.*
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Facts about a stored recording that every step needs. */
internal class Recorded(val width: Int, val height: Int, val rotation: Int, val durationMillis: Long, val format: MediaFormat)

/** Reads the frames of a recording one after the other onto a surface. */
internal class FrameReader(context: Context, uri: Uri, surface: android.view.Surface, private val keyFramesOnly: Boolean) : AutoCloseable {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var fed = false
    init {
        try {
            context.contentResolver.openFileDescriptor(uri, "r").use { extractor.setDataSource(checkNotNull(it).fileDescriptor) }
            val track = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
            extractor.selectTrack(track); val format = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
            // The picture is turned by a mark in the file, not here.
            format.setInteger(MediaFormat.KEY_ROTATION, 0)
            try { codec.configure(format, surface, null, 0); codec.start() } catch (error: Exception) { codec.release(); throw error }
        } catch (error: Exception) { extractor.release(); throw error }
    }
    /** Draws the next frame and returns its time in microseconds, or null after the last one. */
    fun next(): Long? {
        var idle = 0
        while (true) {
            if (!fed) { val slot = codec.dequeueInputBuffer(0); if (slot >= 0) { val buffer = checkNotNull(codec.getInputBuffer(slot))
                while (keyFramesOnly && extractor.sampleTime >= 0 && extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC == 0) extractor.advance()
                val count = extractor.readSampleData(buffer, 0)
                if (count < 0) { codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { codec.queueInputBuffer(slot, 0, count, extractor.sampleTime, 0); extractor.advance() } } }
            val ready = codec.dequeueOutputBuffer(info, 5_000)
            if (ready < 0) { if (++idle > 2_000) throw IOException("Decoder stands still"); continue }
            val last = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0; val drawn = info.size > 0 || !last
            codec.releaseOutputBuffer(ready, drawn); if (drawn) return info.presentationTimeUs; if (last) return null
        }
    }
    override fun close() { runCatching { codec.stop() }; codec.release(); extractor.release() }
}

/** Encodes what is drawn on [surface] and writes it with the untouched sound of the recording. */
internal class FrameWriter(context: Context, private val source: Uri, file: File, recorded: Recorded, frameRate: Int, sound: Boolean, private val soundOffset: Long) : AutoCloseable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val info = MediaCodec.BufferInfo()
    private val speech = MediaExtractor()
    private var speechFormat: MediaFormat? = null
    private var speechBuffer = ByteBuffer.allocate(0)
    private var track = -1; private var speechTrack = -1; private var started = false
    val surface: android.view.Surface
    init {
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, recorded.width, recorded.height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface); 
                // The times of the frames count in the end. A phone that would not promise this speed while recording may take longer here.
                val able = runCatching { codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities?.areSizeAndRateSupported(recorded.width, recorded.height, frameRate.toDouble()) }.getOrNull() != false
                setInteger(MediaFormat.KEY_FRAME_RATE, if (able) frameRate else min(frameRate, 30)); setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                val range = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities?.bitrateRange
                val rateWanted = VideoStreamPolicy.bitRate(recorded.width, recorded.height, frameRate) * 5 / 4; /* Everything is compressed a second time, so a little more keeps the detail. */ setInteger(MediaFormat.KEY_BIT_RATE, range?.clamp(rateWanted) ?: rateWanted)
                // Colours keep the meaning that they had in the recording.
                if (Build.VERSION.SDK_INT >= 24) for (key in listOf(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.KEY_COLOR_RANGE, MediaFormat.KEY_COLOR_TRANSFER)) if (recorded.format.containsKey(key)) setInteger(key, recorded.format.getInteger(key))
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); surface = codec.createInputSurface(); codec.start()
            muxer.setOrientationHint(recorded.rotation)
            if (sound) { context.contentResolver.openFileDescriptor(source, "r").use { speech.setDataSource(checkNotNull(it).fileDescriptor) }
                (0 until speech.trackCount).firstOrNull { speech.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }?.let { index -> speech.selectTrack(index); val found = speech.getTrackFormat(index); speechFormat = found
                    speechBuffer = ByteBuffer.allocateDirect(if (found.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) max(65_536, found.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)) else 262_144) } }
        } catch (error: Exception) { close(); throw error }
    }
    /** Sound travels beside the picture, so that players need not search for it. */
    private fun sound(until: Long) { if (speechTrack < 0) return; val packet = MediaCodec.BufferInfo()
        while (speech.sampleTime in 0..until) { val count = speech.readSampleData(speechBuffer, 0); if (count < 0) return; val time = speech.sampleTime - soundOffset
            if (time >= 0) { packet.set(0, count, time, MediaCodec.BUFFER_FLAG_KEY_FRAME); muxer.writeSampleData(speechTrack, speechBuffer, packet) }; if (!speech.advance()) return } }
    fun drain(end: Boolean) {
        if (end) codec.signalEndOfInputStream(); var idle = 0
        while (true) {
            val ready = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
            if (ready == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end) return; if (++idle > 1_000) throw IOException("Encoder stands still"); continue }
            if (ready == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { check(!started); track = muxer.addTrack(codec.outputFormat); speechFormat?.let { speechTrack = muxer.addTrack(it) }; muxer.start(); started = true; continue }
            if (ready < 0) continue
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) { check(started); muxer.writeSampleData(track, checkNotNull(codec.getOutputBuffer(ready)), info); sound(info.presentationTimeUs + soundOffset) }
            codec.releaseOutputBuffer(ready, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { sound(Long.MAX_VALUE); muxer.stop(); return }
        }
    }
    override fun close() { runCatching { codec.stop() }; codec.release(); runCatching { muxer.release() }; speech.release() }
}

/**
 * Finishes recordings after the camera is free: steadies them, removes noise that changes from frame to frame, keeps light and colour even, opens the light on a face that stands before something bright, and changes their speed.
 * It reads the picture alone, so it needs no gyroscope and no help from the phone's maker, and it works on any stored recording.
 * The recording itself is only read. Everything runs on the calling thread.
 */
class VideoFinisher(private val context: Context) {
    data class Finished(val file: File, val plan: SteadyPlan, val frames: Int, val seconds: Double, /** Times longer or shorter than the recording. */ val speed: Int)
    internal fun recorded(uri: Uri): Recorded {
        val extractor = MediaExtractor(); val facts = MediaMetadataRetriever()
        try {
            context.contentResolver.openFileDescriptor(uri, "r").use { descriptor -> extractor.setDataSource(checkNotNull(descriptor).fileDescriptor); facts.setDataSource(descriptor.fileDescriptor) }
            val format = (0 until extractor.trackCount).map(extractor::getTrackFormat).first { it.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
            return Recorded(format.getInteger(MediaFormat.KEY_WIDTH), format.getInteger(MediaFormat.KEY_HEIGHT), facts.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
                facts.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0, format)
        } finally { extractor.release(); facts.release() }
    }
    /** The small grey pictures that movement is measured on. */
    internal class Greys(private val gl: VideoGl, private val width: Int, private val height: Int) {
        private val size = GreyFrame.size(width, height); private val small = gl.canvas(size.first / 4, size.second); private val bytes = ByteBuffer.allocateDirect(size.first * size.second).order(ByteOrder.nativeOrder())
        fun take(from: Canvas2D? = null): GreyFrame {
            gl.draw(if (from == null) VideoShaders.GREY else VideoShaders.GREY_PLAIN, small, small.width, small.height, from, width, height) { set("small", size.first.toFloat(), size.second.toFloat()) }
            gl.read(small, small.width, small.height, bytes); return GreyFrame(size.first, size.second, ByteArray(size.first * size.second).also { bytes.get(it) }) }
    }
    internal class Watched(val times: LongArray, val motions: List<FrameMotion>, /** How much every frame has to be opened. */ val opening: DoubleArray, /** What evens out light and colour. */ val even: List<FloatArray>)
    /** Follows the brightness of a person's head through a recording. Between two looks the nearer one says where the head is. */
    private class Followed(private val gl: VideoGl, private val recorded: Recorded) {
        private val turn = recorded.rotation; private val ratio = if (turn % 180 == 0) recorded.height.toDouble() / recorded.width else recorded.width.toDouble() / recorded.height
        private val small = gl.canvas(LOOK, LOOK); private val bytes = ByteBuffer.allocateDirect(LOOK * LOOK * 4).order(ByteOrder.nativeOrder())
        private var finder: PersonFinder? = runCatching { PersonFinder() }.getOrNull(); private var last: PersonMap? = null; private var due = 0L; private val waiting = mutableListOf<GreyFrame>(); /** Brightness of the face, if there is one, and of the whole. */ val levels = mutableListOf<Pair<Int?, Int>>()
        private fun settle(count: Int, person: PersonMap?) { repeat(count) { val grey = waiting.removeAt(0); levels += person?.let { LightPath.face(it, grey, turn) } to LightPath.level(grey, 0.5) } }
        fun take(time: Long, grey: GreyFrame) {
            waiting += grey; val found = finder ?: return settle(waiting.size, null)
            if (time < due) return
            val began = System.nanoTime()
            val seen = runCatching { gl.draw(VideoShaders.SMALL, small, LOOK, LOOK, null, recorded.width, recorded.height) {}; gl.read(small, LOOK, LOOK, bytes)
                val pixels = IntArray(LOOK * LOOK) { val r = bytes.get().toInt() and 255; val g = bytes.get().toInt() and 255; val b = bytes.get().toInt() and 255; bytes.get(); (255 shl 24) or (r shl 16) or (g shl 8) or b }
                found.find(Reduced(LOOK, LOOK, pixels), turn, ratio = ratio) }.onFailure { finder = null }.getOrNull()
            // A phone that needs long for one look gets fewer of them.
            due = time + max(EVERY_MICROS, (System.nanoTime() - began) / 1_000).coerceAtMost(MOST_MICROS)
            settle(waiting.size / 2, last); settle(waiting.size, seen); last = seen
        }
        fun end() = levels.also { settle(waiting.size, last) }
        private companion object { const val LOOK = 256; const val EVERY_MICROS = 700_000L; const val MOST_MICROS = 2_000_000L }
    }
    /** First pass: how did the picture move? [stopped] also waits while something more urgent needs the phone. */
    internal fun watch(uri: Uri, recorded: Recorded, keyFramesOnly: Boolean, progress: (Float) -> Unit, stopped: () -> Boolean, people: Boolean = false, colours: Boolean = false): Watched {
        val times = mutableListOf<Long>(); val motions = mutableListOf<FrameMotion>(); val meter = MotionMeter(); var levels = mutableListOf<Pair<Int?, Int>>(); val evenness = EvenMeter(); val changes = mutableListOf<FloatArray?>(); val aspect = recorded.height.toDouble() / recorded.width
        VideoGl(null).use { gl -> val greys = Greys(gl, recorded.width, recorded.height); val followed = if (people) Followed(gl, recorded) else null; val side = EvenMeter.SIDE; val spots = gl.canvas(side, side); val bytes = ByteBuffer.allocateDirect(side * side * 4).order(ByteOrder.nativeOrder())
            fun colours(): ByteArray { gl.draw(VideoShaders.COLOURS, spots, side, side, null, recorded.width, recorded.height) { set("side", side.toFloat()) }; gl.read(spots, side, side, bytes); return ByteArray(side * side * 3).also { for (i in 0 until side * side) { bytes.get(it, i * 3, 3); bytes.get() } } }
            FrameReader(context, uri, gl.input, keyFramesOnly).use { reader ->
            while (true) { if (stopped()) throw CancellationException("Finishing cancelled"); val time = reader.next() ?: break; gl.receive(); val grey = greys.take()
                if (followed != null) followed.take(time, grey) else levels += null to LightPath.level(grey, 0.5)
                val motion = meter.next(grey); times += time; motions += motion; if (colours) changes += evenness.next(colours(), motion, aspect); progress((time / 1_000f / recorded.durationMillis.coerceAtLeast(1)).coerceIn(0f, 1f)) } }; followed?.end()?.let { levels = it } }
        if (times.isEmpty()) throw IOException("No frames")
        val all = times.toLongArray(); val even = if (changes.size == all.size) EvenPath.plan(changes, all) else emptyList()
        // What is still too dark is judged after the camera's own jumps are gone, or both would be answered twice.
        val needs = DoubleArray(all.size) { i -> val gain = even.getOrNull(i)?.get(1) ?: 1f; val now = { v: Int -> (EvenPath.apply(v / 255f, gain) * 255).toInt() }; LightPath.need(levels[i].first?.let(now), now(levels[i].second)) }
        return Watched(all, motions, LightPath.smooth(needs, all), even)
    }
    /** [file] receives the finished recording. */
    fun finish(uri: Uri, kind: VideoFinish, choice: SteadyChoice, file: File, progress: (Float) -> Unit, stopped: () -> Boolean, /** Sixty frames a second, with calculated ones where the recording has too few. */ smooth: Boolean = false): Finished {
        require(kind != VideoFinish.PANORAMA); val recorded = recorded(uri); val lapse = kind == VideoFinish.TIME_LAPSE; val speed = VideoFinishPolicy.lapseSpeed(recorded.durationMillis); val sparse = lapse && VideoFinishPolicy.keyFramesOnly(speed)
        val watched = watch(uri, recorded, sparse, { progress(it * WATCHING) }, stopped, people = !lapse, colours = !lapse); val times = watched.times; val motions = watched.motions
        val plan = SteadyPath.plan(motions, recorded.height.toDouble() / recorded.width, VideoFinishPolicy.margin(choice))
        val slower = VideoFinishPolicy.slower(VideoFinishPolicy.rate(times))
        val frames = when (kind) { VideoFinish.TIME_LAPSE -> VideoFinishPolicy.lapse(times, speed); VideoFinish.SLOW_MOTION -> VideoFinishPolicy.slow(times, slower); else -> VideoFinishPolicy.steady(times, smooth) }; val invented = kind == VideoFinish.SLOW_MOTION || frames.any { it.part < 1f }
        val rate = if (kind == VideoFinish.STEADY) VideoFinishPolicy.rate(LongArray(frames.size) { frames[it].timeMicros }).toInt().coerceIn(15, 120) else 30
        val noise = motions.filter { it.trust > 0 }.map { it.noise }.sorted().let { if (it.isEmpty()) 1.0 else it[it.size / 2] }
        FrameWriter(context, uri, file, recorded, rate, kind == VideoFinish.STEADY, times[0]).use { writer ->
            VideoGl(writer.surface).use { gl -> FrameReader(context, uri, gl.input, sparse).use { reader ->
                val studio = Studio(gl, recorded.width, recorded.height, noise, plan.margin); var next = 0; var index = -1
                while (next < frames.size) {
                    if (stopped()) throw CancellationException("Finishing cancelled")
                    reader.next() ?: break; index++; gl.receive(); if (index >= times.size) break
                    val placement = plan.placements[index]; studio.open = watched.opening[index].toFloat()
                    if (lapse) { val wanted = frames[next].sources
                        if (index in wanted) { studio.average(placement, index - wanted.first); if (index == wanted.last) { studio.show(frames[next++].timeMicros); writer.drain(false) } } }
                    else {
                        studio.steady(placement, if (index == 0) null else plan.placements[index - 1], motions[index], invented)
                        while (next < frames.size && frames[next].sources.last == index) { val frame = frames[next++]; val here = watched.even.getOrNull(index); val before = watched.even.getOrNull(index - 1)
                            if (here != null) studio.even = if (frame.part >= 1f || before == null) here else FloatArray(3) { here[it] * frame.part + before[it] * (1 - frame.part) }
                            if (frame.part >= 1f) studio.show(frame.timeMicros) else studio.between(frame.part, frame.timeMicros); writer.drain(false) }
                    }
                    progress(WATCHING + (1 - WATCHING) * index / times.size)
                }
                if (next == 0) throw IOException("Nothing was finished"); writer.drain(true)
            } }
        }
        progress(1f)
        return Finished(file, plan, frames.size, frames.last().timeMicros / 1e6, if (lapse) speed else if (kind == VideoFinish.SLOW_MOTION) slower else 1)
    }

    /** The pictures of the second pass. The last finished frame stays, because the next one is averaged with it. */
    private class Studio(private val gl: VideoGl, private val width: Int, private val height: Int, noise: Double, margin: Double) {
        private val ring = Array(3) { gl.canvas(width, height, fine = true) }; private val made by lazy { gl.canvas(width, height, fine = true) }; private var at = 0
        private val low = ((1.5 + 1.2 * noise) / 255).toFloat(); private val crisp = (0.55 + 2 * margin).toFloat(); private val quiet = ((1.2 + noise) / 255).toFloat()
        /** By how much the dark parts of the next frame are opened. */ var open = 1f
        /** What takes the camera's own change of light and colour back in the next frame. */ var even = floatArrayOf(1f, 1f, 1f)
        private val field by lazy { GreyFrame.size(width, height).let { LightField(it.first, it.second) } }; /* Made here, because making a texture during a drawing would take the place of its source. */ private val fieldTable = gl.table(smooth = true); private val fieldBytes by lazy { ByteBuffer.allocateDirect(field.width * field.height * 4).order(ByteOrder.nativeOrder()) }
        private var fine = true; private var drawn = 0; private var spent = 0L
        private val greys by lazy { Greys(gl, width, height) }; private var before: GreyFrame? = null; private var now: GreyFrame? = null
        private val flow by lazy { GreyFrame.size(width, height).let { BetweenFlow(it.first, it.second) } }; private val table by lazy { gl.table() }; private var measured = false; private var globalX = 0; private var globalY = 0
        private val packed by lazy { ByteBuffer.allocateDirect(flow.columns * flow.lines * 8).order(ByteOrder.nativeOrder()) }

        private fun warp(p: FramePlacement, history: Canvas2D?, keep: Float, limit: Float, back: FloatArray, backShift: FloatArray) {
            val target = ring[(at + 1) % 3]; val c = (cos(p.angle) * p.size).toFloat(); val s = (sin(p.angle) * p.size).toFloat(); val began = System.nanoTime()
            gl.draw(if (fine) VideoShaders.STEADY else VideoShaders.STEADY_LIGHT, target, width, height, null, width, height) {
                picture("history", 1, (history ?: ring[at]).texture); set("turn", c, -s, s, c); set("shift", p.x.toFloat(), p.y.toFloat()); set("rows", p.rowX.toFloat(), p.rowY.toFloat())
                set("back", back[0], back[1], back[2], back[3]); set("backShift", backShift[0], backShift[1]); set("keep", if (history == null) 0f else keep); set("limits", limit, limit * 3) }
            at = (at + 1) % 3
            // A weak graphics processor gets the lighter program instead of a wait of many minutes.
            if (fine && ++drawn in 5..14) { android.opengl.GLES20.glFinish(); spent += System.nanoTime() - began; if (drawn == 14 && spent / 10 > SLOW_NANOS) fine = false }
        }
        fun steady(p: FramePlacement, last: FramePlacement?, motion: FrameMotion, slow: Boolean) {
            if (last == null || motion.trust < 0.3) warp(p, null, 0f, low, SAME, NOWHERE)
            else { // Where was this place in the finished frame before? The calm path moved only by what the correction left of the real movement.
                val turn = motion.angle - (p.angle - last.angle); val grow = exp(motion.scale - (ln(p.size) - ln(last.size))); val dx = (motion.x - (p.x - last.x)) / p.size; val dy = (motion.y - (p.y - last.y)) / p.size
                val c = (cos(turn) / grow).toFloat(); val s = (sin(turn) / grow).toFloat()
                warp(p, ring[at], 0.75f, low, floatArrayOf(c, s, -s, c), floatArrayOf((-c * dx - s * dy).toFloat(), (s * dx - c * dy).toFloat()))
                if (slow) { val small = GreyFrame.size(width, height).first; globalX = (dx * small).toInt(); globalY = (dy * small).toInt() } }
            if (slow) { before = now; now = greys.take(ring[at]); measured = false }
        }
        /** Several frames become one, each from its own steadied place. */
        fun average(p: FramePlacement, position: Int) = warp(p, if (position == 0) null else ring[at], position / (position + 1f), 1_000f, SAME, NOWHERE)
        fun between(part: Float, time: Long) {
            val a = before; val b = now; if (a == null || b == null) { show(time); return }
            if (!measured) { measured = true; flow.measure(a, b, globalX, globalY); packed.position(0); val n = flow.columns
                for (y in 0 until flow.lines) { for (x in 0 until n) for (k in 0..1) { val v = ((flow.movement[(y * n + x) * 2 + k] + 0.5f) * 65_535f).toInt().coerceIn(0, 65_535); packed.put((v shr 8).toByte()); packed.put(v.toByte()) }
                    for (x in 0 until n) { val t = (flow.trust[y * n + x] * 255).toInt().toByte(); repeat(4) { packed.put(t) } } }
                gl.fill(table, n * 2, flow.lines, packed) }
            val size = GreyFrame.size(width, height)
            gl.draw(VideoShaders.BETWEEN, made, width, height, ring[(at + 2) % 3], width, height) { picture("later", 1, ring[at].texture); picture("flow", 2, table); set("cells", flow.columns.toFloat(), flow.lines.toFloat())
                set("span", size.first.toFloat() / BetweenFlow.CELL, size.second.toFloat() / BetweenFlow.CELL); set("part", part) }
            show(time, made)
        }
        fun show(time: Long, from: Canvas2D = ring[at]) {
            val opened = open > 1.01f
            if (opened) { field.measure(greys.take(from)); fieldBytes.position(0)
                for (i in field.slope.indices) for (part in floatArrayOf(field.slope[i], field.offset[i])) { val v = (part * 65_535f).toInt().coerceIn(0, 65_535); fieldBytes.put((v shr 8).toByte()); fieldBytes.put(v.toByte()) }
                gl.fill(fieldTable, field.width, field.height, fieldBytes) }
            gl.draw(VideoShaders.SHOW, null, width, height, from, width, height) { picture("field", 1, fieldTable); set("open", if (opened) open else 1f); set("even", even[0], even[1], even[2], 1f); set("crisp", crisp); set("quiet", quiet); set("grain", (time / 1_000 % 977).toFloat()) }
            gl.present(time)
        }
        private companion object { val SAME = floatArrayOf(1f, 0f, 0f, 1f); val NOWHERE = floatArrayOf(0f, 0f); const val SLOW_NANOS = 60_000_000L }
    }

    /** The picture of a sweep, or null when the camera hardly turned. [viewAngle] is the lens's angle across the picture's long side in degrees. */
    fun panorama(uri: Uri, viewAngle: Double, mostPixels: Long, progress: (Float) -> Unit, stopped: () -> Boolean): com.precisioncam.core.processing.PixelRows? {
        val recorded = recorded(uri); val watched = watch(uri, recorded, false, { progress(it * WATCHING) }, stopped)
        // From here on in the picture as it is seen, whose width is the recording's height in an upright phone.
        val sideways = recorded.rotation % 180 != 0; val seenWidth = if (sideways) recorded.height else recorded.width; val seenHeight = if (sideways) recorded.width else recorded.height; val c = when (recorded.rotation) { 0 -> 1.0; 180 -> -1.0; else -> 0.0 }; val s = when (recorded.rotation) { 90 -> 1.0; 270 -> -1.0; else -> 0.0 }
        val unit = recorded.width.toDouble() / seenWidth
        val plan = PanoramaPlanner.plan(watched.motions.map { it.copy(x = (c * it.x - s * it.y) * unit, y = (s * it.x + c * it.y) * unit) }, seenHeight.toDouble() / seenWidth) ?: return null
        val along = if (plan.upright) seenHeight else seenWidth; val across = if (plan.upright) seenWidth else seenHeight
        val shrink = min(1.0, kotlin.math.sqrt(mostPixels / (plan.length * along * across))); val long = (along * shrink).toInt(); val broad = (across * shrink).toInt(); val ratio = across.toDouble() / along
        // One length unit is the frame's side along the sweep.
        val longSide = max(recorded.width, recorded.height).toDouble() / along; val focal = longSide / (2 * kotlin.math.tan(Math.toRadians(viewAngle.coerceIn(30.0, 110.0)) / 2))
        val canvas = PanoramaCanvas((plan.length * long).toInt() + 1, broad)
        VideoGl(null).use { gl -> FrameReader(context, uri, gl.input, false).use { reader ->
            val wanted = plan.views.withIndex().associateBy { it.value.frame }; val strips = arrayOfNulls<Pair<IntArray, IntArray>>(plan.views.size); var index = -1; var joined = 0; val forward = plan.views.first().frame < plan.views.last().frame; var target: Canvas2D? = null; var bytes = ByteBuffer.allocateDirect(4)
            while (joined < plan.views.size) {
                if (stopped()) throw CancellationException("Finishing cancelled"); reader.next() ?: break; index++; gl.receive(); progress(WATCHING + (1 - WATCHING) * index / watched.times.size)
                val (order, view) = wanted[index] ?: continue
                // Inner frames give what lies between their neighbours and a margin for the seam; the first and last also give their outer half.
                val left = if (order == 0) -0.5 else max(-0.5, (plan.views[order - 1].along - view.along) * 0.5 - SEAM); val right = if (order == plan.views.size - 1) 0.5 else min(0.5, (plan.views[order + 1].along - view.along) * 0.5 + SEAM)
                val start = ((view.along + 0.5 + left) * long).toInt(); val width = ((right - left) * long).toInt().coerceAtLeast(8)
                val drawn = target?.takeIf { it.width >= width } ?: gl.canvas((long * (0.5 + SEAM + PanoramaPlanner.STEP)).toInt().coerceAtLeast(width), broad).also { target = it; bytes = ByteBuffer.allocateDirect(it.width * broad * 4).order(ByteOrder.nativeOrder()) }
                val a = cos(view.angle); val b = sin(view.angle)
                // Along and across, to right and down as seen, to the stored picture, whose places are parts of its width.
                val scale = along.toDouble() / recorded.width; fun stored(u: Double, v: Double): Pair<Double, Double> { val x = if (plan.upright) v else u; val y = if (plan.upright) u else v; val tx = a * x + b * y; val ty = -b * x + a * y; return (c * tx + s * ty) * scale to (-s * tx + c * ty) * scale }
                val u = stored(1.0, 0.0); val v = stored(0.0, 1.0); val o = stored(0.0, -view.across)
                gl.draw(VideoShaders.STRIP, drawn, width, broad, null, recorded.width, recorded.height) { set("from", left.toFloat(), (-ratio / 2).toFloat()); set("span", (1.0 / long).toFloat(), (ratio / broad).toFloat()); set("focal", focal.toFloat())
                    set("turn", u.first.toFloat(), v.first.toFloat(), u.second.toFloat(), v.second.toFloat()); set("shift", o.first.toFloat(), o.second.toFloat()) }
                gl.read(drawn, width, broad, bytes); val pixels = IntArray(width * broad); for (i in pixels.indices) { val r = bytes.get().toInt() and 255; val g = bytes.get().toInt() and 255; val blue = bytes.get().toInt() and 255; val seen = bytes.get().toInt() and 255; pixels[i] = (if (seen > 127) 255 shl 24 else 0) or (r shl 16) or (g shl 8) or blue }
                // Seams need their left neighbour first; a sweep to the left delivers the strips the other way round.
                strips[order] = pixels to intArrayOf(width, start); joined++
                if (forward) { canvas.add(pixels, width, start); strips[order] = null }
            }
            if (!forward) for (strip in strips) strip?.let { (pixels, place) -> canvas.add(pixels, place[0], place[1]) }
        } }
        return canvas.picture(plan.upright)
    }
    private companion object { const val WATCHING = 0.35f; const val SEAM = 0.06 }
}
