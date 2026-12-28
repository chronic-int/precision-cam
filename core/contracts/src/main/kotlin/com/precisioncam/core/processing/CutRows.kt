package com.precisioncam.core.processing

import com.precisioncam.core.camera.PhotoCut
import kotlin.math.min

/** The part of a picture that its format keeps, read out of the whole one. Nothing is stored twice. */
class CutRows(private val source: PlanarRows, private val cut: PhotoCut) : PlanarRows {
    init { require(cut.left % 2 == 0 && cut.top % 2 == 0 && cut.left >= 0 && cut.top >= 0 && cut.left + cut.width <= source.width && cut.top + cut.height <= source.height) }
    override val width = cut.width; override val height = cut.height
    override fun read(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) =
        part(top, rows, luma, blue, red) { at, count, y, cb, cr -> source.read(at, count, y, cb, cr, parallel) }
    override fun measure(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit) =
        part(top, rows, luma, blue, red) { at, count, y, cb, cr -> source.measure(at, count, y, cb, cr, parallel) }
    private fun part(top: Int, rows: Int, luma: FloatArray, blue: FloatArray, red: FloatArray, fill: (Int, Int, FloatArray, FloatArray, FloatArray) -> Unit) {
        // Only rows are left out: the source writes straight to where they belong.
        if (width == source.width) { fill(cut.top + top, rows, luma, blue, red); return }
        val whole = source.width; val wholeHalf = (whole + 1) / 2; val half = (width + 1) / 2; val deep = min(rows, DEEP)
        val y = FloatArray(whole * deep); val cb = FloatArray(wholeHalf * ((deep + 1) / 2)); val cr = FloatArray(cb.size)
        for (from in 0 until rows step DEEP) { val count = min(DEEP, rows - from); fill(cut.top + top + from, count, y, cb, cr)
            for (row in 0 until count) y.copyInto(luma, (from + row) * width, row * whole + cut.left, row * whole + cut.left + width)
            for (row in 0 until (count + 1) / 2) { val at = row * wholeHalf + cut.left / 2; val to = (from / 2 + row) * half; cb.copyInto(blue, to, at, at + half); cr.copyInto(red, to, at, at + half) } }
    }
    override fun overview(): Overview {
        val all = source.overview(); val across = all.width.toDouble() / source.width; val down = all.height.toDouble() / source.height
        val left = (cut.left * across).toInt().coerceIn(0, all.width - 1); val top = (cut.top * down).toInt().coerceIn(0, all.height - 1)
        val w = Math.round(width * across).toInt().coerceIn(1, all.width - left); val h = Math.round(height * down).toInt().coerceIn(1, all.height - top)
        fun part(of: FloatArray) = FloatArray(w * h) { of[(top + it / w) * all.width + left + it % w] }
        return Overview(w, h, part(all.luma), part(all.blue), part(all.red))
    }
    private companion object { /** Even, because colour rows belong to two rows of light. */ const val DEEP = 64 }
}
