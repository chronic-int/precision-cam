package com.precisioncam.core.media

import com.precisioncam.core.camera.CaptureOutcome
import org.junit.Assert.*
import org.junit.Test

class PhotoPublicationTest {
    private val original = RecoverableMedia("test-original", MediaKind.PHOTO, RetentionLocation.APP_PRIVATE_DURABLE, true)
    private class Port(private val fail: String? = null, private val queryFails: Boolean = false) : PhotoPublicationPort {
        val calls = mutableListOf<String>()
        var published = false
        private fun step(name: String) { calls += name; if (fail == name) error("injected failure") }
        override fun createPending(): MediaUri { step("insert"); return MediaUri("content://media/images/1") }
        override fun writeAndValidate(uri: MediaUri) = step("write-close-validate")
        override fun commit(uri: MediaUri) { step("commit"); published = true; if (fail == "response-lost") error("response lost") }
        override fun isPublished(uri: MediaUri): Boolean { calls += "query"; if (queryFails) error("query unavailable"); return published }
        override fun discardIfPending(uri: MediaUri) { if (!published) calls += "delete-pending" }
    }
    @Test fun `API 29 and later never need legacy storage permission`() {
        for (sdk in listOf(29, 30, 37)) assertEquals(PhotoDestination.PENDING_MEDIASTORE, StoragePolicy.destination(sdk, false))
    }
    @Test fun `legacy denial retains privately and grant selects gallery`() {
        for (sdk in listOf(23, 28)) {
            assertEquals(PhotoDestination.PRIVATE_RETENTION, StoragePolicy.destination(sdk, false))
            assertEquals(PhotoDestination.LEGACY_GALLERY, StoragePolicy.destination(sdk, true, true))
        }
    }
    @Test fun `partial legacy grants retain privately`() {
        for (sdk in listOf(23, 26, 28)) {
            assertEquals(PhotoDestination.PRIVATE_RETENTION, StoragePolicy.destination(sdk, true, false))
            assertEquals(PhotoDestination.PRIVATE_RETENTION, StoragePolicy.destination(sdk, false, true))
        }
    }
    @Test fun `omitted legacy read permission is never assumed`() {
        assertEquals(PhotoDestination.PRIVATE_RETENTION, StoragePolicy.destination(28, true))
    }
    @Test fun `publication follows write close validation commit and confirmation`() {
        val port = Port()
        assertTrue(PhotoPublication.publish(original, port) is CaptureOutcome.Published)
        assertEquals(listOf("insert", "write-close-validate", "commit", "query"), port.calls)
    }
    @Test fun `insert write and commit failures never lose a durable original`() {
        for (failure in listOf("insert", "write-close-validate", "commit")) {
            val port = Port(failure)
            assertEquals(CaptureOutcome.Retained(original), PhotoPublication.publish(original, port))
            assertFalse(port.published)
        }
    }
    @Test fun `a lost commit response can still be confirmed without duplicating or deleting media`() {
        val port = Port("response-lost")
        assertTrue(PhotoPublication.publish(original, port) is CaptureOutcome.Published)
        assertFalse("delete-pending" in port.calls)
    }
    @Test fun `an uncertain provider result retains privately and never deletes published bytes`() {
        val port = Port(queryFails = true)
        assertEquals(CaptureOutcome.Retained(original), PhotoPublication.publish(original, port))
        assertTrue(port.published)
        assertFalse("delete-pending" in port.calls)
    }
    @Test(expected = IllegalArgumentException::class) fun `invalid original cannot enter publication`() {
        PhotoPublication.publish(original.copy(decodable = false), Port())
    }
}
