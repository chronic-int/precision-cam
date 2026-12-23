package com.precisioncam.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.media.VideoRepository
import com.precisioncam.core.media.MediaOutput
import com.precisioncam.core.video.RecordingError
import com.precisioncam.core.video.RecordingResult
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoRepositoryTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(repository: VideoRepository): com.precisioncam.app.media.PreparedVideo = repository.prepare(false).also { output ->
        InstrumentationRegistry.getInstrumentation().context.assets.open("authored-gray-control.mp4").use { input -> output.file.outputStream().use { input.copyTo(it) } }
    }
    private fun clean(output: com.precisioncam.app.media.PreparedVideo) {
        output.file.delete(); java.io.File(context.filesDir, "video-journal/${output.token}.json").delete()
    }
    private fun exportFixture(token: String): android.net.Uri {
        val testContext = InstrumentationRegistry.getInstrumentation().context
        val provider = testContext.packageManager.getPackageInfo(testContext.packageName, android.content.pm.PackageManager.GET_PROVIDERS)
            .providers.orEmpty().single { it.name == ExportFixtureProvider::class.java.name }
        return android.net.Uri.Builder().scheme("content").authority(provider.authority).appendPath("document").appendPath("$token.mp4").build()
    }
    @Test fun unsupportedExportCannotAcknowledgeOrConsumeAnyRetainedOriginal() {
        val repository = VideoRepository(context); val output = fixture(repository)
        val expected = output.file.readBytes(); val destination = java.io.File(context.cacheDir, "p24-rejected-export.mp4")
        try {
            repository.finish(output.token, RecordingError.LIFECYCLE_INTERRUPTED)
            val ownPhoto = android.net.Uri.parse("content://${context.packageName}.retained/retained_photos/${output.token}.jpg")
            for (uri in listOf(android.net.Uri.fromFile(destination), repository.privateViewUri(output.token), ownPhoto)) {
                assertTrue(repository.export(output.token, uri).result is RecordingResult.Failed)
                assertTrue(output.file.exists()); assertArrayEquals(expected, output.file.readBytes())
                assertFalse(org.json.JSONObject(java.io.File(context.filesDir, "video-journal/${output.token}.json").readText()).has("published"))
            }
            assertFalse(destination.exists())
        } finally { clean(output); destination.delete() }
    }
    @Test fun aPlayableHeaderCannotAuthorizeLiveWriterReviewPublishOrExport() {
        val repository = VideoRepository(context); val output = fixture(repository)
        val destination = java.io.File(context.cacheDir, "p24-export-control.mp4")
        try {
            assertTrue(repository.inspect(repository.privateViewUri(output.token)).durationMillis > 0)
            assertFalse(repository.retained().single { it.token == output.token }.decodable)
            val before = output.file.readBytes()
            assertTrue(repository.publish(output.token).result is RecordingResult.Failed)
            assertTrue(repository.export(output.token, android.net.Uri.fromFile(destination)).result is RecordingResult.Failed)
            assertFalse(destination.exists()); assertArrayEquals(before, output.file.readBytes())
        } finally { clean(output); destination.delete() }
    }
    @Test fun validInterruptedOriginalCanRecoverWithExactBytesAfterRepositoryRestart() {
        val repository = VideoRepository(context); val output = fixture(repository)
        val expected = output.file.readBytes(); var published: android.net.Uri? = null
        var exported: android.net.Uri? = null
        try {
            val first = repository.finish(output.token, RecordingError.LIFECYCLE_INTERRUPTED)
            assertTrue(first.result is RecordingResult.Failed); assertTrue(output.file.exists())
            val fresh = VideoRepository(context); assertTrue(fresh.retained().single { it.token == output.token }.decodable)
            if (android.os.Build.VERSION.SDK_INT < 29) {
                val fileProbe = java.io.File(context.cacheDir, "p24-file-uri-probe.mp4")
                var stage = "COPY"; var copied = false; var metadataEqual: Boolean? = null
                try {
                    val uri = android.net.Uri.fromFile(fileProbe)
                    context.contentResolver.openOutputStream(uri, "w").use { out -> output.file.inputStream().use { it.copyTo(out!!) } }
                    stage = "READBACK"; copied = context.contentResolver.openInputStream(uri).use { expected.contentEquals(it!!.readBytes()) }
                    stage = "INSPECTION"; metadataEqual = fresh.inspect(uri) == first.measurement
                    stage = "COMPLETE"
                } catch (_: Exception) { /* Observe only the fixed failed stage; no private path or exception text. */ }
                finally { fileProbe.delete() }
                android.util.Log.i("P24Video", org.json.JSONObject().put("test", "legacy_file_uri_probe")
                    .put("probe_stage", stage).put("copied_bytes_equal", copied).put("metadata_equal", metadataEqual ?: org.json.JSONObject.NULL).toString())
            }
            // This test-APK-only document URI is not the app's private-original provider.
            val retry = if (android.os.Build.VERSION.SDK_INT >= 29) fresh.publish(output.token)
                else exportFixture(output.token).let { exported = it; fresh.export(output.token, it) }
            assertTrue(retry.result.toString(), retry.result is RecordingResult.Published)
            val uri = android.net.Uri.parse((retry.result as RecordingResult.Published).media.uri.value)
            if (android.os.Build.VERSION.SDK_INT >= 29) published = uri
            context.contentResolver.openInputStream(uri).use { assertArrayEquals(expected, it!!.readBytes()) }
            assertFalse(output.file.exists()); assertFalse(fresh.retained().any { it.token == output.token })
            if (android.os.Build.VERSION.SDK_INT >= 29) assertNotNull(retry.storageProfile?.durableAcknowledgementNanos)
        } finally { published?.let { context.contentResolver.delete(it, null, null) }; exported?.let { context.contentResolver.delete(it, null, null) }; clean(output) }
    }
    @Test fun largeAuthoredContainerKeepsBothHashesAndOnePrivateInspection() {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val repository = VideoRepository(context); val output = fixture(repository); var row: android.net.Uri? = null
        try {
            // Legal MP4 free-box padding; authored gray frames, not a large sensor capture.
            java.io.DataOutputStream(java.io.FileOutputStream(output.file, true)).use { out ->
                val padding = 16 * 1024 * 1024
                out.writeInt(padding + 8); out.writeBytes("free")
                val chunk = ByteArray(64 * 1024); repeat(padding / chunk.size) { out.write(chunk) }
            }
            val result = repository.finish(output.token, null)
            assertTrue(result.result.toString(), result.result is RecordingResult.Published)
            row = android.net.Uri.parse((result.result as RecordingResult.Published).media.uri.value)
            val profile = result.storageProfile!!
            for (stage in listOf(com.precisioncam.core.video.VideoStorageStage.PRIVATE_INSPECTION,
                com.precisioncam.core.video.VideoStorageStage.SOURCE_HASH, com.precisioncam.core.video.VideoStorageStage.READBACK_HASH,
                com.precisioncam.core.video.VideoStorageStage.DESTINATION_INSPECTION)) assertEquals(1, profile.stages.getValue(stage).calls)
            assertTrue(result.measurement!!.bytes > 16L * 1024 * 1024)
            android.util.Log.i("P24Video", org.json.JSONObject().put("test", "authored_padded_publication").put("bytes", result.measurement.bytes)
                .put("publication_profile", com.precisioncam.app.feedback.VideoDiagnostics.create(com.precisioncam.app.camera.VideoUiState(storageProfile = profile))).toString())
        } finally { row?.let { context.contentResolver.delete(it, null, null) }; clean(output) }
    }
    @Test fun changedPublishedRowCannotConsumeTheExactPrivateOriginal() {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val repository = VideoRepository(context); val output = fixture(repository); var row: android.net.Uri? = null
        val expected = output.file.readBytes()
        try {
            repository.finish(output.token, RecordingError.LIFECYCLE_INTERRUPTED)
            val uri = context.contentResolver.insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, android.content.ContentValues().apply {
                put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, "P24_CHANGED_CONTROL.mp4")
                put(android.provider.MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(android.provider.MediaStore.Video.Media.IS_PENDING, 1)
            })!!; row = uri
            context.contentResolver.openOutputStream(uri).use { it!!.write(byteArrayOf(1, 2, 3, 4)) }
            context.contentResolver.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            val journal = java.io.File(context.filesDir, "video-journal/${output.token}.json")
            journal.writeText(org.json.JSONObject(journal.readText()).put("pending", uri.toString()).toString())
            assertTrue(VideoRepository(context).publish(output.token).result is RecordingResult.Failed)
            assertArrayEquals(expected, output.file.readBytes())
            context.contentResolver.openInputStream(uri).use { assertArrayEquals(byteArrayOf(1, 2, 3, 4), it!!.readBytes()) }
        } finally { row?.let { context.contentResolver.delete(it, null, null) }; clean(output) }
    }
    @Test fun lostCommitResponseIsReacknowledgedWithoutDuplicateOrPrematureDeletion() {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val repository = VideoRepository(context); val output = fixture(repository)
        var row: android.net.Uri? = null
        try {
            repository.finish(output.token, RecordingError.LIFECYCLE_INTERRUPTED)
            val uri = context.contentResolver.insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, android.content.ContentValues().apply {
                put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, "P24_AUTHORED_CONTROL.mp4")
                put(android.provider.MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(android.provider.MediaStore.Video.Media.IS_PENDING, 1)
            })!!; row = uri
            context.contentResolver.openOutputStream(uri).use { out -> output.file.inputStream().use { it.copyTo(out!!) } }
            context.contentResolver.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            // Disposable fixture models a crash after provider commit, before journal acknowledgement.
            val journal = java.io.File(context.filesDir, "video-journal/${output.token}.json")
            journal.writeText(org.json.JSONObject(journal.readText()).put("pending", uri.toString()).toString())
            assertTrue(output.file.exists())
            val retry = VideoRepository(context).publish(output.token)
            assertTrue(retry.result is RecordingResult.Published)
            assertEquals(uri.toString(), (retry.result as RecordingResult.Published).media.uri.value)
            assertFalse(output.file.exists())
        } finally { row?.let { context.contentResolver.delete(it, null, null) }; clean(output) }
    }
    @Test fun interruptedUnfinalizedBytesRemainPrivateAndNeverBecomePublished() {
        val runtime = Runtime.getRuntime()
        android.util.Log.i("P21Video", org.json.JSONObject().put("test", "heap_snapshot")
            .put("max_heap_bytes", runtime.maxMemory()).put("used_heap_bytes", runtime.totalMemory() - runtime.freeMemory()).toString())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = VideoRepository(context); val output = repository.prepare(false)
        try {
            // Explicit invalid container fixture, never presented as camera evidence.
            val bytes = byteArrayOf(0, 1, 2, 3); output.file.writeBytes(bytes)
            val result = repository.finish(output.token, RecordingError.ENCODER_FAILED).result as RecordingResult.Failed
            assertEquals(RecordingError.ENCODER_FAILED, result.error)
            assertFalse((result.output as MediaOutput.Recoverable).media.decodable)
            assertArrayEquals(bytes, output.file.readBytes())
            assertFalse(VideoRepository(context).retained().single { it.token == output.token }.decodable)
            assertTrue(repository.publish(output.token).result is RecordingResult.Failed)
            assertArrayEquals(bytes, output.file.readBytes())
        } finally {
            output.file.delete(); java.io.File(context.filesDir, "video-journal/${output.token}.json").delete()
        }
    }
}
