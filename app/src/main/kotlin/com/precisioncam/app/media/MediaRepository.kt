package com.precisioncam.app.media

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.precisioncam.app.camera.ExifSummary
import com.precisioncam.core.camera.AppliedProcessing
import com.precisioncam.core.camera.CameraError
import com.precisioncam.core.camera.CaptureOutcome
import com.precisioncam.core.camera.PhotoDecision
import com.precisioncam.core.device.CameraCapabilities
import com.precisioncam.core.media.MediaKind
import com.precisioncam.core.media.MediaUri
import com.precisioncam.core.media.PrivateMediaInventory
import com.precisioncam.core.media.PublishedMedia
import com.precisioncam.core.media.RecoverableMedia
import com.precisioncam.core.media.RetentionLocation
import com.precisioncam.core.performance.ThermalState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PhotoPersistResult(
    val outcome: CaptureOutcome,
    val exifSummary: ExifSummary = ExifSummary(),
)

/**
 * Privacy-first MediaRepository implementing docs/architecture/MEDIA_AND_PRIVACY_CONTRACT.md:
 * - API 29+: Owned pending MediaStore transaction -> sanitize GPS/serials -> validate decode -> publish.
 * - API 23-28: WRITE_EXTERNAL_STORAGE (maxSdk 28) if granted, else durable private retention + SAF export.
 * - Preserves photographic EXIF (ISO, exposure, aperture, focal length, timestamp, orientation).
 * - Generates redacted schemaVersion 0.2 diagnostic reports excluding personal/EXIF/nonce fields.
 */
class MediaRepository(private val context: Context) {

    private val retainedDir: File = File(context.noBackupFilesDir, "retained_media").apply { mkdirs() }
    private val journalFile: File = File(retainedDir, "journal.json")

    private val _privateInventory = MutableStateFlow(PrivateMediaInventory())
    val privateInventory: StateFlow<PrivateMediaInventory> = _privateInventory.asStateFlow()

    init {
        reconcileRetainedJournal()
    }

    fun reconcileRetainedJournal() {
        val records = readJournalEntries().filter { entry ->
            val file = File(retainedDir, "${entry.token}.jpg")
            file.exists() && file.length() > 0L
        }
        writeJournalEntries(records)
        _privateInventory.value = PrivateMediaInventory(retained = records)
    }

    suspend fun persistCapturedJpeg(
        tempJpegFile: File,
        applied: AppliedProcessing,
        mirrorHorizontally: Boolean,
    ): PhotoPersistResult = withContext(Dispatchers.IO) {
        try {
            if (!tempJpegFile.exists() || tempJpegFile.length() == 0L) {
                return@withContext PhotoPersistResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED))
            }

            if (mirrorHorizontally) {
                applyHorizontalMirrorPreservingExif(tempJpegFile)
            }

            // Sanitize GPS & known serial/owner tags while preserving photographic EXIF
            val exifSummary = sanitizeExifAndExtractSummary(tempJpegFile)

