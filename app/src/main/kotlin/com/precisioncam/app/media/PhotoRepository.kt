package com.precisioncam.app.media

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteFullException
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.DocumentsContract
import android.system.ErrnoException
import android.system.OsConstants
import android.util.AtomicFile
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.core.camera.*
import com.precisioncam.core.media.*
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.app.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class RetainedPhoto(val token: String, val displayName: String, val createdMillis: Long, val decodable: Boolean)
/** A photo of this app that reached the gallery. [tag] names the processing step that produced it. */
data class PublishedPhoto(val uri: Uri, val createdMillis: Long, val tag: String?)
data class PhotoFileMeasurement(val width: Int, val height: Int, val bytes: Long, val exposureSeconds: Double?, val iso: Int?, val orientation: Int, val encodedPayloadPreserved: Boolean)
data class PhotoStorageTimings(val privateWriteMillis: Double?, val renderValidateMillis: Double?, val publicationMillis: Double?, val totalMillis: Double)
data class PhotoWriteResult(val outcome: CaptureOutcome, val failure: CameraError? = null, val measurement: PhotoFileMeasurement? = null, val timings: PhotoStorageTimings? = null)
enum class FileFirstFailure { DISABLED, WORKER_REQUIRED, LIMIT, DISK, MEMORY, LEGACY_PUBLICATION, LENGTH, INTEGRITY, CANCELLED, DEADLINE, PREPARATION }
data class FileFirstResult(val write: PhotoWriteResult, val failure: FileFirstFailure? = null, val bufferBytes: Int = BoundedTransfer.BUFFER_BYTES)

/** All IO calls run on a serialized worker; private viewing only constructs a granted URI. */
class PhotoRepository(private val context: Context) {
    private val resolver = context.contentResolver
    /** Says where the phone is at this moment. Without it, or when it answers null, photos say nothing about their place. */
    @Volatile var here: () -> Place? = { null }
    // P0 backup/transfer exclusions and allowBackup=false cover both private directories.
    private val images by lazy { File(context.filesDir, "captures").apply { check(isDirectory || mkdirs()) } }
    private val originals by lazy { File(context.filesDir, "capture-originals").apply { check(isDirectory || mkdirs()) } }
    private val journal by lazy { File(context.filesDir, "photo-journal").apply { check(isDirectory || mkdirs()) } }
    private val tagPattern = Regex("[a-z]{1,12}")
    private val tokenPattern = Regex("[a-f0-9]{32}")
    private data class Entry(
        val token: String, val created: Long, val complete: Boolean = false,
        val pending: String? = null, val document: String? = null, val published: String? = null,
        val legacyWritten: Boolean = false, val rotation: Int = 0,
        val capturedLength: Int = 0, val capturedSha256: String? = null,
        val schema: Int = 1, val mirrored: Boolean = false, val tag: String? = null,
        /** Format that the photo is cut to, or null for the whole picture. The untouched one stays private until then. */ val ratio: Double? = null,
        /** Where it was taken, when the owner wants that in the photo. */ val place: Place? = null,
    ) {
        val name: String get() {
            val format = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            return "${if (BuildConfig.EXPERIMENTAL_BUILD) "PCLAB" else "PC"}_${format.format(Date(created))}_$token${tag?.let { "_$it" }.orEmpty()}.jpg"
        }
        fun retained() = RecoverableMedia(token, MediaKind.PHOTO, RetentionLocation.APP_PRIVATE_DURABLE, complete)
    }
    private fun image(token: String): File { require(tokenPattern.matches(token)); return File(images, "$token.jpg") }
    private fun original(token: String): File { require(tokenPattern.matches(token)); return File(originals, "$token.jpg") }
    private fun record(token: String): AtomicFile { require(tokenPattern.matches(token)); return AtomicFile(File(journal, "$token.json")) }
    private fun write(entry: Entry) {
        val value = JSONObject().put("schema", entry.schema).put("token", entry.token).put("created", entry.created)
            .put("complete", entry.complete).put("pending", entry.pending).put("document", entry.document)
            .put("published", entry.published).put("legacyWritten", entry.legacyWritten).put("rotation", entry.rotation).put("mirrored", entry.mirrored).put("tag", entry.tag).put("ratio", entry.ratio)
            .put("place", entry.place?.let { JSONObject().put("latitude", it.latitude).put("longitude", it.longitude).put("altitude", it.altitude) })
            .put("capturedLength", entry.capturedLength).put("capturedSha256", entry.capturedSha256)
        val file = record(entry.token)
        val stream = file.startWrite()
        try { stream.write(value.toString().toByteArray(Charsets.UTF_8)); file.finishWrite(stream) }
        catch (error: Exception) { file.failWrite(stream); throw error }
    }
    private fun read(token: String): Entry {
        val json = JSONObject(record(token).openRead().bufferedReader().use { it.readText() })
        val schema = json.getInt("schema")
        require(schema in 1..2 && json.getString("token") == token)
        if (schema == 2) require(json.getLong("capturedLength") in 4..MAX_FILE_BYTES &&
            json.getString("capturedSha256").matches(Regex("[0-9a-f]{64}")))
        fun nullable(key: String) = if (json.isNull(key)) null else json.getString(key)
        return Entry(token, json.getLong("created"), json.getBoolean("complete"), nullable("pending"),
            nullable("document"), nullable("published"), json.optBoolean("legacyWritten"), json.optInt("rotation", 0),
            json.optInt("capturedLength", 0), nullable("capturedSha256"), schema, json.optBoolean("mirrored"), nullable("tag")?.takeIf(tagPattern::matches), json.optDouble("ratio").takeIf { it in 1.0..PhotoFormat.LONGEST },
            json.optJSONObject("place")?.let { at -> runCatching { Place(at.getDouble("latitude"), at.getDouble("longitude"), at.optDouble("altitude").takeIf { it.isFinite() }) }.getOrNull() })
    }
    private fun entries(): List<Entry> = journal.listFiles().orEmpty().map { it.name.removeSuffix(".bak").removeSuffix(".new") }
        .filter { it.endsWith(".json") }.distinct().mapNotNull { runCatching { read(it.removeSuffix(".json")) }.getOrNull() }

