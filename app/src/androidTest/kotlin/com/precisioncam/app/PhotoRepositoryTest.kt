package com.precisioncam.app

import android.content.ContentValues
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.media.PhotoRepository
import com.precisioncam.core.camera.CaptureOutcome
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/** Synthetic JPEG fixtures exercise storage only. They are never camera/session evidence. */
@RunWith(AndroidJUnit4::class)
class PhotoRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = PhotoRepository(context)
    private val ownedTokens = mutableSetOf<String>()
    private val ownedUris = mutableSetOf<android.net.Uri>()
    private fun fixture(): ByteArray {
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply {
            setPixels(IntArray(64 * 48) { index -> val x = index % 64; val y = index / 64; Color.rgb((x * 17) % 256, (y * 31) % 256, if ((x + y) % 2 == 0) 0 else 255) }, 0, 64, 0, 0, 64, 48)
        }
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output); bitmap.recycle()
        val file = File.createTempFile("storage-fixture", ".jpg", context.cacheDir)
        return try {
            file.writeBytes(output.toByteArray())
            ExifInterface(file).apply {
                setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "1/125")
                setAttribute(ExifInterface.TAG_F_NUMBER, "2.0")
                setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "100")
                setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "4/1")
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:10:19 12:00:00")
                setLatLong(10.0, 20.0)
                setAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER, "fixture-private-serial")
                setAttribute(ExifInterface.TAG_ARTIST, "fixture-private-author")
                saveAttributes()
            }
            file.readBytes()
        } finally { file.delete() }
    }
    private fun retain(): String {
        val outcome = repository.save(fixture(), 90, publish = false).outcome
        assertTrue(outcome is CaptureOutcome.Retained)
        return (outcome as CaptureOutcome.Retained).media.token.also { ownedTokens += it }
    }
    private fun journal(token: String) = File(context.filesDir, "photo-journal/$token.json")
    private fun derived(token: String) = File(context.filesDir, "captures/$token.jpg")
    private fun original(token: String) = File(context.filesDir, "capture-originals/$token.jpg")
    private fun markInterrupted(token: String) {
        val file = journal(token)
        file.writeText(JSONObject(file.readText()).put("complete", false).toString())
        derived(token).delete()
    }
    @After fun cleanup() {
        ownedUris.forEach { uri ->
            val exists = context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media._ID), null, null, null)?.use { it.moveToFirst() } == true
            if (exists) context.contentResolver.delete(uri, null, null)
        }
        ownedTokens.forEach { token ->
            listOf(journal(token), derived(token), original(token)).forEach { it.delete() }
        }
    }
    @Test fun retainedCopyRemovesKnownPrivateTagsAndPreservesExposureAndRotation() {
        val token = retain()
        assertTrue(original(token).exists())
        assertTrue(repository.retained().any { it.token == token && it.decodable })
        val exif = ExifInterface(derived(token))
        assertEquals(ExifInterface.ORIENTATION_ROTATE_90, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_BODY_SERIAL_NUMBER))
        assertNull(exif.getAttribute(ExifInterface.TAG_ARTIST))
        assertEquals(0.008, exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0), 0.00001)
        assertEquals(100, exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0))
        assertEquals("2026:10:19 12:00:00", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertTrue(repository.privateViewUri(token).authority!!.endsWith(".retained"))
        assertArrayEquals(original(token).inputStream().use(com.precisioncam.core.media.JpegPayload::fingerprint),
            derived(token).inputStream().use(com.precisioncam.core.media.JpegPayload::fingerprint))
        val before = android.graphics.BitmapFactory.decodeFile(original(token).path)
        val after = android.graphics.BitmapFactory.decodeFile(derived(token).path)
        try { assertTrue(before.sameAs(after)) } finally { before.recycle(); after.recycle() }
        val thumbnail = com.precisioncam.app.media.PhotoThumbnail.load(context, repository.privateViewUri(token))
        assertNotNull(thumbnail)
        assertEquals(48, thumbnail!!.width)
        assertEquals(64, thumbnail.height)
        thumbnail.recycle()
    }
    @Test fun interruptedSanitizationCanBeRebuiltFromExactOriginal() {
        val token = retain(); markInterrupted(token)
        PhotoRepository(context).reconcile()
        assertTrue(repository.retained().single { it.token == token }.decodable)
        assertTrue(derived(token).length() > 0)
    }
    @Test fun mirroredSelfieKeepsTheExactPixelsAndSurvivesRecovery() {
        val plain = repository.privateViewUri(retain())
        val outcome = repository.save(fixture(), 90, publish = false, mirrored = true).outcome
        val token = (outcome as CaptureOutcome.Retained).media.token.also { ownedTokens += it }
        fun check() {
            assertEquals(ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface(derived(token)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
            assertArrayEquals(original(token).inputStream().use(com.precisioncam.core.media.JpegPayload::fingerprint),
                derived(token).inputStream().use(com.precisioncam.core.media.JpegPayload::fingerprint))
        }
        check()
        val upright = com.precisioncam.app.media.PhotoThumbnail.load(context, plain)!!
        val mirrored = com.precisioncam.app.media.PhotoThumbnail.load(context, repository.privateViewUri(token))!!
        assertEquals(upright.width, mirrored.width); assertEquals(upright.height, mirrored.height)
        for (x in 0 until upright.width) for (y in 0 until upright.height) assertEquals(upright.getPixel(upright.width - 1 - x, y), mirrored.getPixel(x, y))
        upright.recycle(); mirrored.recycle()
        markInterrupted(token)
        PhotoRepository(context).reconcile()
        check()
    }
    @Test fun truncatedOriginalCannotBeReclassifiedAsComplete() {
        val token = retain(); markInterrupted(token)
        val bytes = original(token).readBytes()
        original(token).writeBytes(bytes.copyOf(bytes.size / 2))
        repository.reconcile()
        assertFalse(repository.retained().single { it.token == token }.decodable)
        assertFalse(derived(token).exists())
        assertFalse(repository.retry(token).outcome is CaptureOutcome.Published)
        assertTrue(original(token).exists())
    }
    @Test fun malformedJpegNeverAcknowledgesPublication() {
        assertTrue(repository.save(byteArrayOf(1, 2, 3), 0).outcome is CaptureOutcome.Failed)
    }
    @Test fun legacyPrivateRetentionThenExplicitGrantPublishes() {
        assumeTrue(Build.VERSION.SDK_INT < 29)
        assumeTrue(context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
        val outcome = repository.save(fixture(), 0).outcome
        assertTrue(outcome is CaptureOutcome.Retained)
        ownedTokens += (outcome as CaptureOutcome.Retained).media.token
        assertTrue(outcome.media.decodable)
        // This is a storage fixture, independent of a camera and of permission UI.
        // URI readback also needs the manifest's bounded implied READ permission;
        // never assume a shell WRITE grant grants other permissions in its group.
        listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE).forEach { permission ->
            val grant = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("pm grant ${context.packageName} $permission")
            ParcelFileDescriptor.AutoCloseInputStream(grant).use { it.readBytes() }
            assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(permission))
            if (permission == Manifest.permission.WRITE_EXTERNAL_STORAGE && context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                assertTrue(repository.retry(outcome.media.token).outcome is CaptureOutcome.Retained)
                assertTrue(original(outcome.media.token).exists())
            }
        }
        val published = repository.retry(outcome.media.token).outcome
        assertTrue("Legacy publication result: ${published::class.simpleName}", published is CaptureOutcome.Published)
        val uri = (published as CaptureOutcome.Published).media.uri.value.toUri().also { ownedUris += it }
        context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.SIZE), null, null, null)!!.use {
            assertTrue(it.moveToFirst()); assertTrue(it.getLong(0) > 0)
        }
        assertFalse(derived(outcome.media.token).exists()); assertFalse(original(outcome.media.token).exists())
    }
    @Test fun pendingRowIsCommittedBeforePublishedAndPrivateCopiesAreRemoved() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val token = retain()
        val outcome = repository.retry(token).outcome
        assertTrue(outcome is CaptureOutcome.Published)
        val uri = (outcome as CaptureOutcome.Published).media.uri.value.toUri().also { ownedUris += it }
        context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media.IS_PENDING, MediaStore.Images.Media.SIZE), null, null, null)!!.use {
            assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)); assertTrue(it.getLong(1) > 0)
        }
        assertFalse(derived(token).exists()); assertFalse(original(token).exists())
    }
    @Test fun restartDiscardsOnlyJournalOwnedPendingRowAndKeepsOriginal() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val token = retain()
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "storage-fixture-$token.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        })!!.also { ownedUris += it }
        journal(token).writeText(JSONObject(journal(token).readText()).put("pending", uri.toString()).toString())
        repository.reconcile()
        context.contentResolver.query(uri, arrayOf(MediaStore.Images.Media._ID), null, null, null)!!.use { assertFalse(it.moveToFirst()) }
        assertTrue(original(token).exists()); assertTrue(repository.retained().any { it.token == token })
    }
}
