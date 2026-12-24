package com.precisioncam.core.processing

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Runs one small convolutional network in plain Kotlin, so that finding a person needs no inference library, no
 * network connection and no phone service. The file holds the network's steps in order with their weights.
 */
class SmallNetwork private constructor(val width: Int, val height: Int, private val slots: Int, private val result: Int, private val steps: List<Step>) {
    private class Step(val kind: Int, val from: Int, val other: Int, val to: Int, val height: Int, val width: Int, val depth: Int,
        val stride: Int, val rows: Int, val columns: Int, val weights: FloatArray, val bias: FloatArray)
    private class Tensor(val height: Int, val width: Int, val depth: Int, val data: FloatArray = FloatArray(height * width * depth))

    /** [rgb] is interleaved and runs from 0 to 1. Returns the network's single output plane. */
    fun run(rgb: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }): FloatArray {
        require(rgb.size == width * height * 3)
        val held = arrayOfNulls<Tensor>(slots); held[0] = Tensor(height, width, 3, rgb)
        val last = IntArray(slots) { slot -> steps.indexOfLast { it.from == slot || it.other == slot } }
        steps.forEachIndexed { index, step ->
            val a = checkNotNull(held[step.from])
            held[step.to] = when (step.kind) {
                CONVOLUTION -> convolution(step, a, parallel)
                DEPTHWISE -> depthwise(step, a, parallel)
                ENLARGE -> enlarge(step, a)
                RELU -> each(a) { max(0f, it) }
                SWISH -> each(a) { it * min(6f, max(0f, it + 3)) / 6 }
                LOGISTIC -> each(a) { 1 / (1 + kotlin.math.exp(-it)) }
                ADD -> pair(a, checkNotNull(held[step.other])) { x, y -> x + y }
                MULTIPLY -> pair(a, checkNotNull(held[step.other])) { x, y -> x * y }
                AVERAGE -> average(a)
                RESIZE -> resize(step, a)
                else -> error("Unknown step")
            }
            for (slot in intArrayOf(step.from, step.other)) if (slot >= 0 && last[slot] <= index) held[slot] = null
        }
        return checkNotNull(held[result]).data
    }
    private inline fun each(a: Tensor, change: (Float) -> Float) = Tensor(a.height, a.width, a.depth).also { for (i in a.data.indices) it.data[i] = change(a.data[i]) }
    private inline fun pair(a: Tensor, b: Tensor, join: (Float, Float) -> Float): Tensor {
        val out = Tensor(a.height, a.width, a.depth)
        if (b.data.size == a.data.size) for (i in out.data.indices) out.data[i] = join(a.data[i], b.data[i])
        else for (i in out.data.indices) out.data[i] = join(a.data[i], b.data[i % a.depth])
        return out
    }
    private fun average(a: Tensor) = Tensor(1, 1, a.depth).also { out ->
        for (i in a.data.indices) out.data[i % a.depth] += a.data[i]
        for (c in 0 until a.depth) out.data[c] /= (a.height * a.width).toFloat()
    }
    private fun padding(size: Int, out: Int, stride: Int, kernel: Int) = max(0, (out - 1) * stride + kernel - size) / 2
    private fun convolution(step: Step, a: Tensor, parallel: (Int, (Int, Int) -> Unit) -> Unit): Tensor {
        val out = Tensor(step.height, step.width, step.depth); val input = a.depth; val w = step.weights
        val top = padding(a.height, step.height, step.stride, step.rows); val left = padding(a.width, step.width, step.stride, step.columns)
        parallel(step.height) { start, end -> for (y in start until end) for (x in 0 until step.width) {
            val to = (y * step.width + x) * step.depth
            for (c in 0 until step.depth) { var sum = step.bias[c]; var at = c * step.rows * step.columns * input
                for (j in 0 until step.rows) { val sy = y * step.stride + j - top
                    for (i in 0 until step.columns) { val sx = x * step.stride + i - left
                        if (sy in 0 until a.height && sx in 0 until a.width) { val from = (sy * a.width + sx) * input; for (k in 0 until input) sum += a.data[from + k] * w[at + k] }
                        at += input } }
                out.data[to + c] = sum }
        } }
        return out
    }
    private fun depthwise(step: Step, a: Tensor, parallel: (Int, (Int, Int) -> Unit) -> Unit): Tensor {
        val out = Tensor(step.height, step.width, step.depth); val depth = step.depth
        val top = padding(a.height, step.height, step.stride, step.rows); val left = padding(a.width, step.width, step.stride, step.columns)
        parallel(step.height) { start, end -> for (y in start until end) for (x in 0 until step.width) {
            val to = (y * step.width + x) * depth; for (c in 0 until depth) out.data[to + c] = step.bias[c]
            for (j in 0 until step.rows) { val sy = y * step.stride + j - top; if (sy !in 0 until a.height) continue
                for (i in 0 until step.columns) { val sx = x * step.stride + i - left; if (sx !in 0 until a.width) continue
                    val from = (sy * a.width + sx) * depth; val at = (j * step.columns + i) * depth
                    for (c in 0 until depth) out.data[to + c] += a.data[from + c] * step.weights[at + c] } }
        } }
        return out
    }
    /** Transposed convolution whose stride equals its kernel, so outputs never overlap. */
    private fun enlarge(step: Step, a: Tensor): Tensor {
        val out = Tensor(step.height, step.width, step.depth)
        for (y in 0 until step.height) for (x in 0 until step.width) { val from = (y / step.stride * a.width + x / step.stride) * a.depth
            for (c in 0 until step.depth) { var sum = step.bias[c]; val at = ((c * step.rows + y % step.stride) * step.columns + x % step.stride) * a.depth
                for (k in 0 until a.depth) sum += a.data[from + k] * step.weights[at + k]; out.data[(y * step.width + x) * step.depth + c] = sum } }
        return out
    }
    private fun resize(step: Step, a: Tensor): Tensor {
        val out = Tensor(step.height, step.width, a.depth); val d = a.depth
        for (y in 0 until step.height) { val fy = ((y + HALF) * a.height / step.height - HALF).coerceIn(0f, a.height - 1f); val y0 = fy.toInt(); val y1 = min(a.height - 1, y0 + 1); val ty = fy - y0
            for (x in 0 until step.width) { val fx = ((x + HALF) * a.width / step.width - HALF).coerceIn(0f, a.width - 1f); val x0 = fx.toInt(); val x1 = min(a.width - 1, x0 + 1); val tx = fx - x0
                val p = (y0 * a.width + x0) * d; val q = (y0 * a.width + x1) * d; val r = (y1 * a.width + x0) * d; val s = (y1 * a.width + x1) * d; val to = (y * step.width + x) * d
                for (c in 0 until d) out.data[to + c] = (a.data[p + c] * (1 - tx) + a.data[q + c] * tx) * (1 - ty) + (a.data[r + c] * (1 - tx) + a.data[s + c] * tx) * ty } }
        return out
    }

    companion object {
        private const val CONVOLUTION = 1; private const val DEPTHWISE = 2; private const val ENLARGE = 3; private const val RELU = 4; private const val SWISH = 5
        private const val LOGISTIC = 6; private const val ADD = 7; private const val MULTIPLY = 8; private const val AVERAGE = 9; private const val RESIZE = 10
        private const val HALF = 0.5f
        /** Outline of the people in a picture: MediaPipe's selfie segmenter (Apache License 2.0), converted without changes to its weights. */
        fun person(): SmallNetwork = read(checkNotNull(SmallNetwork::class.java.getResourceAsStream("/person-outline.net")))
        fun read(stream: InputStream): SmallNetwork = DataInputStream(stream.buffered()).use { input ->
            check(input.readInt() == 0x50434e31) { "Not a network" }
            fun number() = input.readUnsignedShort()
            fun floats(count: Int) = ByteArray(count * 2).let { bytes -> input.readFully(bytes); FloatArray(count) { half((bytes[it * 2].toInt() and 255 shl 8) or (bytes[it * 2 + 1].toInt() and 255)) } }
            val height = number(); val width = number(); check(number() == 3); val slots = number(); val count = number(); val result = number()
            val depths = IntArray(slots); depths[0] = 3; val none = FloatArray(0)
            val steps = List(count) {
                val kind = input.readUnsignedByte()
                when (kind) {
                    CONVOLUTION, DEPTHWISE, ENLARGE -> { val from = number(); val to = number(); val h = number(); val w = number(); val d = number(); val stride = number(); val rows = number(); val columns = number()
                        depths[to] = d; Step(kind, from, -1, to, h, w, d, stride, rows, columns, floats(rows * columns * d * if (kind == DEPTHWISE) 1 else depths[from]), floats(d)) }
                    ADD, MULTIPLY -> { val a = number(); val b = number(); val to = number(); depths[to] = depths[a]; Step(kind, a, b, to, 0, 0, 0, 0, 0, 0, none, none) }
                    RESIZE -> { val from = number(); val to = number(); val h = number(); val w = number(); depths[to] = depths[from]; Step(kind, from, -1, to, h, w, 0, 0, 0, 0, none, none) }
                    else -> { val from = number(); val to = number(); depths[to] = depths[from]; Step(kind, from, -1, to, 0, 0, 0, 0, 0, 0, none, none) }
                }
            }
            SmallNetwork(width, height, slots, result, steps)
        }
        /** Half-precision number; Android's own converter needs a newer version than some supported phones have. */
        private fun half(bits: Int): Float {
            val sign = if (bits and 0x8000 != 0) -1f else 1f; val exponent = bits shr 10 and 31; val fraction = bits and 1023
            return sign * if (exponent == 0) fraction / 16_777_216f else Float.fromBits((exponent + 112 shl 23) or (fraction shl 13))
        }
    }
}
