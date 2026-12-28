package com.precisioncam.core.release

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** What the site says about the file of a version: enough to know it again when it arrives. */
class ReleaseFile private constructor(val version: ReleaseNumber, val bytes: Long, val sha256: String) {
    /** The name follows from the version, so that the site's answer can never point anywhere else. */
    val name get() = "precision-cam-$version.apk"

    /** Copies [from] to [into] and fails unless it is exactly this file. [progress] gets a value from 0 to 1 and says whether to go on. */
    fun copy(from: InputStream, into: OutputStream, progress: (Float) -> Boolean = { true }) {
        val hash = MessageDigest.getInstance("SHA-256"); val part = ByteArray(32 * 1024); var done = 0L
        while (true) {
            val count = from.read(part); if (count < 0) break
            done += count; if (done > bytes) throw WrongFile("Longer than it should be")
            hash.update(part, 0, count); into.write(part, 0, count)
            if (!progress(done.toFloat() / bytes)) throw Stopped()
        }
        // A connection that breaks off ends like a file that is complete.
        if (done < bytes) throw IOException("Only $done of $bytes bytes arrived")
        if (hash.digest().joinToString("") { "%02x".format(it) } != sha256) throw WrongFile("Not the published file")
    }
    class WrongFile(why: String) : IOException(why)
    class Stopped : IOException("Stopped by the owner")
    companion object {
        /** Far above any version so far, and far below what would fill a phone. */ const val MOST = 120L * 1024 * 1024
        private val HASH = Regex("[0-9a-f]{64}")
        fun of(version: ReleaseNumber, bytes: Long, sha256: String?): ReleaseFile? = if (bytes in 1..MOST && sha256 != null && HASH.matches(sha256)) ReleaseFile(version, bytes, sha256) else null
    }
}
