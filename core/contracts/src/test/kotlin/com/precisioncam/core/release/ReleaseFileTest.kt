package com.precisioncam.core.release

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest

class ReleaseFileTest {
    private val data = ByteArray(100_000) { (it * 31).toByte() }; private val version = ReleaseNumber(0, 12, 0)
    private fun hash(of: ByteArray) = MessageDigest.getInstance("SHA-256").digest(of).joinToString("") { "%02x".format(it) }
    private val file = checkNotNull(ReleaseFile.of(version, data.size.toLong(), hash(data)))

    @Test fun theRightFileArrivesWhole() {
        val out = ByteArrayOutputStream(); var last = 0f; file.copy(data.inputStream(), out) { assertTrue(it >= last); last = it; true }
        assertArrayEquals(data, out.toByteArray()); assertEquals(1f, last, 0f); assertEquals("precision-cam-0.12.0.apk", file.name)
    }
    @Test fun anythingElseIsRefused() {
        val changed = data.clone().also { it[500] = 0 }
        assertThrows(ReleaseFile.WrongFile::class.java) { file.copy(changed.inputStream(), ByteArrayOutputStream()) }
        assertThrows(ReleaseFile.WrongFile::class.java) { file.copy((data + 1).inputStream(), ByteArrayOutputStream()) }
    }
    @Test fun aBrokenConnectionIsNoWrongFile() {
        val failure = assertThrows(IOException::class.java) { file.copy(data.copyOf(70_000).inputStream(), ByteArrayOutputStream()) }
        assertFalse(failure is ReleaseFile.WrongFile)
    }
    @Test fun theOwnerCanStopIt() { val out = ByteArrayOutputStream(); assertThrows(ReleaseFile.Stopped::class.java) { file.copy(data.inputStream(), out) { it < 0.5f } }; assertTrue(out.size() < data.size) }
    @Test fun anAnswerThatMakesNoSenseGivesNoFile() {
        for ((bytes, sum) in listOf(0L to hash(data), -1L to hash(data), ReleaseFile.MOST + 1 to hash(data), 5L to null, 5L to "abc", 5L to hash(data).uppercase())) assertNull(ReleaseFile.of(version, bytes, sum))
    }
}
