package com.precisioncam.core.processing

import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Runs one small convolutional network in plain Kotlin, so that finding a person needs no inference library, no
 * network connection and no phone service. The file holds the network's steps in order with their weights.
 */
class SmallNetwork private constructor(val width: Int, val height: Int, private val slots: Int, private val results: IntArray, private val steps: List<Step>) {
    /** [weights] of a convolution run through rows, columns, what goes in and, fastest, what comes out. */
    private class Step(val kind: Int, val from: Int, val other: Int, val to: Int, val height: Int, val width: Int, val depth: Int,
        val stride: Int, val rows: Int, val columns: Int, val weights: FloatArray, val bias: FloatArray)
    private class Tensor(val height: Int, val width: Int, val depth: Int, val data: FloatArray = FloatArray(height * width * depth))

    /** [rgb] is interleaved and runs from 0 to 1. Returns the network's single output plane. */
    fun run(rgb: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }): FloatArray = runAll(rgb, parallel).single()
    /** The same for a network with several outputs, and with whatever scale of colours it was made for. */
    fun runAll(rgb: FloatArray, parallel: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }): List<FloatArray> {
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
                LARGEST -> pool(step, a, true)
                MEAN -> pool(step, a, false)
                PAD -> pad(step, a)
                GATE -> each(a) { min(6f, max(0f, it + 3)) / 6 }
                else -> error("Unknown step")
            }
            for (slot in intArrayOf(step.from, step.other)) if (slot >= 0 && last[slot] <= index && slot !in results) held[slot] = null
        }
        return results.map { checkNotNull(held[it]).data }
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
    /** Adds up one input after the other instead of one output after the other: that is what a phone's processor does four at a time, and most inputs are zero. */
    private fun convolution(step: Step, a: Tensor, parallel: (Int, (Int, Int) -> Unit) -> Unit): Tensor {
        val out = Tensor(step.height, step.width, step.depth); val input = a.depth; val depth = step.depth
        val top = padding(a.height, step.height, step.stride, step.rows); val left = padding(a.width, step.width, step.stride, step.columns)
        parallel(step.height) { start, end -> val sum = FloatArray(depth)
            for (y in start until end) for (x in 0 until step.width) {
                System.arraycopy(step.bias, 0, sum, 0, depth)
                for (j in 0 until step.rows) { val sy = y * step.stride + j - top; if (sy !in 0 until a.height) continue
                    for (i in 0 until step.columns) { val sx = x * step.stride + i - left; if (sx !in 0 until a.width) continue
                        gather(a.data, (sy * a.width + sx) * input, input, step.weights, (j * step.columns + i) * input * depth, sum, depth) } }
                System.arraycopy(sum, 0, out.data, (y * step.width + x) * depth, depth)
            } }
        return out
    }
    private fun gather(data: FloatArray, from: Int, count: Int, weights: FloatArray, start: Int, sum: FloatArray, depth: Int) {
        for (k in 0 until count) { val value = data[from + k]; if (value != 0f) add(value, weights, start + k * depth, sum, depth) }
    }
    private fun add(value: Float, weights: FloatArray, at: Int, sum: FloatArray, depth: Int) { for (c in 0 until depth) sum[c] += value * weights[at + c] }
    private fun pool(step: Step, a: Tensor, largest: Boolean): Tensor {
        val out = Tensor(step.height, step.width, a.depth); val d = a.depth; val top = padding(a.height, step.height, step.stride, step.rows); val left = padding(a.width, step.width, step.stride, step.columns)
        for (y in 0 until step.height) for (x in 0 until step.width) { val to = (y * step.width + x) * d; if (largest) out.data.fill(Float.NEGATIVE_INFINITY, to, to + d)
            for (j in 0 until step.rows) { val sy = y * step.stride + j - top; if (sy !in 0 until a.height) continue
                for (i in 0 until step.columns) { val sx = x * step.stride + i - left; if (sx !in 0 until a.width) continue; val from = (sy * a.width + sx) * d
                    if (largest) for (c in 0 until d) { if (a.data[from + c] > out.data[to + c]) out.data[to + c] = a.data[from + c] } else for (c in 0 until d) out.data[to + c] += a.data[from + c] / (step.rows * step.columns) } } }
        return out
    }
    /** Zeros around it, and as further planes. [Step.rows] and [Step.columns] say where the old one starts. */
    private fun pad(step: Step, a: Tensor) = Tensor(step.height, step.width, step.depth).also { out ->
        for (y in 0 until a.height) for (x in 0 until a.width) System.arraycopy(a.data, (y * a.width + x) * a.depth, out.data, ((y + step.rows) * out.width + x + step.columns) * out.depth, a.depth) }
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
        private const val LARGEST = 11; private const val PAD = 12; private const val MEAN = 13; private const val GATE = 14
        private const val HALF = 0.5f
        /** Outline of the people in a picture: MediaPipe's selfie segmenter (Apache License 2.0), converted without changes to its weights. */
        fun person(): SmallNetwork = named("person-outline")
        /** Where faces are and how they are turned: MediaPipe's BlazeFace, full range (Apache License 2.0). Colours run from -1 to 1. */
        fun facePlace(): SmallNetwork = named("face-place")
        /** Turns an upright face into 128 numbers that are alike for the same person: dlib's network (public domain). */
        fun faceLook(): SmallNetwork = named("face-look")
        /** What a picture shows, as one of 1000 things: MobileNetV3 small (Apache License 2.0). Colours run from -1 to 1. */
        fun scenery(): SmallNetwork = named("scenery")
        private fun named(name: String) = read(checkNotNull(SmallNetwork::class.java.getResourceAsStream("/$name.net")))
        fun read(stream: InputStream): SmallNetwork = DataInputStream(stream.buffered(65_536)).use { input ->
            val packed = when (input.readInt()) { 0x50434e31 -> false; 0x50434e32 -> true; else -> error("Not a network") }
            fun number() = input.readUnsignedShort()
            fun halves(count: Int) = ByteArray(count * 2).let { bytes -> input.readFully(bytes); FloatArray(count) { half((bytes[it * 2].toInt() and 255 shl 8) or (bytes[it * 2 + 1].toInt() and 255)) } }
            fun floats(count: Int) = FloatArray(count) { input.readFloat() }
            /** Whole numbers of 8 or 4 bits with one scale for each output, either in turn or for a run of weights. */
            fun small(count: Int, depth: Int, each: Boolean, bits: Int): FloatArray { val scale = floats(depth); val run = count / depth
                val bytes = ByteArray(if (bits == 8) count else (count + 1) / 2); input.readFully(bytes)
                return FloatArray(count) { i -> (if (bits == 8) bytes[i].toInt() else (bytes[i shr 1].toInt() shr (if (i and 1 == 0) 4 else 0) and 15) - 8) * scale[if (each) i % depth else i / run] } }
            /** From one output after the other to all outputs beside each other. */
            fun beside(weights: FloatArray, depth: Int): FloatArray { val run = weights.size / depth; return FloatArray(weights.size) { weights[it % depth * run + it / depth] } }
            val height = number(); val width = number(); if (!packed) check(number() == 3); val slots = number(); val count = number(); val results = if (packed) IntArray(number()) { number() } else intArrayOf(number())
            val depths = IntArray(slots); depths[0] = 3; val none = FloatArray(0)
            val steps = List(count) {
                val kind = input.readUnsignedByte(); val from = number()
                when (kind) {
                    CONVOLUTION, DEPTHWISE, ENLARGE -> { val to = number(); val h = number(); val w = number(); val d = number(); val stride = number(); val rows = number(); val columns = number(); val each = kind == DEPTHWISE
                        depths[to] = d; val size = rows * columns * d * if (each) 1 else depths[from]; val bits = if (packed) input.readUnsignedByte() else 0
                        val weights = if (bits == 0) halves(size) else small(size, d, each, bits); val bias = if (packed) floats(d) else halves(d)
                        Step(kind, from, -1, to, h, w, d, stride, rows, columns, if (kind == CONVOLUTION) beside(weights, d) else weights, bias) }
                    // The first format wrote the second input before the output.
                    ADD, MULTIPLY -> { val first = number(); val second = number(); val to = if (packed) first else second; val b = if (packed) second else first; depths[to] = depths[from]; Step(kind, from, b, to, 0, 0, 0, 0, 0, 0, none, none) }
                    RESIZE -> { val to = number(); val h = number(); val w = number(); depths[to] = depths[from]; Step(kind, from, -1, to, h, w, 0, 0, 0, 0, none, none) }
                    LARGEST, MEAN -> { val to = number(); val h = number(); val w = number(); val size = number(); val stride = number(); depths[to] = depths[from]; Step(kind, from, -1, to, h, w, 0, stride, size, size, none, none) }
                    PAD -> { val to = number(); val h = number(); val w = number(); val d = number(); val top = number(); val left = number(); depths[to] = d; Step(kind, from, -1, to, h, w, d, 0, top, left, none, none) }
                    else -> { val to = number(); depths[to] = depths[from]; Step(kind, from, -1, to, 0, 0, 0, 0, 0, 0, none, none) }
                }
            }
            SmallNetwork(width, height, slots, results, steps)
        }
        /** Half-precision number; Android's own converter needs a newer version than some supported phones have. */
        private fun half(bits: Int): Float {
            val sign = if (bits and 0x8000 != 0) -1f else 1f; val exponent = bits shr 10 and 31; val fraction = bits and 1023
            return sign * if (exponent == 0) fraction / 16_777_216f else Float.fromBits((exponent + 112 shl 23) or (fraction shl 13))
        }
    }
}
