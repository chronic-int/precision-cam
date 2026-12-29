package com.precisioncam.app.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.util.AtomicFile
import androidx.core.content.FileProvider
import com.precisioncam.app.BuildConfig
import androidx.core.net.toUri
import com.precisioncam.core.media.*
import com.precisioncam.core.video.*
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/** Process-local ownership receipts; thumbnail IO must never open AtomicFile journals. */
private object VideoPublishedReceipts {
    private val values=linkedSetOf<Pair<String,String>>()
    @Synchronized fun remember(appId:String,uri:String) {
        if(uri.length>4096) return
        val key=appId to uri;values.remove(key)
        if(values.size==MOST) values.remove(values.first())
        values.add(key)
    }
    private const val MOST=4_000 // Two short names each; a gallery of every film ever made fits.
    @Synchronized fun contains(appId:String,uri:String)=appId to uri in values
}
private object VideoProcess { val nonce = UUID.randomUUID().toString() }

data class VideoMeasurement(val width: Int, val height: Int, val rotation: Int, val durationMillis: Long,
    val bytes: Long, val hasAudio: Boolean, val videoMime: String)
data class RetainedVideo(val token: String, val displayName: String, val decodable: Boolean, val error: RecordingError?)
/** A video of this app in the gallery. [finish] says what the app did with it after recording, and [source] is that recording. */
data class PublishedVideo(val uri: Uri, val createdMillis: Long, val finish: VideoFinish?, val source: Uri?)
data class PreparedVideo(val token: String, val file: File)
data class VideoWriteResult(val result: RecordingResult, val measurement: VideoMeasurement? = null,
    val storageProfile: VideoStorageProfile? = null)

/** Worker-only, separate from the JPEG journal. Recorder always writes an app-private original.
 * A crash before MP4 finalization may leave an unplayable original; it is never labelled published.
 * No allocation depends on video length, and no original is deleted before publication is acknowledged.
 */
