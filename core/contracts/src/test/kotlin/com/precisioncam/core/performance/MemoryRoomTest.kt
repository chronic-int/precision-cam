package com.precisioncam.core.performance

import org.junit.Test
import org.junit.Assert.assertEquals

class MemoryRoomTest {
    private fun mb(n: Long) = n shl 20
    @Test fun aPhoneWithEnoughMemoryGivesTheWholeHeap() = assertEquals(mb(512 - 60), MemoryRoom.of(mb(512), mb(100), mb(40), mb(1800), mb(220)))
    @Test fun aFullPhoneGivesOnlyWhatItHas() = assertEquals(mb(40 + 130), MemoryRoom.of(mb(512), mb(100), mb(40), mb(350), mb(220)))
    @Test fun oneOrdinaryPhotoIsAlwaysPossible() {
        assertEquals(mb(10) + MemoryRoom.LEAST, MemoryRoom.of(mb(512), mb(100), mb(10), mb(150), mb(220)))
        assertEquals(mb(30), MemoryRoom.of(mb(256), mb(256), mb(30), mb(150), mb(220)))
    }
}
