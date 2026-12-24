package com.precisioncam.core.media

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

class BoundedTransferTest {
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    @Test fun streamsBeyondTheManagedJpegLimitWithOneBoundedBuffer() {
        val length = 33L * 1024 * 1024 + 7
        var largestRead = 0
        fun source() = object : InputStream() {
            var remaining = length
            override fun read(): Int = if (remaining-- > 0) 7 else -1
            override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
                largestRead = maxOf(largestRead, count)
                if (remaining == 0L) return -1
                val n = minOf(remaining, count.toLong()).toInt(); java.util.Arrays.fill(buffer, offset, offset + n, 7.toByte()); remaining -= n; return n
            }
        }
        val expected = MessageDigest.getInstance("SHA-256")
        source().use { stream -> val buffer = ByteArray(4096); while (true) { val n = stream.read(buffer); if (n < 0) break; expected.update(buffer, 0, n) } }
        val actual = MessageDigest.getInstance("SHA-256")
        val receipt = BoundedTransfer.copyVerified(source(), object : OutputStream() {
            override fun write(value: Int) { actual.update(value.toByte()) }
            override fun write(buffer: ByteArray, offset: Int, count: Int) { actual.update(buffer, offset, count) }
        }, length, expected.digest().joinToString("") { "%02x".format(it) }, Long.MAX_VALUE)
        assertEquals(length, receipt.length)
        assertEquals(64 * 1024, largestRead)
        assertEquals(receipt.sha256, actual.digest().joinToString("") { "%02x".format(it) })
    }
    @Test fun rejectsLengthHashLimitsAndCancellationWithoutACompletionReceipt() {
        val bytes = ByteArray(90000) { it.toByte() }; val digest = hash(bytes)
        fun copy(data: ByteArray = bytes, expected: Long = bytes.size.toLong(), sha: String = digest, max: Long = Long.MAX_VALUE,
            check: () -> Unit = {}) = BoundedTransfer.copyVerified(ByteArrayInputStream(data), ByteArrayOutputStream(), expected, sha, max, check)
        for (expected in listOf(-1L, 0, 3, Long.MAX_VALUE))
            assertThrows(TransferAborted::class.java) { copy(expected = expected, max = 100000) }
        assertEquals(TransferFailure.LENGTH, assertThrows(TransferAborted::class.java) { copy(data = bytes.copyOf(89999)) }.failure)
        assertEquals(TransferFailure.LENGTH, assertThrows(TransferAborted::class.java) { copy(data = bytes.copyOf(90001)) }.failure)
        assertEquals(TransferFailure.INTEGRITY, assertThrows(TransferAborted::class.java) { copy(sha = "ab".repeat(32)) }.failure)
        var calls = 0
        assertEquals(TransferFailure.CANCELLED, assertThrows(TransferAborted::class.java) { copy(check = { if (++calls == 2) throw TransferAborted(TransferFailure.CANCELLED) }) }.failure)
        assertEquals(TransferFailure.DEADLINE, assertThrows(TransferAborted::class.java) { copy(check = { throw TransferAborted(TransferFailure.DEADLINE) }) }.failure)
    }
    @Test fun zeroLengthReadsCannotSpinForeverOrSkipIntegrityChecks() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        val source = object : ByteArrayInputStream(bytes) { override fun read(b: ByteArray, off: Int, len: Int) = 0 }
        val output = ByteArrayOutputStream()
        BoundedTransfer.copyVerified(source, output, 4, hash(bytes), 4)
        assertArrayEquals(bytes, output.toByteArray())
    }
}
