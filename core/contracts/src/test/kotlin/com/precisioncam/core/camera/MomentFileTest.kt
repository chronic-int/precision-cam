package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class MomentFileTest {
    private val moment = MomentFile(270, true, 1, intArrayOf(0, 100, 220), listOf(byteArrayOf(1), byteArrayOf(2, 3), byteArrayOf(4, 5, 6)))
    private fun bytes() = ByteArrayOutputStream().also(moment::write).toByteArray()
    @Test fun whatWasWrittenComesBack() { val back = MomentFile.read(ByteArrayInputStream(bytes())); assertEquals(270, back.turn); assertTrue(back.flipped); assertEquals(1, back.taken); assertArrayEquals(moment.times, back.times); for (i in 0..2) assertArrayEquals(moment.pictures[i], back.pictures[i]) }
    @Test fun aFileThatWasCutOffIsRefused() { val all = bytes(); for (length in 0 until all.size) assertThrows("$length bytes", IOException::class.java) { MomentFile.read(ByteArrayInputStream(all.copyOf(length))) } }
    @Test fun otherFilesAreRefused() { assertThrows(IOException::class.java) { MomentFile.read(ByteArrayInputStream(ByteArray(64) { 0x7f })) }; assertThrows(IOException::class.java) { MomentFile.read(ByteArrayInputStream(bytes().also { it[7] = 45 })) } }
    @Test fun aRoundShowsEveryPictureAndBeginsAgain() { assertEquals(330, moment.length); assertEquals(listOf(0, 0, 1, 2, 2, 0), listOf(0L, 99, 100, 220, 329, 330).map(moment::at)) }
    @Test fun theShapeOfThePhotoIsCutFromTheMiddle() { assertEquals(MomentCut(0, 0, 720, 960), MomentCut.of(720, 960, 0.75f)); assertEquals(MomentCut(0, 120, 720, 720), MomentCut.of(720, 960, 1f)); assertEquals(MomentCut(90, 0, 540, 960), MomentCut.of(720, 960, 9f / 16)); assertEquals(MomentCut(0, 270, 720, 405).copy(y = 277), MomentCut.of(720, 960, 16f / 9)) }
}
