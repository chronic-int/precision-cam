package com.precisioncam.app.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import com.precisioncam.core.video.VideoStreamPolicy
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

/** Facts about a stored recording that every step needs. */
internal class Recorded(val width: Int, val height: Int, val rotation: Int, val durationMillis: Long, val format: MediaFormat)

/**
 * Codecs keep the pace of a recording unless they are told that nobody watches. Chips that refuse or break at full speed get
 * the pace that is known to work on them, and any other refusal falls back to the plain configuration.
 */
internal object CodecPace {
    private val careful = setOf("SM8550", "SM7450", "SM6450", "SC9863A", "T612", "T606", "T603")
    fun encoder(format: MediaFormat) {
        if (Build.VERSION.SDK_INT < 25) return
        format.setInteger(MediaFormat.KEY_PRIORITY, 1)
        format.setInteger(MediaFormat.KEY_OPERATING_RATE, when { Build.VERSION.SDK_INT == 26 -> 30; Build.VERSION.SDK_INT in 31..34 && Build.SOC_MODEL in careful -> 1_000; else -> Int.MAX_VALUE })
    }
    fun decoder(format: MediaFormat, codec: MediaCodec, mime: String, width: Int, height: Int) {
        if (Build.VERSION.SDK_INT < 25) return
        val most = runCatching { codec.codecInfo.getCapabilitiesForType(mime).videoCapabilities?.getSupportedFrameRatesFor(width, height)?.upper }.getOrNull() ?: return
        format.setFloat(MediaFormat.KEY_OPERATING_RATE, most.toFloat())
    }
}

/**
 * A phone's own decoder can start and then break on its first picture. The next attempt takes another one, usually Android's, which needs no
 * chip: slower, but the film is made. Known only until the process ends, because the next update of the phone may have mended it.
 */
internal object Decoders {
    private val broken = java.util.concurrent.CopyOnWriteArraySet<String>()
    fun broke(codec: MediaCodec, error: Exception) {
        // The camera took the decoder away, or it asked for patience. It is not to blame.
        if (error is MediaCodec.CodecException && (error.isTransient || error.errorCode == MediaCodec.CodecException.ERROR_RECLAIMED)) return
        runCatching { avoid(codec.name) }
    }
    fun avoid(name: String) { broken += name }
    fun open(mime: String): MediaCodec {
        val usual = MediaCodec.createDecoderByType(mime); if (usual.name !in broken) return usual
        val other = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { !it.isEncoder && it.name !in broken && it.supportedTypes.any { type -> type.equals(mime, true) } } ?: return usual
        usual.release(); return MediaCodec.createByCodecName(other.name)
    }
    fun forget() = broken.clear()
}

