package com.precisioncam.core.media

data class MediaUri(val value: String) {
    init { require(value.startsWith("content://") && value.length > "content://".length) }
}
enum class MediaKind { PHOTO, VIDEO }
enum class RetentionLocation { APP_PRIVATE_DURABLE, APP_CACHE, PENDING_MEDIASTORE }

/** Publication is asserted only after write/close/validation and successful provider publication. */
data class PublishedMedia(val uri: MediaUri, val kind: MediaKind)

/** An opaque repository token, never a private filesystem path or a promise of gallery visibility. */
data class RecoverableMedia(val token: String, val kind: MediaKind, val location: RetentionLocation, val decodable: Boolean) {
    init { require(token.isNotBlank() && !token.contains('/') && !token.contains('\\')) }
    val atRiskOnUninstall: Boolean get() = location != RetentionLocation.PENDING_MEDIASTORE
    val atRiskOnCacheEviction: Boolean get() = location == RetentionLocation.APP_CACHE
}
sealed interface MediaOutput {
    data object None : MediaOutput
    data class Published(val media: PublishedMedia) : MediaOutput
    data class Recoverable(val media: RecoverableMedia) : MediaOutput
}
data class PrivateMediaInventory(val retained: List<RecoverableMedia> = emptyList()) {
    val unexportedPrivateMediaCount: Int get() = retained.count { it.location != RetentionLocation.PENDING_MEDIASTORE }
}
