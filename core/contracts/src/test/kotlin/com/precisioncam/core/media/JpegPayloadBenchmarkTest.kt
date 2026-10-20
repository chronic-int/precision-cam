package com.precisioncam.core.media

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** Synthetic structural JPEG microbenchmark only. No image quality or physical camera claim.
 * No speed threshold: XML system-out records paired observations without making CI timing flaky. */
class JpegPayloadBenchmarkTest {
    private fun previous(bytes: ByteArray): ByteArray {
        val input = bytes.inputStream().buffered()
        val digest = MessageDigest.getInstance("SHA-256")
        fun byte() = input.read().also { check(it >= 0) }
        fun add(value: Int) { digest.update(value.toByte()) }
        check(byte() == 255 && byte() == 216); add(255); add(216)
        while (true) {
            check(byte() == 255); var marker = byte(); while (marker == 255) marker = byte()
            val high = byte(); val low = byte(); val length = (high shl 8) + low
            val include = marker !in 224..239 && marker != 254
            if (include) { add(255); add(marker); add(high); add(low) }
            repeat(length - 2) { val value = byte(); if (include) add(value) }
            if (marker == 218) { val buffer = ByteArray(16384); while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }; return digest.digest() }
        }
    }
    @Test fun streamingMatchesPreviousAlgorithmAndRecordsPairedHeaderCosts() {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(-1, -40))
        repeat(16) { out.write(byteArrayOf(-1, -31, -1, -1)); out.write(ByteArray(65533) { 7 }) }
        out.write(byteArrayOf(-1, -37, 0, 3, 9, -1, -38, 0, 2)); out.write(ByteArray(128 * 1024) { 5 }); out.write(byteArrayOf(-1, -39))
        val bytes = out.toByteArray()
        repeat(3) { assertArrayEquals(previous(bytes), JpegPayload.fingerprint(bytes.inputStream())) }
        val before = mutableListOf<Long>(); val after = mutableListOf<Long>()
        repeat(10) {
            val started = System.nanoTime(); val expected = previous(bytes); before += System.nanoTime() - started
            val next = System.nanoTime(); val actual = JpegPayload.fingerprint(bytes.inputStream()); after += System.nanoTime() - next
            assertArrayEquals(expected, actual)
        }
        println("JPEG_HEADER_BENCHMARK {\"fixture_bytes\":${bytes.size},\"pairs\":10,\"previous_ns\":$before,\"streaming_ns\":$after,\"synthetic\":true}")
    }
}