    @Synchronized fun retained(): List<RetainedPhoto> = entries().filter { it.published == null && (image(it.token).exists() || original(it.token).exists() || File(originals, "${it.token}.jpg.new").exists()) }
        .sortedByDescending { it.created }.map { RetainedPhoto(it.token, it.name, it.created, it.complete) }

    @Synchronized fun lastPublished(): Uri? = entries().filter { it.published != null }.maxByOrNull { it.created }
        ?.published?.let(Uri::parse)

    /** Newest first. Photos that were deleted elsewhere are left out. */
    fun published(): List<PublishedPhoto> = synchronized(this) { entries() }.filter { it.published != null }.sortedByDescending { it.created }
        .mapNotNull { entry -> val uri = entry.published!!.toUri(); if (runCatching { rowExists(uri) }.getOrNull() == false) null else PublishedPhoto(uri, entry.created, entry.tag) }

    /** A finished picture that is too large for memory, from a full-sensor capture or from post-processing. */
    @Synchronized fun saveFile(file: File, receipt: TransferReceipt, rotation: Int, mirrored: Boolean = false, tag: String? = null, ratio: Double? = null, place: Place? = here()): PhotoWriteResult {
        require(tag == null || tagPattern.matches(tag))
        val result = transfer({ FileInputStream(file) }, receipt, rotation, true, 180_000, { false }, MAX_FILE_BYTES, mirrored, tag, ratio, place)
        return if (result.failure == FileFirstFailure.DISK) PhotoWriteResult(CaptureOutcome.Failed(CameraError.STORAGE_FULL), CameraError.STORAGE_FULL) else result.write
    }