class VideoRepository(context: Context) {
    private val app = context.applicationContext
    private val resolver = app.contentResolver
    private val directory by lazy { File(app.filesDir, "videos").apply { check(isDirectory || mkdirs()) } }
    private val journal by lazy { File(app.filesDir, "video-journal").apply { check(isDirectory || mkdirs()) } }
    private val tokenPattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    private fun worker() = check(Looper.myLooper() != Looper.getMainLooper()) { "Video storage must run off main" }
    private fun file(token: String): File { require(tokenPattern.matches(token)); return File(directory, "$token.mp4") }
    private fun record(token: String): AtomicFile { require(tokenPattern.matches(token)); return AtomicFile(File(journal, "$token.json")) }
    private fun read(token: String): JSONObject = JSONObject(record(token).openRead().bufferedReader().use { it.readText() }).also {
        check(it.getInt("schema") == 1 && it.getString("token") == token)
    }
    private fun write(entry: JSONObject) {
        val record = record(entry.getString("token")); val output = record.startWrite()
        try { output.write(entry.toString().toByteArray(Charsets.UTF_8)); record.finishWrite(output)
            entry.optString("published").takeIf {it.isNotEmpty()}?.let {VideoPublishedReceipts.remember(app.packageName,it)} }
        catch (error: Exception) { record.failWrite(output); throw error }
    }
    private fun tokens(): List<String> = journal.listFiles().orEmpty().map { it.name.removeSuffix(".bak").removeSuffix(".new").removeSuffix(".json") }
        .filter { tokenPattern.matches(it) }.distinct()
    private fun name(token: String, finish: VideoFinish? = null) = (if (BuildConfig.EXPERIMENTAL_BUILD) "PCVID_LAB_" else "PCVID_") + token + (if (finish == null) "" else "_" + finish.name) + ".mp4"
    private fun JSONObject.finish() = optString("finish").let { value -> VideoFinish.entries.firstOrNull { it.name == value } }
    private fun retained(token: String, valid: Boolean) = RecoverableMedia(token, MediaKind.VIDEO, RetentionLocation.APP_PRIVATE_DURABLE, valid)
    fun prepare(audio: Boolean): PreparedVideo {
        worker(); val token = UUID.randomUUID().toString()
        write(JSONObject().put("schema", 1).put("token", token).put("created", System.currentTimeMillis())
            .put("audioRequested", audio).put("finalized", false).put("writer", VideoProcess.nonce))
        return PreparedVideo(token, file(token))
    }
    /** Room for a video that the app makes from [source]. It becomes a gallery video like a recording, through the same checks. */
    fun prepareFinished(source: Uri?, finish: VideoFinish): PreparedVideo {
        worker(); val token = UUID.randomUUID().toString()
        write(JSONObject().put("schema", 1).put("token", token).put("created", System.currentTimeMillis()).put("audioRequested", false).put("finalized", false)
            .put("writer", VideoProcess.nonce).put("finish", finish.name).put("source", source?.toString()))
        return PreparedVideo(token, file(token))
    }
    fun publishFinished(token: String): VideoWriteResult {
        worker(); val measured = inspectFile(token)
        write(read(token).put("audioRequested", measured.hasAudio).put("finalized", true).put("valid", true))
        return finish(token, null)
    }
    /** Takes back a [prepare] into which nothing was recorded. */
    fun discardEmpty(token: String) { worker(); if (file(token).length() == 0L) { file(token).delete(); record(token).delete() } }
    /** An unfinished product is worth nothing, because the recording is still there. */
    fun discardFinished(token: String) { worker(); if (read(token).let { it.finish() != null && !it.has("published") }) { file(token).delete(); record(token).delete() } }
    /** Which recording each finished video was made from. */
    fun sources(): Map<Uri, Uri> { worker(); return tokens().mapNotNull { token -> runCatching { read(token) }.getOrNull() }.filter { it.has("published") && it.optString("source").isNotEmpty() }.associate { it.getString("published").toUri() to it.getString("source").toUri() } }
    /** Newest first; videos that were deleted from the gallery are left out. */
    fun published(most: Int = 60): List<PublishedVideo> { worker()
        return tokens().mapNotNull { token -> runCatching { read(token) }.getOrNull() }.filter { it.has("published") && !it.optBoolean("exported") }.sortedByDescending { it.optLong("created") }.asSequence()
            .map { PublishedVideo(it.getString("published").toUri(), it.optLong("created"), it.finish(), it.optString("source").takeIf(String::isNotEmpty)?.toUri()) }
            .filter { rowState(it.uri) != RowState.ABSENT }.take(most).toList().onEach { VideoPublishedReceipts.remember(app.packageName, it.uri.toString()) } }
    fun availableBytes(): Long { worker(); return android.os.StatFs(directory.path).availableBytes }
    private fun digest(input: InputStream): Pair<Long, String> = input.use {
        val hash = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(64 * 1024); var count = 0L
        while (true) { val n = it.read(buffer); if (n == -1) break; if (n == 0) continue
            check(count <= VideoAdmissionPolicy.MAXIMUM_BYTES - n); hash.update(buffer, 0, n); count += n }
        count to hash.digest().joinToString("") { b -> "%02x".format(b) }
    }
    /** Container/track/sample validation, not a claim of visual or photographic quality. */
    fun inspect(uri: Uri): VideoMeasurement {
        worker()
        val extractor = MediaExtractor(); val metadata = MediaMetadataRetriever()
        try {
            resolver.openFileDescriptor(uri, "r").use { descriptor ->
                check(descriptor != null); extractor.setDataSource(descriptor.fileDescriptor); metadata.setDataSource(descriptor.fileDescriptor)
                var video: MediaFormat? = null; var hasAudio = false
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i); val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/") && video == null) { video = format; extractor.selectTrack(i) }
                    if (mime.startsWith("audio/")) hasAudio = true
                }
                val track = requireNotNull(video); check(extractor.sampleTime >= 0)
                val duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                val rotation = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val width = track.getInteger(MediaFormat.KEY_WIDTH); val height = track.getInteger(MediaFormat.KEY_HEIGHT)
                check(width > 0 && height > 0 && duration > 0 && rotation in setOf(0, 90, 180, 270))
                val bytes = descriptor.statSize; check(bytes > 0 && bytes <= VideoAdmissionPolicy.MAXIMUM_BYTES)
                return VideoMeasurement(width, height, rotation, duration, bytes, hasAudio, track.getString(MediaFormat.KEY_MIME)!!)
            }
        } finally { extractor.release(); metadata.release() }
    }
    private fun inspectFile(token: String) = inspect(FileProvider.getUriForFile(app, "${app.packageName}.retained", file(token)))
    fun finish(token: String, failure: RecordingError?): VideoWriteResult {
        worker()
        val trace = VideoStorageRecorder(SystemClock::elapsedRealtimeNanos)
        val result = runCatching {
            val source = file(token); check(source.length() > 0)
            trace.measure(VideoStorageStage.PRIVATE_SYNC) { FileOutputStream(source, true).use { it.fd.sync() } }
            val measured = trace.measure(VideoStorageStage.PRIVATE_INSPECTION) { inspectFile(token) }
            val entry = read(token).put("finalized", true).put("valid", true)
            val actualFailure = failure ?: if (entry.getBoolean("audioRequested") != measured.hasAudio) RecordingError.AUDIO_CAPTURE_FAILED else null
            actualFailure?.let { entry.put("error", it.name) }; write(entry)
            if (actualFailure != null) VideoWriteResult(RecordingResult.Failed(actualFailure, MediaOutput.Recoverable(retained(token, true))), measured)
            // This exact closed original was inspected on this same worker operation.
            // Explicit retry still performs a fresh inspection; no persistent validity cache.
            else publishValidated(token, measured, trace)
        }
        return result.getOrElse {
            runCatching { write(read(token).put("error", (failure ?: RecordingError.NO_VALID_DATA).name)) }
            VideoWriteResult(RecordingResult.Failed(failure ?: RecordingError.NO_VALID_DATA,
                if (file(token).exists()) MediaOutput.Recoverable(retained(token, false)) else MediaOutput.None))
        }.copy(storageProfile = trace.snapshot())
    }
    private enum class RowState { PENDING, PUBLISHED, ABSENT, UNKNOWN }
    private fun rowState(uri: Uri): RowState = runCatching {
        if (Build.VERSION.SDK_INT < 29) RowState.UNKNOWN else resolver.query(uri,
            arrayOf(MediaStore.Video.Media.IS_PENDING), null, null, null)?.use {
            if (!it.moveToFirst()) RowState.ABSENT else when (it.getInt(0)) { 0 -> RowState.PUBLISHED; 1 -> RowState.PENDING; else -> RowState.UNKNOWN }
        } ?: RowState.UNKNOWN
    }.getOrDefault(RowState.UNKNOWN)
    private fun committed(uri: Uri) = rowState(uri) == RowState.PUBLISHED
    fun publish(token: String): VideoWriteResult {
        worker()
        val trace = VideoStorageRecorder(SystemClock::elapsedRealtimeNanos)
        if (!runCatching { read(token).optBoolean("finalized") }.getOrDefault(false))
            return VideoWriteResult(RecordingResult.Failed(RecordingError.NO_VALID_DATA, MediaOutput.Recoverable(retained(token, false))), storageProfile = trace.snapshot())
        val measured = runCatching { trace.measure(VideoStorageStage.PRIVATE_INSPECTION) { inspectFile(token) } }.getOrNull()
            ?: return VideoWriteResult(RecordingResult.Failed(RecordingError.NO_VALID_DATA, MediaOutput.Recoverable(retained(token, false))), storageProfile = trace.snapshot())
        return publishValidated(token, measured, trace).copy(storageProfile = trace.snapshot())
    }
    private fun publishValidated(token: String, measured: VideoMeasurement, trace: VideoStorageRecorder): VideoWriteResult {
        var pending: Uri? = null
        return try {
            val entry = read(token); val source = file(token)
            check(entry.optBoolean("finalized"))
            if (entry.getBoolean("audioRequested") != measured.hasAudio)
                return VideoWriteResult(RecordingResult.Failed(RecordingError.AUDIO_CAPTURE_FAILED, MediaOutput.Recoverable(retained(token, true))), measured)
            check(availableBytes() > measured.bytes + VideoAdmissionPolicy.DISK_RESERVE)
            val expected = trace.measure(VideoStorageStage.SOURCE_HASH) { digest(FileInputStream(source)) }
            if (Build.VERSION.SDK_INT < 29) return publishLegacy(token, entry, measured, expected, trace)
            entry.optString("pending").takeIf { it.isNotEmpty() }?.toUri()?.let { old ->
                val state = rowState(old)
                if (state == RowState.PUBLISHED && trace.measure(VideoStorageStage.READBACK_HASH) { digest(requireNotNull(resolver.openInputStream(old))) } == expected) {
                    val publication = RecordingResult.Published(PublishedMedia(MediaUri(old.toString()), MediaKind.VIDEO), measured.hasAudio)
                    trace.measure(VideoStorageStage.JOURNAL_ACK) { write(entry.put("published", old.toString()).removeAndReturn("pending")) }
                    trace.acknowledge()
                    trace.measure(VideoStorageStage.ORIGINAL_CLEANUP) { source.delete() }
                    return VideoWriteResult(publication, measured)
                }
                check(state == RowState.PENDING || state == RowState.ABSENT)
                if (state == RowState.PENDING) check(resolver.delete(old, "${MediaStore.Video.Media.IS_PENDING}=1", null) == 1)
                entry.remove("pending"); write(entry)
            }
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name(token, entry.finish())); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/${BuildConfig.MEDIA_ALBUM}")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val destination = requireNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
            pending = destination
            val publication = RecordingResult.Published(PublishedMedia(MediaUri(destination.toString()), MediaKind.VIDEO), measured.hasAudio)
            write(entry.put("pending", destination.toString()))
            val descriptor = requireNotNull(resolver.openFileDescriptor(destination, "w"))
            trace.measure(VideoStorageStage.COPY_AND_SYNC) { ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { output ->
                FileInputStream(source).use { it.copyTo(output, 64 * 1024) }; output.flush(); output.fd.sync()
            } }
            trace.measure(VideoStorageStage.READBACK_HASH) { check(digest(requireNotNull(resolver.openInputStream(destination))) == expected) }
            trace.measure(VideoStorageStage.DESTINATION_INSPECTION) { check(inspect(destination) == measured) }
            trace.measure(VideoStorageStage.PROVIDER_COMMIT) {
                check(resolver.update(destination, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null) == 1)
                check(committed(destination))
            }
            trace.measure(VideoStorageStage.JOURNAL_ACK) { write(entry.put("published", destination.toString()).removeAndReturn("pending")) }
            trace.acknowledge()
            trace.measure(VideoStorageStage.ORIGINAL_CLEANUP) { source.delete() } // Only after durable acknowledgement.
            VideoWriteResult(publication, measured)
        } catch (_: Exception) {
            // A provider may have committed before throwing. Never delete a committed row or the original here.
            pending?.let { uri -> runCatching { if (rowState(uri) == RowState.PENDING) resolver.delete(uri, "${MediaStore.Video.Media.IS_PENDING}=1", null) } }
            VideoWriteResult(RecordingResult.Failed(RecordingError.PUBLICATION_FAILED, MediaOutput.Recoverable(retained(token, true))), measured)
        }
    }
    /**
     * Before Android 10 a film is copied into the album's folder under a name that no gallery shows, compared with the original, and only
     * then given its own name. Without the storage permission this fails, and the original stays in the app as it always did.
     */
    @Suppress("DEPRECATION")
    private fun publishLegacy(token: String, entry: JSONObject, measured: VideoMeasurement, expected: Pair<Long, String>, trace: VideoStorageRecorder): VideoWriteResult {
        check(listOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE, android.Manifest.permission.READ_EXTERNAL_STORAGE).all { androidx.core.content.ContextCompat.checkSelfPermission(app, it) == android.content.pm.PackageManager.PERMISSION_GRANTED })
        check(android.os.Environment.getExternalStorageState() == android.os.Environment.MEDIA_MOUNTED)
        val album = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES), BuildConfig.MEDIA_ALBUM); check(album.isDirectory || album.mkdirs())
        val source = file(token); val target = File(album, name(token, entry.finish()))
        if (!target.exists()) { val waiting = File(album, ".$token.pending")
            try {
                FileOutputStream(waiting).use { output -> FileInputStream(source).use { it.copyTo(output, 64 * 1024) }; output.fd.sync() }
                check(digest(FileInputStream(waiting)) == expected && !target.exists() && waiting.renameTo(target))
            } finally { waiting.delete() } }
        trace.measure(VideoStorageStage.READBACK_HASH) { check(digest(FileInputStream(target)) == expected) }
        val done = java.util.concurrent.CountDownLatch(1); var scanned: Uri? = null
        trace.measure(VideoStorageStage.PROVIDER_COMMIT) {
            android.media.MediaScannerConnection.scanFile(app, arrayOf(target.absolutePath), arrayOf("video/mp4")) { _, uri -> scanned = uri; done.countDown() }
            check(done.await(20, java.util.concurrent.TimeUnit.SECONDS)) }
        val uri = checkNotNull(scanned)
        trace.measure(VideoStorageStage.JOURNAL_ACK) { write(entry.put("published", uri.toString()).removeAndReturn("pending")) }
        trace.acknowledge(); trace.measure(VideoStorageStage.ORIGINAL_CLEANUP) { source.delete() }
        return VideoWriteResult(RecordingResult.Published(PublishedMedia(MediaUri(uri.toString()), MediaKind.VIDEO), measured.hasAudio), measured)
    }
    fun export(token: String, destination: Uri): VideoWriteResult {
        worker()
        if (!runCatching { read(token).optBoolean("finalized") }.getOrDefault(false))
            return VideoWriteResult(RecordingResult.Failed(RecordingError.NO_VALID_DATA, MediaOutput.Recoverable(retained(token, false))))
        var measured: VideoMeasurement? = null
        return try {
            // Validate the supported SAF destination and typed result BEFORE any destructive open,
            // journal acknowledgement or original removal. Our retained provider is never a sink.
            require(destination.scheme == "content" && destination.authority != "${app.packageName}.retained" && DocumentsContract.isDocumentUri(app, destination))
            val uri = MediaUri(destination.toString())
            val inspected = inspectFile(token); measured = inspected
            val publication = RecordingResult.Published(PublishedMedia(uri, MediaKind.VIDEO), inspected.hasAudio)
            val source = file(token); val expected = digest(FileInputStream(source))
            val descriptor = requireNotNull(resolver.openFileDescriptor(destination, "wt"))
            ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { output ->
                FileInputStream(source).use { it.copyTo(output, 64 * 1024) }; output.flush(); output.fd.sync()
            }
            check(digest(requireNotNull(resolver.openInputStream(destination))) == expected)
            check(inspect(destination) == inspected)
            write(read(token).put("published", destination.toString()).put("exported", true))
            source.delete()
            VideoWriteResult(publication, inspected)
        } catch (_: Exception) { VideoWriteResult(RecordingResult.Failed(RecordingError.PUBLICATION_FAILED,
            if (file(token).exists()) MediaOutput.Recoverable(retained(token, measured != null)) else MediaOutput.None), measured) }
    }
    fun retained(): List<RetainedVideo> {
        worker()
        return tokens().mapNotNull { token -> runCatching {
            val entry = read(token)
            if (entry.has("published") || !file(token).exists()) null else if (entry.finish() != null && !entry.optBoolean("finalized")) null else RetainedVideo(token, name(token, entry.finish()), entry.optBoolean("finalized") && runCatching { inspectFile(token) }.isSuccess,
                entry.optString("error").let { value -> RecordingError.entries.firstOrNull { it.name == value } })
        }.getOrNull() }
    }
    /** Only a previous process can be recovered this way; never inspect/acknowledge an active writer. */
    fun reconcile() {
        worker()
        for (token in tokens()) runCatching {
            val entry = read(token)
            if (!entry.has("published") && !entry.optBoolean("finalized") && entry.finish() != null && entry.optString("writer") != VideoProcess.nonce) discardFinished(token)
            else if (!entry.has("published") && !entry.optBoolean("finalized") && entry.optString("writer") != VideoProcess.nonce && file(token).exists()) {
                val playable = runCatching { inspectFile(token) }.isSuccess
                write(entry.put("finalized", playable).put("valid", playable)
                    .put("error", if (playable) RecordingError.LIFECYCLE_INTERRUPTED.name else RecordingError.NO_VALID_DATA.name))
            }
        }
    }
    /** Memory-only ownership lookup: never races another worker's AtomicFile write. */
    fun ownsPublishedThumbnail(uri: Uri): Boolean { worker(); return VideoPublishedReceipts.contains(app.packageName,uri.toString()) }
    fun lastPublished(): Uri? { worker(); return tokens().mapNotNull { token -> runCatching { read(token) }.getOrNull() }
        .filter { it.has("published") }.maxByOrNull { it.optLong("created") }?.getString("published")?.toUri()?.also {VideoPublishedReceipts.remember(app.packageName,it.toString())} }
    fun privateViewUri(token: String): Uri = FileProvider.getUriForFile(app, "${app.packageName}.retained", file(token))
    private fun JSONObject.removeAndReturn(key: String): JSONObject { remove(key); return this }
    companion object { /** Films that Android itself lists in the album's folder are this app's own. */ fun recognise(app: Context, uris: List<String>) = uris.forEach { VideoPublishedReceipts.remember(app.packageName, it) } }
}
