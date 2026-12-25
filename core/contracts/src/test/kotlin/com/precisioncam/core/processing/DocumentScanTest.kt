package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.sqrt

class DocumentScanTest {
    private val w = 960; private val h = 1280
    /** A real sheet in front of a pinhole camera: [wide] by [high], tilted, on a wooden table, with a shadow across it. */
    private class Shot(val pixels: IntArray, val corners: List<Pair<Double, Double>>)
    private fun shot(wide: Double, high: Double, tilt: Double, turn: Double, shadow: Double, table: Int = 0x6b5140): Shot {
        val random = Random(3); val focal = 1050.0; val distance = maxOf(1.25 * high, 1.35 * wide); val ct = Math.cos(tilt); val st = Math.sin(tilt); val c = Math.cos(turn); val s = Math.sin(turn)
        // Place on the sheet for a ray through a pixel, and the way back.
        fun sheet(px: Double, py: Double): Pair<Double, Double> { val rx = (px - w / 2) / focal; val ry = (py - h / 2) / focal; val t = distance * ct / (ct - ry * st); val x = rx * t; val y = ry * t * ct + (t - distance) * st; return (c * x + s * y) to (-s * x + c * y) }
        fun pixel(u: Double, v: Double): Pair<Double, Double> { val x = c * u - s * v; val y = s * u + c * v; val z = distance + y * st; return (x / z * focal + w / 2) to (y * ct / z * focal + h / 2) }
        val pixels = IntArray(w * h) { i -> val (u, v) = sheet(i % w + 0.5, i / w + 0.5); val on = abs(u) < wide / 2 && abs(v) < high / 2
            val light = 1 - shadow * (0.5 + 0.5 * Math.tanh((u + v * 0.4) * 9 / wide)); val writing = on && ((v / high + 0.5) * 40).toInt() % 2 == 0 && ((u / wide + 0.5) * 60).toInt() % 3 != 0 && abs(u) < wide * 0.4 && abs(v) < high * 0.42
            var out = 0; for (k in 0..2) { val base = if (writing) 60 else if (on) intArrayOf(222, 214, 196)[k] else (table shr (16 - 8 * k) and 255) + (Math.sin(u * 90 / wide + v * 7 / high) * 9).toInt()
                out = out or ((base * light + random.nextGaussian() * 3).toInt().coerceIn(0, 255) shl (16 - 8 * k)) }; out }
        return Shot(pixels, listOf(-wide / 2 to -high / 2, wide / 2 to -high / 2, wide / 2 to high / 2, -wide / 2 to high / 2).map { pixel(it.first, it.second) })
    }
    private fun reduced(shot: Shot) = object : PixelRows { override val width = w; override val height = h; override fun read(top: Int, rows: Int, into: IntArray) { shot.pixels.copyInto(into, 0, top * w, (top + rows) * w) } }.reduced(DocumentScan.SIDE)
    @Test fun aTiltedSheetIsFoundStraightenedAndLitEvenly() {
        for ((tilt, turn, shadow) in listOf(Triple(0.0, 0.0, 0.0), Triple(0.45, 0.12, 0.35), Triple(-0.35, -0.2, 0.5))) {
            val shot = shot(0.21, 0.297, tilt, turn, shadow); val found = DocumentScan.find(reduced(shot)); assertNotNull("tilt $tilt", found); checkNotNull(found)
            val worst = found.x.indices.maxOf { i -> val (x, y) = shot.corners[i]; Math.hypot(found.x[i] * w - x, found.y[i] * h - y) }; assertTrue("Corners at tilt $tilt miss by $worst", worst < 8)
            val rows = DocumentRows(shot.pixels, w, h, found); assertEquals(1 / sqrt(2.0), rows.width.toDouble() / rows.height, 0.01)
            val page = IntArray(rows.width * rows.height); rows.read(0, rows.height, page); fun at(x: Double, y: Double) = page[(y * rows.height).toInt() * rows.width + (x * rows.width).toInt()]
            // Blank margins everywhere are the same neutral white, and writing stays dark.
            for ((x, y) in listOf(0.04 to 0.04, 0.96 to 0.05, 0.05 to 0.95, 0.95 to 0.96, 0.5 to 0.03)) { val p = at(x, y); val r = p shr 16 and 255; val b = p and 255; assertTrue("Paper $r $b at $x $y, tilt $tilt", r in 205..255 && abs(r - b) < 26) }
            val dark = page.count { (it shr 8 and 255) < 130 }.toDouble() / page.size; assertTrue("Writing $dark", dark in 0.15..0.35)
        }
    }
    @Test fun aPhotoWithoutASheetIsLeftWhole() {
        val random = Random(9); val noise = Reduced(360, 480, IntArray(360 * 480) { val v = 90 + random.nextInt(30); (v shl 16) or (v shl 8) or v }); assertNull(DocumentScan.find(noise))
        val round = Reduced(360, 480, IntArray(360 * 480) { val x = it % 360 - 180; val y = it / 360 - 240; if (x * x + y * y < 130 * 130) 0xe0e0e0 else 0x303030 }); assertNull("A plate is no page", DocumentScan.find(round))
        val rows = DocumentRows(IntArray(200 * 300) { 0x808080 }, 200, 300, null); assertEquals(200 to 300, rows.width to rows.height)
    }
    @Test fun aLandscapeSheetKeepsItsShape() {
        val shot = shot(0.297, 0.21, 0.3, 0.0, 0.2); val found = checkNotNull(DocumentScan.find(reduced(shot))); val rows = DocumentRows(shot.pixels, w, h, found); assertEquals(sqrt(2.0), rows.width.toDouble() / rows.height, 0.02)
    }
}
