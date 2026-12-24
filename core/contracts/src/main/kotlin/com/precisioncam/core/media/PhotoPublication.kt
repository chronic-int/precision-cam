package com.precisioncam.core.media

import com.precisioncam.core.camera.AppliedProcessing
import com.precisioncam.core.camera.CaptureOutcome
import com.precisioncam.core.processing.PhotoProfile

enum class PhotoDestination { PENDING_MEDIASTORE, LEGACY_GALLERY, PRIVATE_RETENTION }

object StoragePolicy {
    fun destination(sdk: Int, legacyWriteGranted: Boolean, legacyReadGranted: Boolean = false): PhotoDestination {
        require(sdk >= 23)
        return when {
            sdk >= 29 -> PhotoDestination.PENDING_MEDIASTORE
            legacyWriteGranted && legacyReadGranted -> PhotoDestination.LEGACY_GALLERY
            else -> PhotoDestination.PRIVATE_RETENTION
        }
    }
}

/** Android port must journal ownership, validate bytes/metadata and close before commit. */
interface PhotoPublicationPort {
    fun createPending(): MediaUri
    fun writeAndValidate(uri: MediaUri)
    fun commit(uri: MediaUri)
    fun isPublished(uri: MediaUri): Boolean
    /** Must recheck the row is still owned and pending; never delete a published/unknown row. */
    fun discardIfPending(uri: MediaUri)
}

object PhotoPublication {
    fun publish(original: RecoverableMedia, port: PhotoPublicationPort): CaptureOutcome {
        require(original.kind == MediaKind.PHOTO && original.decodable)
        var uri: MediaUri? = null
        try {
            uri = port.createPending()
            port.writeAndValidate(uri)
            port.commit(uri)
            check(port.isPublished(uri)) { "Publication not confirmed" }
            return CaptureOutcome.Published(PublishedMedia(uri, MediaKind.PHOTO), AppliedProcessing(PhotoProfile.NATURAL))
        } catch (_: Exception) {
            if (uri != null) {
                // A provider can commit then lose its response. Preserve success only when observed.
                val published = runCatching { port.isPublished(uri) }.getOrDefault(false)
                if (published) return CaptureOutcome.Published(PublishedMedia(uri, MediaKind.PHOTO), AppliedProcessing(PhotoProfile.NATURAL))
                runCatching { port.discardIfPending(uri) }
            }
            return CaptureOutcome.Retained(original)
        }
    }
}
