package com.precisioncam.core.processing

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.min

/**
 * Baseline 4:2:0 JPEG written in strips, so a picture never has to exist whole in memory.
 * Every row of blocks is an independent restart interval, which also lets [parallel] encode rows on all cores.
 */
class JpegStripWriter(private val output: OutputStream, private val width: Int, private val height: Int, quality: Int,
    private val parallel: (Int, (Int) -> Unit) -> Unit) {
    private val lumaTable = scaled(LUMA, quality); private val chromaTable = scaled(CHROMA, quality)
    private val lumaDivisors = divisors(lumaTable); private val chromaDivisors = divisors(chromaTable)
    private var written = 0
    init {
        require(width in 1..65_500 && height in 1..65_500 && quality in 1..100)
        header()
    }

    /**
     * YCbCr planes, chroma centred on 128 and either full size or, when [halved], already at half size in both directions.
     * [firstRow] is where the strip starts in the planes. Only the final strip may not be a multiple of 16 rows.
     */
    fun write(y: FloatArray, cb: FloatArray, cr: FloatArray, firstRow: Int, rows: Int, halved: Boolean = false) {
        require(!halved || firstRow % 2 == 0)
        require(rows > 0 && written + rows <= height && (rows % 16 == 0 || written + rows == height))
        val count = (rows + 15) / 16; val first = written / 16; val last = (height + 15) / 16 - 1
        val encoded = arrayOfNulls<ByteArray>(count)
        parallel(count) { index -> encoded[index] = blocks(y, cb, cr, firstRow, rows, index * 16, halved) }
        for (index in 0 until count) {
            output.write(encoded[index]!!)
            if (first + index < last) { output.write(0xff); output.write(0xd0 + ((first + index) and 7)) }
        }
        written += rows
    }
    fun finish() { check(written == height); output.write(0xff); output.write(0xd9); output.flush() }

    private fun blocks(y: FloatArray, cb: FloatArray, cr: FloatArray, firstRow: Int, rows: Int, top: Int, halved: Boolean): ByteArray {
        val offset = firstRow * width; val half = (width + 1) / 2; val halfRows = (rows + 1) / 2
        val bits = Bits(width * 4); val block = FloatArray(64); val scratch = IntArray(64); val previous = IntArray(3)
        for (left in 0 until width step 16) {
            for (part in 0 until 4) {
                val x0 = left + (part and 1) * 8; val y0 = top + (part shr 1) * 8
                for (j in 0 until 8) { val row = offset + min(y0 + j, rows - 1) * width; if (x0 + 8 <= width) for (i in 0 until 8) block[j * 8 + i] = y[row + x0 + i] - 128 else for (i in 0 until 8) block[j * 8 + i] = y[row + min(x0 + i, width - 1)] - 128 }
                previous[0] = encode(block, scratch, lumaDivisors, previous[0], bits, DC_LUMA, AC_LUMA)
            }
            for (plane in 1..2) {
                val data = if (plane == 1) cb else cr
                if (halved) for (j in 0 until 8) { val row = (firstRow / 2 + min(top / 2 + j, halfRows - 1)) * half; for (i in 0 until 8) block[j * 8 + i] = data[row + min(left / 2 + i, half - 1)] - 128 }
                else for (j in 0 until 8) {
                    val a = offset + min(top + j * 2, rows - 1) * width; val b = offset + min(top + j * 2 + 1, rows - 1) * width
                    for (i in 0 until 8) { val x0 = min(left + i * 2, width - 1); val x1 = min(x0 + 1, width - 1); block[j * 8 + i] = (data[a + x0] + data[a + x1] + data[b + x0] + data[b + x1]) / 4 - 128 }
                }
                previous[plane] = encode(block, scratch, chromaDivisors, previous[plane], bits, DC_CHROMA, AC_CHROMA)
            }
        }
        return bits.finish()
    }

    private fun encode(block: FloatArray, scratch: IntArray, divisors: FloatArray, previous: Int, bits: Bits, dc: Codes, ac: Codes): Int {
        for (i in 0 until 8) transform(block, i * 8, 1)
        for (i in 0 until 8) transform(block, i, 8)
        for (k in 0 until 64) { val value = block[ZIGZAG[k]] * divisors[k]; scratch[k] = if (value < 0) (value - 0.5f).toInt() else (value + 0.5f).toInt() }
        val difference = scratch[0] - previous; val size = magnitude(difference)
        bits.put(dc.code[size], dc.length[size]); if (size > 0) bits.put(if (difference < 0) difference + (1 shl size) - 1 else difference, size)
        var run = 0
        for (k in 1 until 64) {
            val value = scratch[k].coerceIn(-1023, 1023)
            if (value == 0) { run++; continue }
            while (run > 15) { bits.put(ac.code[0xf0], ac.length[0xf0]); run -= 16 }
            val length = magnitude(value); val symbol = run shl 4 or length
            bits.put(ac.code[symbol] shl length or (if (value < 0) value + (1 shl length) - 1 else value), ac.length[symbol] + length); run = 0
        }
        if (run > 0) bits.put(ac.code[0], ac.length[0])
        return scratch[0]
    }
    private fun magnitude(value: Int) = 32 - Integer.numberOfLeadingZeros(if (value < 0) -value else value)

    /** Arai-Agui-Nakajima 8-point transform; its scale factors are folded into the divisors. */
    private fun transform(d: FloatArray, at: Int, step: Int) {
        val a0 = d[at] + d[at + 7 * step]; val a7 = d[at] - d[at + 7 * step]
        val a1 = d[at + step] + d[at + 6 * step]; val a6 = d[at + step] - d[at + 6 * step]
        val a2 = d[at + 2 * step] + d[at + 5 * step]; val a5 = d[at + 2 * step] - d[at + 5 * step]
        val a3 = d[at + 3 * step] + d[at + 4 * step]; val a4 = d[at + 3 * step] - d[at + 4 * step]
        val b0 = a0 + a3; val b3 = a0 - a3; val b1 = a1 + a2; val b2 = a1 - a2
        d[at] = b0 + b1; d[at + 4 * step] = b0 - b1
        val z1 = (b2 + b3) * 0.707106781f
        d[at + 2 * step] = b3 + z1; d[at + 6 * step] = b3 - z1
        val c0 = a4 + a5; val c1 = a5 + a6; val c2 = a6 + a7
        val z5 = (c0 - c2) * 0.382683433f; val z2 = 0.541196100f * c0 + z5; val z4 = 1.306562965f * c2 + z5; val z3 = c1 * 0.707106781f
        val z11 = a7 + z3; val z13 = a7 - z3
        d[at + 5 * step] = z13 + z2; d[at + 3 * step] = z13 - z2; d[at + step] = z11 + z4; d[at + 7 * step] = z11 - z4
    }

    private class Bits(capacity: Int) {
        private var data = ByteArray(maxOf(256, capacity)); private var size = 0; private var buffer = 0L; private var count = 0
        fun put(value: Int, length: Int) {
            buffer = buffer shl length or (value.toLong() and ((1L shl length) - 1)); count += length
            if (count >= 32) four()
        }
        /** Four bytes at once. Only a byte of 255 needs a zero after it, and most groups hold none. */
        private fun four() {
            count -= 32; val v = (buffer ushr count).toInt(); if (size + 8 > data.size) data = data.copyOf(data.size * 2); val d = data; val turned = v.inv()
            if ((turned - 0x01010101) and v and 0x80808080.toInt() != 0) { push(v ushr 24); push(v ushr 16 and 255); push(v ushr 8 and 255); push(v and 255) }
            else { d[size] = (v ushr 24).toByte(); d[size + 1] = (v ushr 16).toByte(); d[size + 2] = (v ushr 8).toByte(); d[size + 3] = v.toByte(); size += 4 }
        }
        private fun push(value: Int) {
            if (size + 2 > data.size) data = data.copyOf(data.size * 2)
            data[size++] = value.toByte(); if (value == 255) data[size++] = 0
        }
        fun finish(): ByteArray { while (count >= 8) { count -= 8; push((buffer ushr count).toInt() and 255) }; if (count > 0) put((1 shl (8 - count)) - 1, 8 - count); while (count >= 8) { count -= 8; push((buffer ushr count).toInt() and 255) }; return data.copyOf(size) }
    }
    private class Codes(val counts: IntArray, val symbols: IntArray) {
        val code = IntArray(256); val length = IntArray(256)
        init { var next = 0; var at = 0; for (bits in 1..16) { repeat(counts[bits - 1]) { code[symbols[at]] = next++; length[symbols[at++]] = bits }; next = next shl 1 } }
    }

    private fun header() {
        val h = ByteArrayOutputStream()
        fun word(value: Int) { h.write(value shr 8); h.write(value) }
        fun marker(value: Int, length: Int) { h.write(0xff); h.write(value); word(length) }
        h.write(0xff); h.write(0xd8)
        marker(0xe0, 16); h.write("JFIF".toByteArray(Charsets.US_ASCII)); h.write(0); h.write(1); h.write(1); h.write(0); word(1); word(1); h.write(0); h.write(0)
        for ((id, table) in listOf(0 to lumaTable, 1 to chromaTable)) { marker(0xdb, 67); h.write(id); for (k in 0 until 64) h.write(table[ZIGZAG[k]]) }
        marker(0xc0, 17); h.write(8); word(height); word(width); h.write(3)
        for (component in listOf(intArrayOf(1, 0x22, 0), intArrayOf(2, 0x11, 1), intArrayOf(3, 0x11, 1))) component.forEach(h::write)
        for ((id, codes) in listOf(0x00 to DC_LUMA, 0x10 to AC_LUMA, 0x01 to DC_CHROMA, 0x11 to AC_CHROMA)) {
            marker(0xc4, 19 + codes.symbols.size); h.write(id); codes.counts.forEach(h::write); codes.symbols.forEach(h::write)
        }
        marker(0xdd, 4); word((width + 15) / 16)
        marker(0xda, 12); h.write(3); for (value in intArrayOf(1, 0x00, 2, 0x11, 3, 0x11, 0, 63, 0)) h.write(value)
        output.write(h.toByteArray())
    }

    private companion object {
        val ZIGZAG = intArrayOf(0, 1, 8, 16, 9, 2, 3, 10, 17, 24, 32, 25, 18, 11, 4, 5, 12, 19, 26, 33, 40, 48, 41, 34, 27, 20, 13, 6, 7, 14, 21, 28,
            35, 42, 49, 56, 57, 50, 43, 36, 29, 22, 15, 23, 30, 37, 44, 51, 58, 59, 52, 45, 38, 31, 39, 46, 53, 60, 61, 54, 47, 55, 62, 63)
        val LUMA = intArrayOf(16, 11, 10, 16, 24, 40, 51, 61, 12, 12, 14, 19, 26, 58, 60, 55, 14, 13, 16, 24, 40, 57, 69, 56, 14, 17, 22, 29, 51, 87, 80, 62,
            18, 22, 37, 56, 68, 109, 103, 77, 24, 35, 55, 64, 81, 104, 113, 92, 49, 64, 78, 87, 103, 121, 120, 101, 72, 92, 95, 98, 112, 100, 103, 99)
        val CHROMA = IntArray(64) { 99 }.also { t -> intArrayOf(17, 18, 24, 47).copyInto(t, 0); intArrayOf(18, 21, 26, 66).copyInto(t, 8); intArrayOf(24, 26, 56).copyInto(t, 16); intArrayOf(47, 66).copyInto(t, 24) }
        val SCALE = doubleArrayOf(1.0, 1.387039845, 1.306562965, 1.175875602, 1.0, 0.785694958, 0.541196100, 0.275899379)
        fun scaled(base: IntArray, quality: Int): IntArray { val s = if (quality < 50) 5000 / quality else 200 - quality * 2; return IntArray(64) { ((base[it] * s + 50) / 100).coerceIn(1, 255) } }
        fun divisors(table: IntArray) = FloatArray(64) { k -> val at = ZIGZAG[k]; (1.0 / (table[at] * SCALE[at / 8] * SCALE[at % 8] * 8)).toFloat() }
        val DC_LUMA = Codes(intArrayOf(0, 1, 5, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0), IntArray(12) { it })
        val DC_CHROMA = Codes(intArrayOf(0, 3, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0), IntArray(12) { it })
        fun hex(text: String) = IntArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16) }
        val AC_LUMA = Codes(intArrayOf(0, 2, 1, 3, 3, 2, 4, 3, 5, 5, 4, 4, 0, 0, 1, 0x7d), hex(
            "01020300041105122131410613516107227114328191a1082342b1c11552d1f02433627282090a161718191a25262728292a3435363738393a434445464748494a" +
            "535455565758595a636465666768696a737475767778797a838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae1e2e3e4e5e6e7e8e9eaf1f2f3f4f5f6f7f8f9fa"))
        val AC_CHROMA = Codes(intArrayOf(0, 2, 1, 2, 4, 4, 3, 4, 7, 5, 4, 4, 0, 1, 2, 0x77), hex(
            "000102031104052131061241510761711322328108144291a1b1c109233352f0156272d10a162434e125f11718191a262728292a35363738393a43444546474849" +
            "4a535455565758595a636465666768696a737475767778797a82838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7c8c9cad2d3d4d5d6d7d8d9dae2e3e4e5e6e7e8e9eaf2f3f4f5f6f7f8f9fa"))
    }
}
