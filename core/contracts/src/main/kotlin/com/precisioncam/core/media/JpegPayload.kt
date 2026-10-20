package com.precisioncam.core.media

import java.io.InputStream
import java.security.MessageDigest

/** Internal integrity check. Excludes APP/COM metadata; includes coding tables, dimensions and encoded scans.
 * The digest identifies image content and must never be exported as diagnostics.
 */
object JpegPayload {
    fun fingerprint(source: InputStream): ByteArray {
        val input = source.buffered()
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        fun byte(): Int = input.read().also { check(it >= 0) { "Incomplete JPEG" } }
        fun add(value: Int) { digest.update(value.toByte()) }
        check(byte() == 0xff && byte() == 0xd8)
        add(0xff); add(0xd8)
        while (true) {
            check(byte() == 0xff)
            var marker = byte()
            while (marker == 0xff) marker = byte()
            check(marker !in setOf(0, 0xd8, 0xd9) && marker !in 0xd0..0xd7)
            val high = byte(); val low = byte()
            val length = (high shl 8) + low
            check(length >= 2)
            val include = marker !in 0xe0..0xef && marker != 0xfe
            if (include) { add(0xff); add(marker); add(high); add(low) }
            var remaining = length - 2
            while (remaining > 0) {
                val count = input.read(buffer, 0, minOf(remaining, buffer.size))
                check(count > 0) { "Incomplete JPEG segment" }
                if (include) digest.update(buffer, 0, count)
                remaining -= count
            }
            if (marker == 0xda) {
                while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
                return digest.digest()
            }
        }
    }
}