            // Validate JPEG is genuinely decodable before publication
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempJpegFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext PhotoPersistResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED))
            }
            val finalSummary = if (exifSummary.resolutionText.isBlank()) {
                exifSummary.copy(resolutionText = "${bounds.outWidth}×${bounds.outHeight}")
            } else {
                exifSummary
            }

            val profileTag = when (applied.profile) {
                com.precisioncam.core.processing.PhotoProfile.NATURAL -> "NAT"
                com.precisioncam.core.processing.PhotoProfile.PRECISION_ADAPTIVE -> "ADP"
                com.precisioncam.core.processing.PhotoProfile.MAXIMUM_QUALITY -> "MAX"
            }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val displayName = "PCAM_${timestamp}_${profileTag}.jpg"

            val publishedUri = publishJpegToMediaStore(tempJpegFile, displayName)
            if (publishedUri != null) {
                return@withContext PhotoPersistResult(
                    outcome = CaptureOutcome.Published(
                        media = PublishedMedia(MediaUri(publishedUri.toString()), MediaKind.PHOTO),
                        applied = applied,
                    ),
                    exifSummary = finalSummary,
                )
            }

            // Fallback to durable app-private retention (never cache, never falsely claimed as Published)
            val retained = retainInDurablePrivateStorage(tempJpegFile, MediaKind.PHOTO)
            if (retained != null) {
                return@withContext PhotoPersistResult(
                    outcome = CaptureOutcome.Retained(retained),
                    exifSummary = finalSummary,
                )
            }

            PhotoPersistResult(CaptureOutcome.Failed(CameraError.STORAGE_FULL))
        } catch (_: IOException) {
            PhotoPersistResult(CaptureOutcome.Failed(CameraError.STORAGE_FULL))
        } catch (_: Exception) {
            PhotoPersistResult(CaptureOutcome.Failed(CameraError.SAVE_FAILED))
        } finally {
            runCatching { tempJpegFile.delete() }
        }
    }

    fun createVideoMediaStoreContentValues(): ContentValues {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "PCAM_VID_${timestamp}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/PrecisionCam")
            }
        }
    }

    suspend fun exportRetainedToUri(token: String, destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (token.isBlank() || token.contains('/') || token.contains('\\')) return@withContext false
        val currentEntries = readJournalEntries()
        if (currentEntries.none { it.token == token }) return@withContext false
        val sourceFile = File(retainedDir, "$token.jpg")
        if (!sourceFile.exists()) return@withContext false
        try {
            val out = context.contentResolver.openOutputStream(destinationUri) ?: return@withContext false
            out.use { outputStream ->
                sourceFile.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
                outputStream.flush()
            }
            sourceFile.delete()
            val remaining = currentEntries.filterNot { it.token == token }
            writeJournalEntries(remaining)
            _privateInventory.value = PrivateMediaInventory(retained = remaining)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadThumbnailBitmap(uri: Uri, targetSizePx: Int = 256): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val sample = computeSampleSize(bounds.outWidth, bounds.outHeight, targetSizePx)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun loadRetainedThumbnailBitmap(token: String, targetSizePx: Int = 256): Bitmap? {
        if (token.isBlank() || token.contains('/') || token.contains('\\')) return null
        val file = File(retainedDir, "$token.jpg")
        if (!file.exists() || file.length() == 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val sample = computeSampleSize(bounds.outWidth, bounds.outHeight, targetSizePx)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    fun resolveAppVersionName(): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.takeIf { it.isNotBlank() } ?: "0.0.1-p0"
        } catch (_: Exception) {
            "0.0.1-p0"
        }
    }

    fun buildRedactedDiagnosticJson(
        appVersion: String,
        capabilities: CameraCapabilities?,
        thermalState: ThermalState,
        lastDecision: PhotoDecision?,
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", "0.2")
        root.put("appVersion", appVersion)
        root.put("androidApiLevel", Build.VERSION.SDK_INT)
        root.put("thermalState", thermalState.name)
        root.put("unexportedPrivateMediaCount", _privateInventory.value.unexportedPrivateMediaCount)

        if (capabilities != null) {
            val cam = JSONObject()
            // Redacted alias only — never raw cameraId or processNonce or build fingerprint
            cam.put("cameraAlias", "${capabilities.facing.name.lowercase(Locale.US)}_primary")
            cam.put("facing", capabilities.facing.name)
            cam.put("hardwareLevel", capabilities.hardwareLevel.name)
            cam.put("generationNumber", capabilities.generation.number)
            cam.put("physicalCameraCount", capabilities.physicalCameraIds.size)

            val featObj = JSONObject()
            capabilities.features.forEach { (feature, evidence) ->
                featObj.put(feature.name, evidence.support.name)
            }
            cam.put("features", featObj)

            val sessionsArr = JSONArray()
            capabilities.sessions.forEach { combo ->
                val sObj = JSONObject()
                sObj.put("support", combo.verification?.evidence?.support?.name ?: "UNKNOWN")
                val streamsArr = JSONArray()
                combo.configuration.streams.forEach { st ->
                    streamsArr.put("${st.role.name}:${st.format.name}:${st.width}x${st.height}")
                }
                sObj.put("streams", streamsArr)
                sessionsArr.put(sObj)
            }
            cam.put("sessions", sessionsArr)
            root.put("activeCamera", cam)
        }

        if (lastDecision != null) {
            val decObj = JSONObject()
            when (lastDecision) {
                is PhotoDecision.Available -> {
                    decObj.put("status", "AVAILABLE")
                    decObj.put("pipeline", lastDecision.pipeline.name)
                    decObj.put("requestedProfile", lastDecision.requestedProfile.name)
                    decObj.put("plannedProfile", lastDecision.plannedProfile.name)
                    decObj.put("fallbackReasons", JSONArray(lastDecision.fallbackReasons.map { it.name }))
                }
                is PhotoDecision.Unavailable -> {
                    decObj.put("status", "UNAVAILABLE")
                    decObj.put("reason", lastDecision.reason.name)
                }
            }
            root.put("lastPhotoDecision", decObj)
        }
        return root.toString(2)
    }

    private fun publishJpegToMediaStore(sourceFile: File, displayName: String): Uri? {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/PrecisionCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            return try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                    out.flush()
                } ?: throw IOException("Unable to open MediaStore output stream")
                val publishValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
                uri
            } catch (_: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } else {
            val hasWrite = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasWrite) return null
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            return try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                    out.flush()
                } ?: throw IOException("Unable to open legacy MediaStore output stream")
                uri
            } catch (_: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        }
    }

    internal fun retainInDurablePrivateStorage(sourceFile: File, kind: MediaKind): RecoverableMedia? {
        return try {
            val token = "pcam_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val destFile = File(retainedDir, "$token.jpg")
            sourceFile.copyTo(destFile, overwrite = true)
            val recoverable = RecoverableMedia(
                token = token,
                kind = kind,
                location = RetentionLocation.APP_PRIVATE_DURABLE,
                decodable = true,
            )
            val updated = readJournalEntries() + recoverable
            writeJournalEntries(updated)
            _privateInventory.value = PrivateMediaInventory(retained = updated)
            recoverable
        } catch (_: Exception) {
            null
        }
    }

    internal fun sanitizeExifAndExtractSummary(file: File): ExifSummary {
        return try {
            val exif = ExifInterface(file.absolutePath)
            // Location is off by default: strip any encoder-emitted GPS or owner/serial identifier tags
            val tagsToStrip = listOf(
                ExifInterface.TAG_GPS_LATITUDE,
                ExifInterface.TAG_GPS_LATITUDE_REF,
                ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_LONGITUDE_REF,
                ExifInterface.TAG_GPS_ALTITUDE,
                ExifInterface.TAG_GPS_ALTITUDE_REF,
                ExifInterface.TAG_GPS_TIMESTAMP,
                ExifInterface.TAG_GPS_DATESTAMP,
                ExifInterface.TAG_GPS_PROCESSING_METHOD,
                ExifInterface.TAG_BODY_SERIAL_NUMBER,
                ExifInterface.TAG_CAMERA_OWNER_NAME,
                ExifInterface.TAG_LENS_SERIAL_NUMBER,
                ExifInterface.TAG_ARTIST,
            )
            tagsToStrip.forEach { tag -> exif.setAttribute(tag, null) }
            exif.saveAttributes()

            val width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            val height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
            val expSec = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0)
            val fNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
            val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)

            ExifSummary(
                resolutionText = if (width > 0 && height > 0) "${width}×${height}" else "",
                isoText = iso?.let { "ISO $it" },
                exposureText = formatExposureTime(expSec),
                apertureText = if (fNum > 0.0) String.format(Locale.US, "f/%.1f", fNum) else null,
                focalLengthText = if (focal > 0.0) String.format(Locale.US, "%.1fmm", focal) else null,
            )
        } catch (_: Exception) {
            ExifSummary()
        }
    }

    internal fun applyHorizontalMirrorPreservingExif(file: File) {
        try {
            val exifBefore = ExifInterface(file.absolutePath)
            val tagsToPreserve = listOf(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME_DIGITIZED,
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                ExifInterface.TAG_WHITE_BALANCE,
                ExifInterface.TAG_FLASH,
                ExifInterface.TAG_METERING_MODE,
                ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
            )
            val savedTags = tagsToPreserve.mapNotNull { tag ->
                exifBefore.getAttribute(tag)?.let { value -> tag to value }
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return
            val matrix = Matrix().apply { postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f) }
            val mirrored = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            bitmap.recycle()
            FileOutputStream(file).use { out ->
                mirrored.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            mirrored.recycle()
            val exifAfter = ExifInterface(file.absolutePath)
            savedTags.forEach { (tag, value) ->
                exifAfter.setAttribute(tag, value)
            }
            exifAfter.saveAttributes()
        } catch (_: Exception) {
            // Keep unmirrored original if mirror fails
        }
    }

    private fun formatExposureTime(seconds: Double): String? {
        if (seconds <= 0.0) return null
        return if (seconds >= 1.0) {
            String.format(Locale.US, "%.1fs", seconds)
        } else {
            val denom = (1.0 / seconds).toInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }

    private fun readJournalEntries(): List<RecoverableMedia> {
        if (!journalFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(journalFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val token = obj.getString("token")
                    val kind = MediaKind.valueOf(obj.getString("kind"))
                    val loc = RetentionLocation.valueOf(obj.getString("location"))
                    val decodable = obj.optBoolean("decodable", true)
                    add(RecoverableMedia(token, kind, loc, decodable))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeJournalEntries(entries: List<RecoverableMedia>) {
        try {
            val arr = JSONArray()
            entries.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("token", item.token)
                        put("kind", item.kind.name)
                        put("location", item.location.name)
                        put("decodable", item.decodable)
                    },
                )
            }
            val tmp = File(retainedDir, "journal.json.tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(journalFile)
        } catch (_: Exception) {
            // Best effort atomic persistence
        }
    }

    private fun computeSampleSize(width: Int, height: Int, target: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while ((width / (sample * 2)) >= target && (height / (sample * 2)) >= target) {
            sample *= 2
        }
        return sample
    }
}
