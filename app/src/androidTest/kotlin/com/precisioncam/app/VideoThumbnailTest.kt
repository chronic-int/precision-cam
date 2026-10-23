package com.precisioncam.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.media.VideoRepository
import com.precisioncam.app.media.VideoThumbnail
import com.precisioncam.core.video.RecordingResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoThumbnailTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun ownPublishedAuthoredClipDecodesBoundedlyWithoutPublicationWorkerOrMain() = runBlocking {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val repository = VideoRepository(context); val output = repository.prepare(false)
        var uri: android.net.Uri? = null
        try {
            InstrumentationRegistry.getInstrumentation().context.assets.open("authored-gray-control.mp4").use { input -> output.file.outputStream().use { input.copyTo(it) } }
            val result = repository.finish(output.token, null).result as RecordingResult.Published
            uri = android.net.Uri.parse(result.media.uri.value)
            val pendingJournal = java.io.File(context.filesDir,"video-journal/${output.token}.json.new")
            pendingJournal.writeText("Authored pending-write sentinel; not a journal to read")
            assertTrue(repository.ownsPublishedThumbnail(uri));assertTrue("Thumbnail ownership must not enter AtomicFile.openRead",pendingJournal.exists())
            val bitmap = VideoThumbnail.load(context, uri)
            assertTrue(pendingJournal.exists());pendingJournal.delete()
            assertNotNull(bitmap); assertTrue(bitmap!!.width in 1..128 && bitmap.height in 1..128); bitmap.recycle()
        } finally { uri?.let { context.contentResolver.delete(it,null,null) }; output.file.delete(); java.io.File(context.filesDir,"video-journal/${output.token}.json").delete();java.io.File(context.filesDir,"video-journal/${output.token}.json.new").delete() }
    }
    @Test fun arbitraryGalleryAndFileLocatorsAreNeverThumbnailSources() = runBlocking {
        for (uri in listOf("file:///private.mp4","content://third.party/video/1","content://media/external/video/media/9223372036854775807","content://media/external/images/media/1"))
            assertNull(VideoThumbnail.load(context, android.net.Uri.parse(uri)))
    }
    @Test fun deletedOwnedPublicationFailsClosedWithoutNativeUriFallback() = runBlocking {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 29)
        val repository=VideoRepository(context);val output=repository.prepare(false)
        var uri:android.net.Uri?=null
        try {
            InstrumentationRegistry.getInstrumentation().context.assets.open("authored-gray-control.mp4").use {input->output.file.outputStream().use {input.copyTo(it)}}
            val result=repository.finish(output.token,null).result as RecordingResult.Published
            uri=android.net.Uri.parse(result.media.uri.value)
            assertEquals(1,context.contentResolver.delete(uri,null,null))
            val deleted=uri;uri=null // no second delete of an already removed row during cleanup
            assertTrue(repository.ownsPublishedThumbnail(deleted))
            val runtime=Runtime.getRuntime()
            assertTrue("Fixture must reach FD opening rather than resource rejection",runtime.maxMemory()-(runtime.totalMemory()-runtime.freeMemory())>=32L*1024*1024)
            kotlinx.coroutines.withTimeout(5_000) {assertNull(VideoThumbnail.load(context,deleted))}
        } finally {uri?.let {context.contentResolver.delete(it,null,null)};output.file.delete();java.io.File(context.filesDir,"video-journal/${output.token}.json").delete()}
    }
}
