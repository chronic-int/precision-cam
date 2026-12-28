package com.precisioncam.core.processing

import java.io.OutputStream

/** One photographed page: a finished JPEG file and its size in pixels. */
class PdfPage(val jpeg: ByteArray, val width: Int, val height: Int, val grey: Boolean = false)

/**
 * Joins photographed pages into one PDF. The pictures go in as they are, so nothing is compressed a second time and only one page
 * needs to be in memory. Every page lies on a sheet of A4, upright or on its side, as large as it fits.
 */
class PdfWriter(private val out: OutputStream) : AutoCloseable {
    private var at = 0L; private val places = ArrayList<Long>(); private var pages = 0; private var closed = false
    init { text("%PDF-1.4\n"); write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), 10)) }
    private fun write(bytes: ByteArray) { out.write(bytes); at += bytes.size }
    private fun text(words: String) = write(words.toByteArray(Charsets.ISO_8859_1))
    private fun mark(id: Int) { while (places.size < id) places += 0L; places[id - 1] = at; text("$id 0 obj\n") }
    fun add(page: PdfPage) { check(!closed); require(page.width > 0 && page.height > 0)
        val upright = page.height >= page.width; val w = if (upright) SHORT else LONG; val h = if (upright) LONG else SHORT; val fit = minOf(w / page.width, h / page.height); val pw = page.width * fit; val ph = page.height * fit
        // 1 is the catalogue and 2 the list of pages; both are written last, when their content is known.
        val id = 3 + pages++ * 3; val content = "q ${n(pw)} 0 0 ${n(ph)} ${n((w - pw) / 2)} ${n((h - ph) / 2)} cm /P Do Q"
        mark(id); text("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${n(w)} ${n(h)}] /Resources << /XObject << /P ${id + 2} 0 R >> >> /Contents ${id + 1} 0 R >>\nendobj\n")
        mark(id + 1); text("<< /Length ${content.length} >>\nstream\n$content\nendstream\nendobj\n")
        mark(id + 2); text("<< /Type /XObject /Subtype /Image /Width ${page.width} /Height ${page.height} /ColorSpace /${if (page.grey) "DeviceGray" else "DeviceRGB"} /BitsPerComponent 8 /Filter /DCTDecode /Length ${page.jpeg.size} >>\nstream\n"); write(page.jpeg); text("\nendstream\nendobj\n") }
    override fun close() { if (closed) return; closed = true; check(pages > 0) { "No page" }
        mark(1); text("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"); mark(2); text("<< /Type /Pages /Count $pages /Kids [${List(pages) { "${3 + it * 3} 0 R" }.joinToString(" ")}] >>\nendobj\n")
        val table = at; text("xref\n0 ${places.size + 1}\n0000000000 65535 f \n"); for (place in places) text("%010d 00000 n \n".format(java.util.Locale.ROOT, place))
        text("trailer\n<< /Size ${places.size + 1} /Root 1 0 R >>\nstartxref\n$table\n%%EOF\n"); out.flush() }
    private fun n(value: Double) = "%.2f".format(java.util.Locale.ROOT, value)
    private companion object { const val SHORT = 595.28; const val LONG = 841.89 }
}
