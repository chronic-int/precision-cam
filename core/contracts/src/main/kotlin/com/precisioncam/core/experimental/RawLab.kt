package com.precisioncam.core.experimental
import com.precisioncam.core.device.*
import com.precisioncam.core.camera.PhotoDimensions
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class RawLabInventory(val generation:SessionGeneration,val advertised:Boolean,val sizes:Set<PhotoDimensions>,val origin:EvidenceOrigin=EvidenceOrigin.SYNTHETIC)
data class RawLabPlan(val generation:SessionGeneration,val size:PhotoDimensions,val budgetBytes:Long)
object RawLabPolicy {
    const val RESERVE=8L*1024*1024
    const val MAX_BYTES=64L*1024*1024
    fun admit(inventory:RawLabInventory,current:SessionGeneration,size:PhotoDimensions,headroom:Long):RawLabPlan? {
        val budget=minOf(headroom,MAX_BYTES)
        if(inventory.generation!=current || inventory.origin!=EvidenceOrigin.DEVICE_OBSERVATION || !inventory.advertised || size !in inventory.sizes || budget<=RESERVE) return null
        if(size.pixels>12_900_000L || size.pixels>(budget-RESERVE)/4) return null // two16-bit reader slots; no overflow multiplication
        return RawLabPlan(current,size,budget)
    }
    fun acquiredFits(plan:RawLabPlan,rowStride:Int,height:Int,remaining:Int):Boolean {
        if(rowStride<=0 || height!=plan.size.height || rowStride.toLong()<plan.size.width.toLong()*2 || remaining<=0) return false
        val minimum=rowStride.toLong()*(height-1)+plan.size.width.toLong()*2
        return minimum<=remaining && remaining.toLong()<=(plan.budgetBytes-RESERVE)/2 && rowStride.toLong()<=(plan.budgetBytes-RESERVE)/2/height
    }
    fun matches(plan:RawLabPlan,current:SessionGeneration,imageGeneration:SessionGeneration,imageTime:Long,resultGeneration:SessionGeneration,resultTime:Long?,cancelled:Boolean):Boolean =
        !cancelled && current==plan.generation && imageGeneration==current && resultGeneration==current && imageTime>0 && resultTime==imageTime
}

/** Bounded TIFF/DNG header recognition only, NOT a raw-pixel decode or photographic qualification. */
data class DngHeader(val width:Int,val height:Int,val orientation:Int)
object DngHeaderReader {
    fun inspect(prefix:ByteArray):DngHeader? = runCatching {
        require(prefix.size in 8..65536)
        val order=when { prefix[0]==73.toByte() && prefix[1]==73.toByte()->ByteOrder.LITTLE_ENDIAN
            prefix[0]==77.toByte() && prefix[1]==77.toByte()->ByteOrder.BIG_ENDIAN;else->error("TIFF_HEADER") }
        val b=ByteBuffer.wrap(prefix).order(order)
        fun short(at:Int)=b.getShort(at).toInt() and 65535
        fun uint(at:Int)=b.getInt(at).toLong() and 0xffffffffL
        require(short(2)==42)
        val offset=uint(4);require(offset in 8..(prefix.size-2).toLong())
        val count=short(offset.toInt());require(count in 1..64 && offset+2+count*12L+4<=prefix.size)
        var width:Int?=null;var height:Int?=null;var orientation=1;var raw=false;var version=false
        repeat(count) { index ->
            val at=offset.toInt()+2+index*12;val tag=short(at);val type=short(at+2);val n=uint(at+4)
            fun scalar():Int { require(n==1L);val value=when(type) {3->short(at+8).toLong();4->uint(at+8);else->error("TIFF_TYPE")};require(value<=Int.MAX_VALUE);return value.toInt() }
            when(tag) {
                256->width=scalar();257->height=scalar();274->orientation=scalar()
                262->raw=scalar()==32803
                50706->{require(type==1 && n==4L);version=prefix[at+8]==1.toByte()}
            }
        }
        val w=requireNotNull(width);val h=requireNotNull(height)
        require(raw && version && orientation in 1..8 && w>0 && h>0)
        DngHeader(w,h,orientation)
    }.getOrNull()
}