/** Reads the frames of a recording one after the other onto a surface. [from] starts it later; earlier frames are decoded but not drawn. */
internal class FrameReader(context: Context, uri: Uri, surface: android.view.Surface, private val keyFramesOnly: Boolean, private val from: Long = Long.MIN_VALUE) : AutoCloseable {
    private val extractor = MediaExtractor()
    private var codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var fed = false
    init {
        try {
            context.contentResolver.openFileDescriptor(uri, "r").use { extractor.setDataSource(checkNotNull(it).fileDescriptor) }
            val track = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
            extractor.selectTrack(track); if (from > 0) extractor.seekTo(from, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            fun open(fast: Boolean): MediaCodec {
                val format = extractor.getTrackFormat(track); val mime = checkNotNull(format.getString(MediaFormat.KEY_MIME)); val made = Decoders.open(mime)
                // The picture is turned by a mark in the file, not here.
                format.setInteger(MediaFormat.KEY_ROTATION, 0)
                if (fast) CodecPace.decoder(format, made, mime, format.getInteger(MediaFormat.KEY_WIDTH), format.getInteger(MediaFormat.KEY_HEIGHT))
                try { made.configure(format, surface, null, 0); made.start(); return made } catch (error: Exception) { if (!fast) Decoders.broke(made, error); made.release(); throw error }
            }
            codec = try { open(true) } catch (_: Exception) { open(false) }
        } catch (error: Exception) { extractor.release(); throw error }
    }
    /** Every free slot is filled, so that the decoder always has the next pictures under way. */
    private fun feed() {
        while (!fed) { val slot = codec.dequeueInputBuffer(0); if (slot < 0) return; val buffer = checkNotNull(codec.getInputBuffer(slot))
            while (keyFramesOnly && extractor.sampleTime >= 0 && extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC == 0) extractor.advance()
            val count = extractor.readSampleData(buffer, 0)
            if (count < 0) { codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { codec.queueInputBuffer(slot, 0, count, extractor.sampleTime, 0); extractor.advance() } }
    }
    /** Draws the next frame and returns its time in microseconds, or null after the last one. */
    fun next(): Long? = try { drawn() } catch (error: IllegalStateException) { Decoders.broke(codec, error); throw error }
    /** Which decoder does the work. */ val decoder: String get() = codec.name
    private fun drawn(): Long? {
        var idle = 0
        while (true) {
            feed(); val ready = codec.dequeueOutputBuffer(info, 5_000)
            if (ready < 0) { if (++idle > 2_000) throw IOException("Decoder stands still"); continue }
            idle = 0; val last = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0; val drawn = (info.size > 0 || !last) && info.presentationTimeUs >= from
            codec.releaseOutputBuffer(ready, drawn); if (drawn) return info.presentationTimeUs; if (last) return null
        }
    }
    override fun close() { runCatching { codec.stop() }; codec.release(); extractor.release() }
}

/**
 * The compressed pictures of a video that is still being made. Each one is in its file as soon as the encoder gives it away, so
 * that work which was interrupted, even by the end of the process, goes on behind the last of them.
 */
internal class EncodedFilm(folder: File, /** For pictures that are still to be made; what the folder already holds keeps its own. */ mime: String = MediaFormat.MIMETYPE_VIDEO_AVC) : AutoCloseable {
    private val pictures = RandomAccessFile(File(folder, "pictures"), "rw"); private val index = RandomAccessFile(File(folder, "index"), "rw"); private val setup = File(folder, "setup")
    private val times = ArrayList<Long>(); private val sizes = ArrayList<Int>(); private val flags = ArrayList<Int>(); private var length = 0L
    private val entry = ByteBuffer.allocate(ENTRY)
    var mime = mime; private set
    init {
        val known = index.length() / ENTRY
        for (i in 0 until known) { index.readFully(entry.array()); entry.rewind(); val time = entry.long; val size = entry.int; val flag = entry.int
            // Pictures out of order could only be continued at a frame that stands alone; the app's encoder gives none.
            if (size <= 0 || length + size > pictures.length() || times.isNotEmpty() && time <= times.last()) break
            times += time; sizes += size; flags += flag; length += size }
        if (!setup.exists() || times.isEmpty()) clear() else { index.setLength(times.size.toLong() * ENTRY); pictures.setLength(length); index.seek(index.length()); pictures.seek(length); this.mime = format().getString(MediaFormat.KEY_MIME) ?: MediaFormat.MIMETYPE_VIDEO_AVC }
    }
    /** This phone cannot make the wanted kind after all. Nothing has been written yet. */
    fun settle(kind: String) { check(count == 0); mime = kind }
    val count get() = times.size
    val last: Long? get() = times.lastOrNull()
    fun clear() { times.clear(); sizes.clear(); flags.clear(); length = 0; index.setLength(0); pictures.setLength(0); index.seek(0); pictures.seek(0); setup.delete() }
    /** False when an encoder now describes its pictures differently, because then they cannot stand behind the earlier ones. */
    fun describe(format: MediaFormat): Boolean {
        val out = java.io.ByteArrayOutputStream(); java.io.DataOutputStream(out).use { data ->
            data.writeInt(format.getInteger(MediaFormat.KEY_WIDTH)); data.writeInt(format.getInteger(MediaFormat.KEY_HEIGHT))
            for (key in PARTS) { val bytes = format.getByteBuffer(key)?.duplicate()?.let { b -> ByteArray(b.remaining()).also(b::get) } ?: ByteArray(0); data.writeInt(bytes.size); data.write(bytes) }
            for (key in COLOURS) data.writeInt(if (Build.VERSION.SDK_INT >= 24 && format.containsKey(key)) format.getInteger(key) else -1)
            // Films begun before there was a choice say nothing here.
            if (mime != MediaFormat.MIMETYPE_VIDEO_AVC) data.writeUTF(mime) }
        val now = out.toByteArray(); if (setup.exists() && count > 0) return setup.readBytes().contentEquals(now)
        val fresh = File(setup.path + ".new"); fresh.writeBytes(now); check(fresh.renameTo(setup)); return true
    }
    private fun format(): MediaFormat = java.io.DataInputStream(setup.inputStream()).use { data ->
        MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, data.readInt(), data.readInt()).apply {
            for (key in PARTS) { val bytes = ByteArray(data.readInt()); data.readFully(bytes); if (bytes.isNotEmpty()) setByteBuffer(key, ByteBuffer.wrap(bytes)) }
            for (key in COLOURS) { val value = data.readInt(); if (value >= 0) setInteger(key, value) }
            if (data.available() > 0) setString(MediaFormat.KEY_MIME, data.readUTF()) } }
    fun add(data: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (times.isNotEmpty() && info.presentationTimeUs <= times.last()) throw IOException("Pictures out of order")
        data.position(info.offset); data.limit(info.offset + info.size); while (data.hasRemaining()) pictures.channel.write(data)
        entry.clear(); entry.putLong(info.presentationTimeUs).putInt(info.size).putInt(info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME); entry.flip(); index.channel.write(entry)
        times += info.presentationTimeUs; sizes += info.size; flags += info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME; length += info.size
    }
    /** Writes the finished video with the untouched sound of the recording. */
    fun store(context: Context, source: Uri, file: File, rotation: Int, sound: Boolean, soundOffset: Long, checkpoint: () -> Unit) {
        check(count > 0); val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); val speech = MediaExtractor(); val packet = MediaCodec.BufferInfo()
        try {
            muxer.setOrientationHint(rotation); carryPlace(context, source, muxer); val track = muxer.addTrack(format()); var speechTrack = -1; var speechBuffer = ByteBuffer.allocate(0)
            if (sound) { context.contentResolver.openFileDescriptor(source, "r").use { speech.setDataSource(checkNotNull(it).fileDescriptor) }
                (0 until speech.trackCount).firstOrNull { speech.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }?.let { at -> speech.selectTrack(at); val found = speech.getTrackFormat(at); speechTrack = muxer.addTrack(found)
                    speechBuffer = ByteBuffer.allocateDirect(if (found.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) max(65_536, found.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)) else 262_144) } }
            muxer.start()
            // Sound travels beside the picture, so that players need not search for it.
            fun sound(until: Long) { if (speechTrack < 0) return
                while (speech.sampleTime in 0..until) { val size = speech.readSampleData(speechBuffer, 0); if (size < 0) return; val time = speech.sampleTime - soundOffset
                    if (time >= 0) { packet.set(0, size, time, MediaCodec.BUFFER_FLAG_KEY_FRAME); muxer.writeSampleData(speechTrack, speechBuffer, packet) }; if (!speech.advance()) return } }
            val buffer = ByteBuffer.allocateDirect(sizes.max()); var at = 0L
            for (i in times.indices) { if (i % 30 == 0) checkpoint(); buffer.clear(); buffer.limit(sizes[i]); while (buffer.hasRemaining()) if (pictures.channel.read(buffer, at + buffer.position()) < 0) throw IOException("Picture lost")
                packet.set(0, sizes[i], times[i], flags[i]); muxer.writeSampleData(track, buffer, packet); at += sizes[i]; sound(times[i] + soundOffset) }
            sound(Long.MAX_VALUE); muxer.stop()
        } finally { runCatching { muxer.release() }; speech.release() }
    }
    override fun close() { pictures.close(); index.close() }
    private companion object { const val ENTRY = 16; val PARTS = listOf("csd-0", "csd-1"); val COLOURS = listOf("color-standard", "color-range", "color-transfer") }
}

