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
