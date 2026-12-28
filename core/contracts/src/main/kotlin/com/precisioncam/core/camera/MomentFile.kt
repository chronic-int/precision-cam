package com.precisioncam.core.camera

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/** Small pictures from shortly before a photo until shortly after it. [times] are milliseconds from the first one; [taken] is the one that stands nearest to the photo. */
class MomentFile(/** Clockwise, until it stands as the photo does; mirrored back before that when [flipped]. */ val turn: Int, val flipped: Boolean, val taken: Int, val times: IntArray, val pictures: List<ByteArray>) {
    init { require(turn in setOf(0, 90, 180, 270) && pictures.size in 1..MOST && times.size == pictures.size && taken in pictures.indices && (1 until times.size).all { times[it] > times[it - 1] }) }
    /** One round, with the last picture shown as long as the others are. */
    val length: Int get() = times.last() - times[0] + if (times.size > 1) (times.last() - times[0]) / (times.size - 1) else 100
    /** The picture that is shown [millis] after the beginning of a round. */
    fun at(millis: Long): Int { val now = (millis % length).toInt() + times[0]; return times.indexOfLast { it <= now }.coerceAtLeast(0) }
    fun write(to: OutputStream) { val out = DataOutputStream(to); out.writeInt(MARK); out.writeInt(turn); out.writeBoolean(flipped); out.writeInt(taken); out.writeInt(pictures.size)
        for (i in pictures.indices) { out.writeInt(times[i]); out.writeInt(pictures[i].size); out.write(pictures[i]) }; out.flush() }
    companion object {
        const val MOST = 60; private const val MARK = 0x4d4f4d31; private const val LARGEST = 4 shl 20
        /** Refuses anything that is cut off or was not written by [write]. */
        fun read(from: InputStream): MomentFile { val data = DataInputStream(from); if (data.readInt() != MARK) throw IOException("Not a moment"); val turn = data.readInt(); val flipped = data.readBoolean(); val taken = data.readInt(); val count = data.readInt()
            if (count !in 1..MOST) throw IOException("Not a moment"); val times = IntArray(count); val pictures = List(count) { times[it] = data.readInt(); val size = data.readInt(); if (size !in 1..LARGEST) throw IOException("Not a moment"); ByteArray(size).also(data::readFully) }
            return try { MomentFile(turn, flipped, taken, times, pictures) } catch (error: IllegalArgumentException) { throw IOException(error) } }
    }
}

/** The middle of a picture with another shape. */
data class MomentCut(val x: Int, val y: Int, val width: Int, val height: Int) {
    companion object { fun of(width: Int, height: Int, ratio: Float): MomentCut { val own = width.toFloat() / height; if (own / ratio in 0.99f..1.01f) return MomentCut(0, 0, width, height)
        val w = if (own > ratio) (height * ratio).roundToInt().coerceIn(1, width) else width; val h = if (own > ratio) height else (width / ratio).roundToInt().coerceIn(1, height); return MomentCut((width - w) / 2, (height - h) / 2, w, h) } }
}