/** Compresses what is drawn on [surface] into [film]. */
internal class FrameWriter(private val film: EncodedFilm, recorded: Recorded, frameRate: Int) : AutoCloseable {
    /** The pictures made before the interruption cannot be continued by this encoder. */
    class Unlike : IOException("Encoder settings differ")
    private var codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    val surface: android.view.Surface
    init {
        fun open(fast: Boolean): MediaCodec { val made = MediaCodec.createEncoderByType(film.mime); val lean = film.mime == MediaFormat.MIMETYPE_VIDEO_HEVC
            try {
                val able = made.codecInfo.getCapabilitiesForType(film.mime).videoCapabilities
                made.configure(MediaFormat.createVideoFormat(film.mime, recorded.width, recorded.height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    // The times of the frames count in the end. A phone that would not promise this speed while recording may take longer here.
                    val promised = runCatching { able?.areSizeAndRateSupported(recorded.width, recorded.height, frameRate.toDouble()) }.getOrNull() != false
                    setInteger(MediaFormat.KEY_FRAME_RATE, if (promised) frameRate else min(frameRate, 30)); setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1); if (Build.VERSION.SDK_INT >= 29) setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                    // Everything is compressed a second time, so a little more keeps the detail.
                    val rate = VideoStreamPolicy.bitRate(recorded.width, recorded.height, frameRate) * (if (lean) 3 else 5) / 4; setInteger(MediaFormat.KEY_BIT_RATE, able?.bitrateRange?.clamp(rate) ?: rate)
                    // Colours keep the meaning that they had in the recording.
                    if (Build.VERSION.SDK_INT >= 24) for (key in listOf(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.KEY_COLOR_RANGE, MediaFormat.KEY_COLOR_TRANSFER)) if (recorded.format.containsKey(key)) setInteger(key, recorded.format.getInteger(key))
                    if (fast) CodecPace.encoder(this)
                }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); return made
            } catch (error: Exception) { made.release(); throw error } }
        fun any() = try { open(true) } catch (_: Exception) { open(false) }
        codec = try { any() } catch (error: Exception) { if (film.mime == MediaFormat.MIMETYPE_VIDEO_AVC || film.count > 0) throw error; film.settle(MediaFormat.MIMETYPE_VIDEO_AVC); any() }
        try { surface = codec.createInputSurface(); codec.start() } catch (error: Exception) { codec.release(); throw error }
    }
    fun drain(end: Boolean) {
        if (end) codec.signalEndOfInputStream(); var idle = 0
        while (true) {
            val ready = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
            if (ready == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end) return; if (++idle > 1_000) throw IOException("Encoder stands still"); continue }
            idle = 0; if (ready == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { if (!film.describe(codec.outputFormat)) throw Unlike(); continue }
            if (ready < 0) continue
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) film.add(checkNotNull(codec.getOutputBuffer(ready)), info)
            codec.releaseOutputBuffer(ready, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
        }
    }
    override fun close() { runCatching { codec.stop() }; codec.release() }
}