    /** Reconcile only our journalled rows/files; never scan/delete arbitrary user media. */
    @Synchronized fun reconcile() {
        entries().forEach { recorded ->
            var entry = recorded
            if (entry.published != null) { image(entry.token).delete(); original(entry.token).delete(); return@forEach }
            // Never mistake a partial JPEG's decodable prefix for a complete captured payload.
            if ((!entry.complete || !image(entry.token).exists()) && restoreOriginal(entry)) {
                entry = runCatching { render(entry) }.getOrDefault(entry)
            }
            val pending = entry.pending?.let(Uri::parse)
            if (pending != null && Build.VERSION.SDK_INT >= 29) {
                when (runCatching { pendingState(pending) }.getOrNull()) {
                    false -> if (runCatching { validate { resolver.openInputStream(pending) ?: throw IOException() } }.isSuccess) finish(entry, pending)
                    true -> { discardPending(entry, pending); write(entry.copy(pending = null)) }
                    null -> if (runCatching { rowExists(pending) }.getOrNull() == false) write(entry.copy(pending = null))
                }
            }
            val document = entry.document?.let(Uri::parse)
            if (document != null && entry.complete && runCatching { identical(image(entry.token), document) }.getOrDefault(false)) finish(entry, document)
        }
        entries().filter { it.published != null }.sortedByDescending { it.created }.drop(128).forEach { record(it.token).delete() }
    }

