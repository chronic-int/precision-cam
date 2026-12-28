package com.precisioncam.core.processing

import com.precisioncam.core.camera.PhotoCut
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import org.junit.Assert.*
import org.junit.Test

class CutRowsTest {
    private val once: (Int, (Int, Int) -> Unit) -> Unit = { count, block -> block(0, count) }
    private fun frame(width: Int, height: Int) = YuvFrame.allocate(width, height).also { f -> for (i in f.y.indices) f.y[i] = (i % width / 2 + i / width).toByte(); for (i in f.u.indices) { f.u[i] = (i * 7).toByte(); f.v[i] = (i * 3).toByte() } }

    @Test fun aCutPictureHoldsThePixelsOfItsPlace() {
        val whole = frame(400, 300)
        for (cut in listOf(PhotoCut(50, 0, 300, 300), PhotoCut(0, 38, 400, 224), PhotoCut(12, 8, 200, 150))) {
            val part = CutRows(whole, cut); val expected = whole.part(cut.left, cut.top, cut.width, cut.height)
            fun planes(of: PlanarRows, top: Int, rows: Int) = Triple(FloatArray(of.width * rows), FloatArray((of.width + 1) / 2 * ((rows + 1) / 2)), FloatArray((of.width + 1) / 2 * ((rows + 1) / 2))).also { of.read(top, rows, it.first, it.second, it.third, once) }
            for ((top, rows) in listOf(0 to cut.height, 16 to 100, cut.height - 32 to 32)) { val a = planes(part, top, rows); val b = planes(expected, top, rows)
                assertArrayEquals(b.first, a.first, 0f); assertArrayEquals(b.second, a.second, 0f); assertArrayEquals(b.third, a.third, 0f) }
            val small = part.overview(); assertEquals(cut.width.toDouble() / cut.height, small.width.toDouble() / small.height, 0.05)
        }
    }
    @Test fun aPictureOutsideTheWholeIsRefused() { assertThrows(IllegalArgumentException::class.java) { CutRows(frame(64, 64), PhotoCut(32, 0, 64, 64)) } }
    @Test fun aCopyLooksLikeItsSource() {
        val source = object : PixelRows { override val width = 333; override val height = 257
            fun at(x: Int, y: Int) = (255 shl 24) or ((x * 200 / width) shl 16) or ((y * 200 / height) shl 8) or 90
            override fun read(top: Int, rows: Int, into: IntArray) { for (y in 0 until rows) for (x in 0 until width) into[y * width + x] = at(x, top + y) } }
        val file = ByteArrayOutputStream().also { out -> PhotoEnhancer(2, 65_536).use { it.copy(source, out, 97) } }.toByteArray(); val seen = ImageIO.read(ByteArrayInputStream(file))
        assertEquals(333 to 257, seen.width to seen.height)
        for (y in 0 until 257 step 16) for (x in 0 until 333 step 16) for (shift in listOf(16, 8, 0)) assertTrue(kotlin.math.abs((seen.getRGB(x, y) shr shift and 255) - (source.at(x, y) shr shift and 255)) < 6)
    }
}
