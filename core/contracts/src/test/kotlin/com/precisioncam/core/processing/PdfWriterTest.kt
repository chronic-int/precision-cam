package com.precisioncam.core.processing

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfWriterTest {
    private fun file(vararg pages: PdfPage) = ByteArrayOutputStream().also { out -> PdfWriter(out).use { pdf -> pages.forEach(pdf::add) } }.toByteArray()
    @Test fun everyPlaceInTheTableIsWhereItsPartBegins() {
        val bytes = file(PdfPage(ByteArray(777) { it.toByte() }, 1000, 1400), PdfPage(ByteArray(33) { 10 }, 1600, 900, true)); val text = String(bytes, Charsets.ISO_8859_1)
        val table = text.substringAfterLast("startxref\n").substringBefore("\n").toInt(); assertTrue(text.startsWith("xref\n0 9\n", table))
        val rows = text.substring(table).lines().drop(3).take(8); assertEquals(8, rows.size)
        rows.forEachIndexed { at, row -> assertEquals("Each row takes 20 bytes", 19, row.length); assertTrue("Part ${at + 1}", text.startsWith("${at + 1} 0 obj\n", row.take(10).toInt())) }
        assertTrue("/Count 2 /Kids [3 0 R 6 0 R]" in text); assertTrue("A page keeps its picture untouched", text.contains(String(ByteArray(777) { it.toByte() }, Charsets.ISO_8859_1)))
    }
    @Test fun aWidePageLiesOnItsSideAndFillsTheSheet() {
        val text = String(file(PdfPage(ByteArray(4), 2000, 1000)), Charsets.ISO_8859_1); assertTrue("/MediaBox [0 0 841.89 595.28]" in text); assertTrue("q 841.89 0 0 420.95 0.00 87.17 cm" in text)
    }
    @Test fun aFileWithoutPagesIsRefused() { assertThrows(IllegalStateException::class.java) { file() } }
}
