package com.precisioncam.core.media

import org.junit.Assert.*
import org.junit.Test

class JpegPayloadTest {
    // Structural byte fixtures only, not sensor output or a decodable photograph.
    private fun jpeg(metadata: Int, pixel: Int) = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xe1.toByte(), 0, 3,
        metadata.toByte(), 0xff.toByte(), 0xdb.toByte(), 0, 3, 7, 0xff.toByte(), 0xda.toByte(), 0, 2,
        pixel.toByte(), 0xff.toByte(), 0xd9.toByte())
    @Test fun exifChangesDoNotChangeEncodedPayload() {
        assertArrayEquals(JpegPayload.fingerprint(jpeg(1, 8).inputStream()), JpegPayload.fingerprint(jpeg(2, 8).inputStream()))
    }
    @Test fun changedImageCodingIsDetected() {
        assertFalse(JpegPayload.fingerprint(jpeg(1, 8).inputStream()).contentEquals(JpegPayload.fingerprint(jpeg(1, 9).inputStream())))
    }
    @Test(expected = IllegalStateException::class) fun incompleteHeaderIsRejected() { JpegPayload.fingerprint(byteArrayOf(-1, -40, -1).inputStream()) }
    @Test fun chunkBoundariesDoNotChangeFingerprintOrAcceptTruncatedSegments() {
        val bytes = byteArrayOf(-1, -40, -1, -31, -1, -1) + ByteArray(65533) { 3 } + byteArrayOf(-1, -38, 0, 2, 8, -1, -39)
        val shortReads = object : java.io.ByteArrayInputStream(bytes) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, minOf(len, 7))
        }
        assertArrayEquals(JpegPayload.fingerprint(bytes.inputStream()), JpegPayload.fingerprint(shortReads))
        assertThrows(IllegalStateException::class.java) { JpegPayload.fingerprint(bytes.copyOf(65500).inputStream()) }
    }
}
