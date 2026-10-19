package com.precisioncam.core.media

import com.precisioncam.core.camera.*
import com.precisioncam.core.processing.PhotoProfile
import com.precisioncam.core.video.*
import org.junit.Assert.*
import org.junit.Test

class MediaOutcomeTest {
    @Test fun `API 23 to 28 private retained output explicitly reports uninstall risk`() {
        val retained = RecoverableMedia("retained-1", MediaKind.PHOTO, RetentionLocation.APP_PRIVATE_DURABLE, true)
        assertTrue(retained.atRiskOnUninstall)
        assertFalse(retained.atRiskOnCacheEviction)
        assertEquals(1, PrivateMediaInventory(listOf(retained)).unexportedPrivateMediaCount)
    }
    @Test fun `cache retention carries an additional eviction risk`() {
        assertTrue(RecoverableMedia("cached-1", MediaKind.PHOTO, RetentionLocation.APP_CACHE, false).atRiskOnCacheEviction)
    }
    @Test fun `interrupted recording can preserve published output without hiding cause`() {
        val media = PublishedMedia(MediaUri("content://media/videos/1"), MediaKind.VIDEO)
        val result = RecordingResult.Failed(RecordingError.THERMAL_CRITICAL, MediaOutput.Published(media))
        assertEquals(RecordingError.THERMAL_CRITICAL, result.error)
        assertTrue(result.output is MediaOutput.Published)
    }
    @Test fun `recoverable partial video remains distinct from published media`() {
        val partial = RecoverableMedia("video-partial", MediaKind.VIDEO, RetentionLocation.APP_PRIVATE_DURABLE, false)
        val result = RecordingResult.Failed(RecordingError.STORAGE_FULL, MediaOutput.Recoverable(partial))
        assertTrue(result.output is MediaOutput.Recoverable)
        assertFalse(partial.decodable)
    }
    @Test fun `failed recording can truthfully have no retained output`() {
        assertEquals(MediaOutput.None, RecordingResult.Failed(RecordingError.ENCODER_FAILED).output)
    }
    @Test(expected = IllegalArgumentException::class)
    fun `private filesystem path is never a published media URI`() { MediaUri("file:///private/capture.jpg") }
    @Test(expected = IllegalArgumentException::class)
    fun `private repository tokens cannot contain paths`() { RecoverableMedia("private/capture.jpg", MediaKind.PHOTO, RetentionLocation.APP_PRIVATE_DURABLE, true) }
    @Test(expected = IllegalArgumentException::class)
    fun `photo media cannot become a successful video result`() {
        RecordingResult.Published(PublishedMedia(MediaUri("content://media/images/1"), MediaKind.PHOTO), false)
    }
    @Test(expected = IllegalArgumentException::class)
    fun `a video result cannot retain a photo by mistake`() {
        RecordingResult.Failed(RecordingError.STORAGE_FULL, MediaOutput.Recoverable(RecoverableMedia("p", MediaKind.PHOTO, RetentionLocation.APP_CACHE, true)))
    }
    @Test(expected = IllegalArgumentException::class)
    fun `Natural cannot claim an applied neural recipe`() { AppliedProcessing(PhotoProfile.NATURAL, "fake-model", 1) }
    @Test(expected = IllegalArgumentException::class)
    fun `advanced applied processing must identify its actual recipe`() { AppliedProcessing(PhotoProfile.MAXIMUM_QUALITY) }
}
