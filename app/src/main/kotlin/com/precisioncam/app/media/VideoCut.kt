package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import com.precisioncam.core.video.VideoAdmissionPolicy
import com.precisioncam.core.video.VideoFinish
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException

/** Which part of a video stays, how fast it runs, and whether it is heard. */
data class CutPlan(val fromMicros: Long, val toMicros: Long, val speed: Float = 1f, val sound: Boolean = true)

/** Shortens a video without compressing it again: the pictures are taken over as they are, so it takes seconds and costs no quality. The recording stays. */
@RequiresApi(29) class VideoCut(private val context: Context) {
    private fun open(uri: Uri, kind: String): Pair<MediaExtractor, Int>? { val all = MediaExtractor()
        try { context.contentResolver.openFileDescriptor(uri, "r").use { all.setDataSource(checkNotNull(it).fileDescriptor) }; val track = (0 until all.trackCount).firstOrNull { all.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith(kind) }
            if (track == null) { all.release(); return null }; all.selectTrack(track); return all to track } catch (error: Exception) { all.release(); throw error } }
    /** A video can only begin at a picture that stands for itself; this is the last such place before [micros]. */
    fun begins(uri: Uri, micros: Long): Long = open(uri, "video/")?.first?.let { try { it.seekTo(micros, MediaExtractor.SEEK_TO_PREVIOUS_SYNC); it.sampleTime.coerceAtLeast(0) } finally { it.release() } } ?: 0
    fun hasSound(uri: Uri) = open(uri, "audio/")?.first?.let { it.release(); true } ?: false
    /** [count] small pictures, evenly over the whole length. */
    fun strip(uri: Uri, millis: Long, count: Int, side: Int, each: (Int, Bitmap) -> Unit) { val reader = MediaMetadataRetriever(); try { context.contentResolver.openFileDescriptor(uri, "r").use { reader.setDataSource(checkNotNull(it).fileDescriptor); for (i in 0 until count) reader.getScaledFrameAtTime((i * 2 + 1) * millis * 500 / count, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side)?.let { each(i, it) } } } finally { reader.release() } }
    /** Exactly the picture at [micros], in the video's full size, as a photo of its own. */
    fun still(uri: Uri, micros: Long): Uri { val reader = MediaMetadataRetriever()
        val picture = try { context.contentResolver.openFileDescriptor(uri, "r").use { reader.setDataSource(checkNotNull(it).fileDescriptor); reader.getFrameAtTime(micros, MediaMetadataRetriever.OPTION_CLOSEST) } } finally { reader.release() } ?: throw IOException("No picture")
        try { return PhotoImprover(context, PhotoRepository(context)).sheet(picture, "still") } finally { picture.recycle() } }
    /** Call it off the main thread. Gives the new video. */
    fun make(uri: Uri, plan: CutPlan, progress: (Float) -> Unit, stopped: () -> Boolean): Uri {
        val repository = VideoRepository(context); val size = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: throw IOException("Video unavailable")
        check(repository.availableBytes() > size * 2 + VideoAdmissionPolicy.DISK_RESERVE) { "Not enough room" }
        val made = repository.prepareFinished(uri, VideoFinish.CUT); var published: Uri? = null
        try { write(uri, plan, made.file, progress, stopped); published = (repository.publishFinished(made.token).result as? com.precisioncam.core.video.RecordingResult.Published)?.media?.uri?.value?.toUri() ?: throw IOException("Not published")
        } finally { if (published == null) runCatching { repository.discardFinished(made.token) } }
        MediaNotes.of(context).carry(uri, published); return published
    }
    private class Lane(val reader: MediaExtractor, val from: Long) { var track = 0 }
    internal fun write(uri: Uri, plan: CutPlan, file: File, progress: (Float) -> Unit, stopped: () -> Boolean) {
        val lanes = ArrayList<Lane>(); val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try { val (pictures, track) = open(uri, "video/") ?: throw IOException("No pictures"); pictures.seekTo(plan.fromMicros, MediaExtractor.SEEK_TO_PREVIOUS_SYNC); val start = pictures.sampleTime.coerceAtLeast(0); lanes += Lane(pictures, start); val format = pictures.getTrackFormat(track)
            if (format.containsKey(MediaFormat.KEY_ROTATION)) muxer.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION)); carryPlace(context, uri, muxer); lanes[0].track = muxer.addTrack(format)
            // Sound at another speed would also change its pitch, so it is left out then.
            if (plan.sound && plan.speed == 1f) open(uri, "audio/")?.let { (sound, at) -> sound.seekTo(start, MediaExtractor.SEEK_TO_CLOSEST_SYNC); lanes += Lane(sound, start).apply { this.track = muxer.addTrack(sound.getTrackFormat(at)) } }
            muxer.start(); var buffer = ByteBuffer.allocateDirect(1 shl 20); val info = MediaCodec.BufferInfo(); var count = 0; val open = lanes.toMutableList(); val length = (plan.toMicros - start).coerceAtLeast(1)
            while (open.isNotEmpty()) { val lane = open.minBy { it.reader.sampleTime }; val time = lane.reader.sampleTime
                if (time < 0 || time > plan.toMicros) { open.remove(lane); continue }
                if (count++ % 30 == 0) { if (stopped()) throw CancellationException("Cutting cancelled"); progress(((time - start).toFloat() / length).coerceIn(0f, 1f)) }
                val need = lane.reader.sampleSize.toInt(); if (need > buffer.capacity()) buffer = ByteBuffer.allocateDirect(need + need / 4); buffer.clear(); val size = lane.reader.readSampleData(buffer, 0); if (size < 0) { open.remove(lane); continue }
                if (time >= lane.from) { info.set(0, size, ((time - lane.from) / plan.speed).toLong(), if (lane.reader.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0); muxer.writeSampleData(lane.track, buffer, info) }
                if (!lane.reader.advance()) open.remove(lane) }
            muxer.stop(); progress(1f)
        } finally { lanes.forEach { it.reader.release() }; runCatching { muxer.release() } }
    }
}
