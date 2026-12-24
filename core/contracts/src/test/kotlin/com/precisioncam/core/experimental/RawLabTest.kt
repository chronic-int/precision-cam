package com.precisioncam.core.experimental
import com.precisioncam.core.device.*
import com.precisioncam.core.camera.PhotoDimensions
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test
class RawLabTest {
    private val gen=SessionGeneration("fixture","process",1);private val size=PhotoDimensions(4000,3000)
    private val inventory=RawLabInventory(gen,true,setOf(size),EvidenceOrigin.DEVICE_OBSERVATION)
    @Test fun rawMemoryAndEvidenceAreExactAndOverflowSafe() {
        assertNotNull(RawLabPolicy.admit(inventory,gen,size,64L*1024*1024))
        assertNull(RawLabPolicy.admit(inventory,gen,size,RawLabPolicy.RESERVE))
        assertNull(RawLabPolicy.admit(inventory.copy(origin=EvidenceOrigin.SYNTHETIC),gen,size,Long.MAX_VALUE))
        assertNull(RawLabPolicy.admit(inventory.copy(advertised=false),gen,size,Long.MAX_VALUE))
        assertNull(RawLabPolicy.admit(inventory,gen.copy(cameraId="other"),size,Long.MAX_VALUE))
        val huge=PhotoDimensions(Int.MAX_VALUE,Int.MAX_VALUE)
        assertNull(RawLabPolicy.admit(inventory.copy(sizes=setOf(huge)),gen,huge,Long.MAX_VALUE))
    }
    @Test fun imageAndMetadataNeverPairAcrossTimestampOrGeneration() {
        val plan=RawLabPolicy.admit(inventory,gen,size,Long.MAX_VALUE)!!
        assertTrue(RawLabPolicy.matches(plan,gen,gen,100,gen,100,false))
        assertFalse(RawLabPolicy.matches(plan,gen,gen,100,gen,101,false))
        assertFalse(RawLabPolicy.matches(plan,gen,gen,100,gen.copy(number=2),100,false))
        assertFalse(RawLabPolicy.matches(plan,gen,gen,100,gen,100,true))
        assertTrue(RawLabPolicy.acquiredFits(plan,8000,3000,24000000))
        assertFalse(RawLabPolicy.acquiredFits(plan,Int.MAX_VALUE,3000,Int.MAX_VALUE))
        assertFalse(RawLabPolicy.acquiredFits(plan,8000,3000,10))
        assertFalse(RawLabPolicy.acquiredFits(plan,8000,3000,Int.MAX_VALUE))
    }
    private fun header(order:ByteOrder):ByteArray {
        val b=ByteBuffer.allocate(8+2+5*12+4).order(order)
        b.put(if(order==ByteOrder.LITTLE_ENDIAN) 73.toByte() else 77.toByte());b.put(b.get(0));b.putShort(42);b.putInt(8);b.putShort(5)
        fun entry(tag:Int,type:Int,value:Int) {b.putShort(tag.toShort());b.putShort(type.toShort());b.putInt(1);if(type==3) {b.putShort(value.toShort());b.putShort(0)} else b.putInt(value)}
        entry(256,4,8);entry(257,4,8);entry(262,3,32803);entry(274,3,1)
        b.putShort(50706.toShort());b.putShort(1);b.putInt(4);b.put(byteArrayOf(1,4,0,0));b.putInt(0);return b.array()
    }
    @Test fun boundedHeaderRecognizerIsNotAClaimOfDecodedDngPixels() {
        for(order in listOf(ByteOrder.LITTLE_ENDIAN,ByteOrder.BIG_ENDIAN)) assertEquals(DngHeader(8,8,1),DngHeaderReader.inspect(header(order)))
    }
    @Test fun renamedJpegTruncationAndMaliciousIfdOffsetsAreRejected() {
        assertNull(DngHeaderReader.inspect(byteArrayOf(-1,-40,-1,-39)))
        val valid=header(ByteOrder.LITTLE_ENDIAN)
        assertNull(DngHeaderReader.inspect(valid.copyOf(20)))
        ByteBuffer.wrap(valid).order(ByteOrder.LITTLE_ENDIAN).putInt(4,-1);assertNull(DngHeaderReader.inspect(valid))
        val excessive=header(ByteOrder.LITTLE_ENDIAN);ByteBuffer.wrap(excessive).order(ByteOrder.LITTLE_ENDIAN).putShort(8,65535.toShort());assertNull(DngHeaderReader.inspect(excessive))
    }
}