    @Synchronized fun save(bytes: ByteArray, rotation: Int, publish: Boolean = true, mirrored: Boolean = false, tag: String? = null, ratio: Double? = null, place: Place? = here()): PhotoWriteResult {
        val started = System.nanoTime()
        var written: Double? = null
        var rendered: Double? = null
        var published: Double? = null
        fun elapsed(since: Long) = (System.nanoTime() - since) / 1_000_000.0
        fun measured(result: PhotoWriteResult) = result.copy(timings = PhotoStorageTimings(written, rendered, published, elapsed(started)))
        var entry = Entry(UUID.randomUUID().toString().replace("-", ""), System.currentTimeMillis(), rotation = rotation, mirrored = mirrored, tag = tag, ratio = ratio, place = place,
            capturedLength = bytes.size, capturedSha256 = hex(MessageDigest.getInstance("SHA-256").digest(bytes)))
        try {
            require(rotation in setOf(0, 90, 180, 270) && (tag == null || tagPattern.matches(tag)))
            require(bytes.size >= 4 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte())
            write(entry)
            val atomic = AtomicFile(original(entry.token))
            val output = atomic.startWrite()
            try { output.write(bytes); output.fd.sync(); atomic.finishWrite(output) }
            catch (error: Exception) { atomic.failWrite(output); throw error }
            written = elapsed(started)
            val renderStarted = System.nanoTime()
            entry = render(entry)
            rendered = elapsed(renderStarted)
            val file = image(entry.token)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val exif = ExifInterface(file)
            val measurement = PhotoFileMeasurement(bounds.outWidth, bounds.outHeight, file.length(),
                exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0 && it.isFinite() },
                exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0).takeIf { it > 0 },
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0), ratio == null)
            val publishStarted = System.nanoTime()
            val result = if (publish) publishEntry(entry) else PhotoWriteResult(CaptureOutcome.Retained(entry.retained()))
            published = if (publish) elapsed(publishStarted) else null
            return measured(result.copy(measurement = measurement))
        } catch (error: Exception) {
            // Never delete the only captured copy after a write, EXIF or publication error.
            return measured(if (image(entry.token).exists() || original(entry.token).exists()) PhotoWriteResult(CaptureOutcome.Retained(entry.retained()), classify(error))
            else PhotoWriteResult(CaptureOutcome.Failed(classify(error)), classify(error)))
        }
    }

    /** Lab-only media ingress, NOT a CameraX high-resolution acquisition adapter.
     * The caller retains its complete source until this durable transaction acknowledges it.
     * New lab files use schema 2 so strict JPEG completion also survives recovery.
     * Existing schema-1 Natural captures are not migrated. The 128MiB ceiling fits the Int length.
     */
    @Synchronized fun importLabJpeg(openSource: () -> InputStream, receipt: TransferReceipt, rotation: Int,
        publish: Boolean = false, deadlineMillis: Long = 30_000, cancelled: () -> Boolean = { false }): FileFirstResult {
        fun rejected(failure: FileFirstFailure) = FileFirstResult(PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED), CameraError.SAVE_FAILED), failure)
        if (!BuildConfig.EXPERIMENTAL_BUILD || BuildConfig.APPLICATION_ID !in setOf("com.precisioncam.app.lab", "com.precisioncam.app.lab.p23") || context.packageName != BuildConfig.APPLICATION_ID)
            return rejected(FileFirstFailure.DISABLED)
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) return rejected(FileFirstFailure.WORKER_REQUIRED)
        if (publish && Build.VERSION.SDK_INT < 29) return if (receipt.length in 4..HighResolutionPolicy.MAX_LAB_FILE_BYTES) rejected(FileFirstFailure.LEGACY_PUBLICATION) else rejected(FileFirstFailure.LIMIT)
        return transfer(openSource, receipt, rotation, publish, deadlineMillis, cancelled, HighResolutionPolicy.MAX_LAB_FILE_BYTES, false, null)
    }

    private fun transfer(openSource: () -> InputStream, receipt: TransferReceipt, rotation: Int, publish: Boolean, deadlineMillis: Long,
        cancelled: () -> Boolean, limit: Long, mirrored: Boolean, tag: String?, ratio: Double? = null, place: Place? = null): FileFirstResult {
        fun rejected(failure: FileFirstFailure) = FileFirstResult(PhotoWriteResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED), CameraError.SAVE_FAILED), failure)
        if (receipt.length !in 4..limit || !receipt.sha256.matches(Regex("[0-9a-f]{64}")) || rotation !in setOf(0, 90, 180, 270))
            return rejected(FileFirstFailure.LIMIT)
        // Conservative current free blocks; do not assume reclaimable caches are already reserved.
        var available = runCatching { android.os.StatFs(context.filesDir.path).availableBytes }.getOrDefault(0)
        for (size in listOf(HighResolutionPolicy.DISK_RESERVE_BYTES) + List(4) { receipt.length }) {
            if (size > available) return rejected(FileFirstFailure.DISK); available -= size
        }
        val started = System.nanoTime()
        var aborted: FileFirstFailure? = null
        val checkpoint = {
            if (cancelled()) { aborted = FileFirstFailure.CANCELLED; throw TransferAborted(TransferFailure.CANCELLED) }
            if (deadlineMillis <= 0 || (System.nanoTime() - started) / 1_000_000 >= deadlineMillis) {
                aborted = FileFirstFailure.DEADLINE; throw TransferAborted(TransferFailure.DEADLINE)
            }
        }
        var entry = Entry(UUID.randomUUID().toString().replace("-", ""), System.currentTimeMillis(), rotation = rotation,
            capturedLength = receipt.length.toInt(), capturedSha256 = receipt.sha256, schema = 2, mirrored = mirrored, tag = tag, ratio = ratio, place = place)
        try {
            checkpoint(); write(entry)
            val atomic = AtomicFile(original(entry.token))
            val output = atomic.startWrite()
            try {
                openSource().use { BoundedTransfer.copyVerified(it, output, receipt.length, receipt.sha256, limit, checkpoint) }
                output.fd.sync(); atomic.finishWrite(output)
            } catch (error: Throwable) {
                // Preserve partial owned bytes, marked incomplete. Hash/length gates prevent false recovery.
                // Never delete the caller's complete source or reinterpret a decodable prefix as complete.
                runCatching { output.fd.sync() }; runCatching { atomic.finishWrite(output) }; runCatching { output.close() }
                throw error
            }
            val written = (System.nanoTime() - started) / 1_000_000.0
            checkpoint()
            val renderStarted = System.nanoTime()
            entry = render(entry)
            val rendered = (System.nanoTime() - renderStarted) / 1_000_000.0
            checkpoint()
            val file = image(entry.token)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(file.path, bounds)
            val exif = ExifInterface(file)
            val measured = PhotoFileMeasurement(bounds.outWidth, bounds.outHeight, file.length(),
                exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0 && it.isFinite() },
                exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0).takeIf { it > 0 }, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0), ratio == null)
            val publicationStarted = System.nanoTime()
            val result = if (publish) publishEntry(entry, checkpoint) else PhotoWriteResult(CaptureOutcome.Retained(entry.retained()))
            return FileFirstResult(result.copy(measurement = measured, timings = PhotoStorageTimings(written, rendered,
                if (publish) (System.nanoTime() - publicationStarted) / 1_000_000.0 else null, (System.nanoTime() - started) / 1_000_000.0)),
                if (result.outcome is CaptureOutcome.Published) null else aborted ?: result.failure?.let { FileFirstFailure.PREPARATION })
        } catch (_: OutOfMemoryError) {
            val retained = original(entry.token).exists() || image(entry.token).exists() || File(originals, "${entry.token}.jpg.new").exists()
            return FileFirstResult(PhotoWriteResult(if (retained) CaptureOutcome.Retained(entry.retained()) else CaptureOutcome.Failed(CameraError.SAVE_FAILED), CameraError.SAVE_FAILED), FileFirstFailure.MEMORY)
        } catch (error: Exception) {
            val reason = aborted ?: when ((error as? TransferAborted)?.failure) {
                TransferFailure.LIMIT -> FileFirstFailure.LIMIT; TransferFailure.LENGTH -> FileFirstFailure.LENGTH
                TransferFailure.INTEGRITY -> FileFirstFailure.INTEGRITY; else -> FileFirstFailure.PREPARATION
            }
            val retained = original(entry.token).exists() || image(entry.token).exists() || File(originals, "${entry.token}.jpg.new").exists()
            return FileFirstResult(PhotoWriteResult(if (retained) CaptureOutcome.Retained(entry.retained()) else CaptureOutcome.Failed(classify(error)), classify(error)), reason)
        }
    }

    @Synchronized fun retry(token: String): PhotoWriteResult { return try {
        var entry = read(token)
        if (!entry.complete && restoreOriginal(entry)) entry = render(entry)
        check(entry.complete && entry.published == null)
        validate { FileInputStream(image(token)) }
        if (entry.pending != null && Build.VERSION.SDK_INT >= 29) {
            val uri = entry.pending.toUri()
            when (runCatching { pendingState(uri) }.getOrNull()) {
                false -> { finish(entry, uri); return PhotoWriteResult(CaptureOutcome.Published(PublishedMedia(MediaUri(uri.toString()), MediaKind.PHOTO), AppliedProcessing(PhotoProfile.NATURAL))) }
                true -> { discardPending(entry, uri); entry = entry.copy(pending = null); write(entry) }
                null -> if (runCatching { rowExists(uri) }.getOrNull() == false) {
                    entry = entry.copy(pending = null); write(entry)
                } else return PhotoWriteResult(CaptureOutcome.Retained(entry.retained()), CameraError.SAVE_FAILED)
            }
        }
        publishEntry(entry)
    } catch (error: Exception) { PhotoWriteResult(CaptureOutcome.Failed(classify(error)), classify(error)) }
    }

    private fun publishEntry(entry: Entry, checkpoint: () -> Unit = {}): PhotoWriteResult = when (StoragePolicy.destination(
        Build.VERSION.SDK_INT, permissionGranted(Manifest.permission.WRITE_EXTERNAL_STORAGE), permissionGranted(Manifest.permission.READ_EXTERNAL_STORAGE),
    )) {
        PhotoDestination.PRIVATE_RETENTION -> PhotoWriteResult(CaptureOutcome.Retained(entry.retained()))
        PhotoDestination.PENDING_MEDIASTORE -> if (Build.VERSION.SDK_INT >= 29) publishModern(entry, checkpoint) else error("Invalid storage plan")
        PhotoDestination.LEGACY_GALLERY -> publishLegacy(entry)
    }

    @androidx.annotation.RequiresApi(29)
    private fun publishModern(original: Entry, checkpoint: () -> Unit = {}): PhotoWriteResult {
        var entry = original
        var failure: CameraError? = null
        fun <T> guarded(block: () -> T): T = try { block() } catch (error: Exception) { failure = classify(error); throw error }
        val port = object : PhotoPublicationPort {
            override fun createPending(): MediaUri = guarded {
                checkpoint()
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, entry.name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/${BuildConfig.MEDIA_ALBUM}/")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IOException("No owned row")
                entry = entry.copy(pending = uri.toString())
                try { write(entry) } catch (error: Exception) { discardPending(entry, uri); throw error }
                MediaUri(uri.toString())
            }
            override fun writeAndValidate(uri: MediaUri) = guarded { copyAndValidate(image(entry.token), uri.value.toUri(), checkpoint) }
            override fun commit(uri: MediaUri) = guarded {
                checkpoint()
                check(resolver.update(uri.value.toUri(), ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) == 1)
            }
            override fun isPublished(uri: MediaUri): Boolean = guarded { pendingState(uri.value.toUri()) == false }
            override fun discardIfPending(uri: MediaUri) { discardPending(entry, uri.value.toUri()) }
        }
        val outcome = PhotoPublication.publish(entry.retained(), port)
        if (outcome is CaptureOutcome.Published) finish(entry, outcome.media.uri.value.toUri())
        return PhotoWriteResult(outcome, if (outcome is CaptureOutcome.Retained) failure ?: CameraError.SAVE_FAILED else null)
    }

    private fun pendingState(uri: Uri): Boolean? {
        if (Build.VERSION.SDK_INT < 29) return null
        return resolver.query(uri, arrayOf(MediaStore.Images.Media.IS_PENDING, MediaStore.Images.Media.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) null else if (cursor.getInt(0) == 1) true else if (cursor.getLong(1) > 0) false else null
        }
    }
    private fun rowExists(uri: Uri): Boolean? = resolver.query(uri, arrayOf(MediaStore.Images.Media._ID), null, null, null)?.use { it.moveToFirst() }
    private fun discardPending(entry: Entry, uri: Uri) {
        if (entry.pending == uri.toString() && Build.VERSION.SDK_INT >= 29 && runCatching { pendingState(uri) }.getOrNull() == true) {
            check(resolver.delete(uri, null, null) == 1)
        }
    }

    @Suppress("DEPRECATION")
    private fun publishLegacy(entry: Entry): PhotoWriteResult = try {
        check(Build.VERSION.SDK_INT < 29 && legacyGranted())
        check(Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED)
        val album = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), BuildConfig.MEDIA_ALBUM)
        check(album.isDirectory || album.mkdirs())
        val target = File(album, entry.name)
        write(entry.copy(legacyWritten = true))
        if (!target.exists()) {
            val temporary = File(album, ".${entry.token}.pending")
            FileOutputStream(temporary).use { output -> FileInputStream(image(entry.token)).use { it.copyTo(output) }; output.fd.sync() }
            validate { FileInputStream(temporary) }
            check(!target.exists() && temporary.renameTo(target))
        }
        check(digest { FileInputStream(target) }.contentEquals(digest { FileInputStream(image(entry.token)) }))
        val completion = CountDownLatch(1)
        var scanned: Uri? = null
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("image/jpeg")) { _, uri -> scanned = uri; completion.countDown() }
        check(completion.await(15, TimeUnit.SECONDS))
        val uri = scanned ?: throw IOException("Gallery registration not confirmed")
        check(identical(image(entry.token), uri))
        finish(entry, uri)
        PhotoWriteResult(CaptureOutcome.Published(PublishedMedia(MediaUri(uri.toString()), MediaKind.PHOTO), AppliedProcessing(PhotoProfile.NATURAL)))
    } catch (error: Exception) { PhotoWriteResult(CaptureOutcome.Retained(entry.retained()), classify(error)) }

    @Synchronized fun export(token: String, uri: Uri): PhotoWriteResult = try {
        require(uri.scheme == "content" && DocumentsContract.isDocumentUri(context, uri))
        var entry = read(token)
        check(entry.complete && entry.published == null)
        entry = entry.copy(document = uri.toString())
        write(entry)
        copyAndValidate(image(token), uri)
        finish(entry, uri)
        PhotoWriteResult(CaptureOutcome.Published(PublishedMedia(MediaUri(uri.toString()), MediaKind.PHOTO), AppliedProcessing(PhotoProfile.NATURAL)))
    } catch (error: Exception) {
        val original = runCatching { read(token).retained() }.getOrNull()
        PhotoWriteResult(if (original != null) CaptureOutcome.Retained(original) else CaptureOutcome.Failed(classify(error)), classify(error))
    }

    private fun copyAndValidate(file: File, uri: Uri, checkpoint: () -> Unit = {}) {
        val descriptor = resolver.openFileDescriptor(uri, "wt") ?: throw IOException("Destination unavailable")
        ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { output ->
            FileInputStream(file).use { input ->
                val buffer = ByteArray(BoundedTransfer.BUFFER_BYTES)
                while (true) { checkpoint(); val count = input.read(buffer); if (count < 0) break; output.write(buffer, 0, count) }
            }; output.fd.sync()
        }
        check(identical(file, uri))
        validate { resolver.openInputStream(uri) ?: throw IOException() }
        checkpoint()
    }
    private fun identical(file: File, uri: Uri): Boolean = digest { FileInputStream(file) }.contentEquals(digest { resolver.openInputStream(uri) ?: throw IOException() })
    private fun digest(open: () -> InputStream): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        open().use { input -> val buffer = ByteArray(64 * 1024); while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) } }
        return digest.digest() // Integrity only; never logged/exported as diagnostics.
    }
    private fun finish(entry: Entry, uri: Uri) {
        // If journal persistence fails, keep private bytes; future reconciliation observes the row.
        if (runCatching { write(entry.copy(published = uri.toString(), pending = null, document = null)) }.isSuccess) {
            image(entry.token).delete(); original(entry.token).delete()
        }
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    private fun restoreOriginal(entry: Entry): Boolean {
        fun matches(file: File) = file.exists() && file.length() == entry.capturedLength.toLong() &&
            runCatching { hex(digest { FileInputStream(file) }) == entry.capturedSha256 &&
                (entry.schema == 1 || RandomAccessFile(file, "r").use {
                    if (it.length() < 4 || it.readUnsignedShort() != 0xffd8) false
                    else { it.seek(it.length() - 2); it.readUnsignedShort() == 0xffd9 }
                }) }.getOrDefault(false)
        val file = original(entry.token)
        if (matches(file)) return true
        val unfinished = File(originals, "${entry.token}.jpg.new")
        return !file.exists() && matches(unfinished) && unfinished.renameTo(file)
    }
    private fun render(entry: Entry): Entry {
        check(restoreOriginal(entry))
        val source = original(entry.token)
        fun store(fill: (OutputStream) -> Unit) { val atomic = AtomicFile(image(entry.token)); val stream = atomic.startWrite()
            try { fill(stream); stream.fd.sync(); atomic.finishWrite(stream) } catch (error: Throwable) { atomic.failWrite(stream); throw error } }
        // A photo that cannot be cut is still the photo: it is then kept whole.
        val cut = try { PhotoCutter.of(source, entry.ratio)?.also { cut -> store { PhotoCutter.write(source, cut, it) }; PhotoCutter.describe(source, image(entry.token)) } } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
        if (cut == null) store { into -> FileInputStream(source).use { it.copyTo(into) } }
        sanitize(image(entry.token), PhotoOrientation.exif(entry.rotation, entry.mirrored), entry.place)
        validate { FileInputStream(image(entry.token)) }
        return entry.copy(complete = true).also(::write)
    }

    fun privateViewUri(token: String): Uri = FileProvider.getUriForFile(context, "${context.packageName}.retained", image(token))
    private fun permissionGranted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    private fun legacyGranted(): Boolean = permissionGranted(Manifest.permission.WRITE_EXTERNAL_STORAGE) && permissionGranted(Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun sanitize(file: File, orientation: Int, place: Place?) {
        val encodedBefore = FileInputStream(file).use(JpegPayload::fingerprint)
        val exif = ExifInterface(file)
        val photographicTags = listOf("ExposureTime", "FNumber", "PhotographicSensitivity", "FocalLength", "DateTimeOriginal", "ColorSpace", "WhiteBalance", "MakerNote", "ExposureBiasValue", "ExposureProgram", "MeteringMode", "ShutterSpeedValue", "ApertureValue", "Flash")
        val preserved = photographicTags.associateWith(exif::getAttribute)
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
        // Target known private tags, retaining photographic/color data and opaque MakerNote.
        val privateTags = listOf("GPSVersionID", "GPSLatitudeRef", "GPSLatitude", "GPSLongitudeRef", "GPSLongitude", "GPSAltitudeRef", "GPSAltitude", "GPSTimeStamp", "GPSSatellites", "GPSStatus", "GPSMeasureMode", "GPSDOP", "GPSSpeedRef", "GPSSpeed", "GPSTrackRef", "GPSTrack", "GPSImgDirectionRef", "GPSImgDirection", "GPSMapDatum", "GPSDestLatitudeRef", "GPSDestLatitude", "GPSDestLongitudeRef", "GPSDestLongitude", "GPSDestBearingRef", "GPSDestBearing", "GPSDestDistanceRef", "GPSDestDistance", "GPSProcessingMethod", "GPSAreaInformation", "GPSDateStamp", "GPSDifferential", "GPSHPositioningError", "BodySerialNumber", "CameraOwnerName", "Artist", "LensSerialNumber", "ImageUniqueID")
        privateTags.forEach { exif.setAttribute(it, null) }
        place?.write(exif)
        exif.saveAttributes()
        FileOutputStream(file, true).use { it.fd.sync() }
        val checked = ExifInterface(file)
        check(checked.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) == orientation)
        check(if (place == null) privateTags.all { checked.getAttribute(it) == null } else checked.latLong != null)
        check(preserved.all { (tag, value) -> checked.getAttribute(tag) == value })
        check(encodedBefore.contentEquals(FileInputStream(file).use(JpegPayload::fingerprint))) { "JPEG coding changed during metadata preparation" }
    }
    private fun validate(open: () -> InputStream) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        check(bounds.outWidth > 0 && bounds.outHeight > 0 && bounds.outMimeType == "image/jpeg")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
        val bitmap = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: throw IOException("JPEG decode failed")
        bitmap.recycle()
    }
    private fun classify(error: Throwable): CameraError {
        if (error is TransferAborted && error.failure == TransferFailure.CANCELLED) return CameraError.CANCELLED
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is SQLiteFullException || (cause is ErrnoException && cause.errno == OsConstants.ENOSPC)) return CameraError.STORAGE_FULL
            cause = cause.cause
        }
        return CameraError.SAVE_FAILED
    }
    /** 200 MP at quality 95 stays well below this. */
    private companion object { const val MAX_FILE_BYTES = 256L * 1024 * 1024 }
}
