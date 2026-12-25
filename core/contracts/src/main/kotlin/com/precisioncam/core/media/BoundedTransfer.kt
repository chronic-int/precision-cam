package com.precisioncam.core.media

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

enum class TransferFailure { LIMIT, LENGTH, INTEGRITY, CANCELLED, DEADLINE }
class TransferAborted(val failure: TransferFailure) : IOException(failure.name)
data class TransferReceipt(val length: Long, val sha256: String) {
    companion object {
        fun of(file: java.io.File): TransferReceipt {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input -> val buffer = ByteArray(BoundedTransfer.BUFFER_BYTES); while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) } }
            return TransferReceipt(file.length(), digest.digest().joinToString("") { "%02x".format(it) })
        }
    }
}

/** One 64KiB buffer regardless of payload size. Caller owns/retains the source until durable acknowledgement. */
object BoundedTransfer {
    const val BUFFER_BYTES = 64 * 1024
    fun copyVerified(input: InputStream, output: OutputStream, expectedLength: Long, expectedSha256: String,
        maximumLength: Long, checkpoint: () -> Unit = {}): TransferReceipt {
        if (expectedLength < 4 || expectedLength > maximumLength || !expectedSha256.matches(Regex("[0-9a-f]{64}")))
            throw TransferAborted(TransferFailure.LIMIT)
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_BYTES)
        var written = 0L
        while (written < expectedLength) {
            checkpoint()
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), expectedLength - written).toInt())
            if (count < 0) throw TransferAborted(TransferFailure.LENGTH)
            if (count == 0) {
                val one = input.read()
                if (one < 0) throw TransferAborted(TransferFailure.LENGTH)
                buffer[0] = one.toByte(); output.write(buffer, 0, 1); digest.update(buffer, 0, 1); written++
            } else { output.write(buffer, 0, count); digest.update(buffer, 0, count); written += count }
        }
        checkpoint()
        if (input.read() != -1) throw TransferAborted(TransferFailure.LENGTH)
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (hash != expectedSha256) throw TransferAborted(TransferFailure.INTEGRITY)
        checkpoint()
        return TransferReceipt(written, hash)
    }
}
