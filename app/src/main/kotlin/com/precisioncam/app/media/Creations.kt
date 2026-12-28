package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaFormat
import android.net.Uri
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Process
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withSave
import androidx.core.net.toUri
import com.precisioncam.core.library.Cell
import com.precisioncam.core.library.Collage
import com.precisioncam.core.library.FilmPlan
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.max
import kotlin.math.roundToInt

/** A photo with the place in it that matters most, from 0 to 1. */
data class Chosen(val id: String, val x: Float = 0.5f, val y: Float = 0.5f)

/** Photos on one sheet. The preview and the finished file are drawn by the same lines. */
object CollageMaker {
    class Piece(val picture: Bitmap?, val cell: Cell, val x: Float, val y: Float, val zoom: Float)
    /** [gap] is a part of the sheet's shorter side. */
    fun draw(canvas: Canvas, width: Int, height: Int, pieces: List<Piece>, gap: Float, round: Float, ground: Int) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply { color = ground }); val space = gap * minOf(width, height); val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); val path = android.graphics.Path()
        for (piece in pieces) { val c = piece.cell; val picture = piece.picture
            // Half a gap on each side inside, a whole one along the border.
            fun edge(v: Float, size: Int) = if (v < 0.001f) space else if (v > 0.999f) size - space else v * size
            val place = RectF(edge(c.x, width) + if (c.x < 0.001f) 0f else space / 2, edge(c.y, height) + if (c.y < 0.001f) 0f else space / 2, edge(c.x + c.width, width) - if (c.x + c.width > 0.999f) 0f else space / 2, edge(c.y + c.height, height) - if (c.y + c.height > 0.999f) 0f else space / 2)
            canvas.withSave { if (round > 0) { path.reset(); val r = round * minOf(width, height); path.addRoundRect(place, r, r, android.graphics.Path.Direction.CW); canvas.clipPath(path) } else canvas.clipRect(place)
            if (picture == null) canvas.drawColor(0xFF2C2C2E.toInt()) else { val part = Collage.part(picture.width.toFloat() / picture.height, place.width() / place.height(), piece.x, piece.y, piece.zoom)
                canvas.drawBitmap(picture, Rect((part.x * picture.width).roundToInt(), (part.y * picture.height).roundToInt(), ((part.x + part.width) * picture.width).roundToInt(), ((part.y + part.height) * picture.height).roundToInt()), place, paint) }
            } }
    }
    /** Writes the collage as a new photo. Not on the main thread. */
    fun save(context: Context, photos: List<Pair<Chosen, Float>>, cells: List<Cell>, ratio: Float, gap: Float, round: Float, ground: Int): Uri? {
        val long = 3_000; val width = if (ratio >= 1) long else (long * ratio).roundToInt(); val height = if (ratio >= 1) (long / ratio).roundToInt() else long; val sheet = createBitmap(width, height)
        try { val canvas = Canvas(sheet); canvas.drawColor(ground)
            // One photo in memory at a time.
            for (i in cells.indices) { val (chosen, zoom) = photos[i]; val side = (max(cells[i].width * width, cells[i].height * height) * 2 * zoom).toInt().coerceAtMost(5_000); val picture = PhotoThumbnail.load(context, chosen.id.toUri(), side) ?: throw IOException("Photo unavailable")
                val c = cells[i]; canvas.withSave { clipRect((c.x * width).roundToInt(), (c.y * height).roundToInt(), ((c.x + c.width) * width).roundToInt(), ((c.y + c.height) * height).roundToInt()); draw(canvas, width, height, listOf(Piece(picture, c, chosen.x, chosen.y, zoom)), gap, round, ground) }; picture.recycle() }
            return PhotoImprover(context, PhotoRepository(context)).sheet(sheet, "collage")
        } finally { sheet.recycle() }
    }
}

/** Turns photos into a film with slow movements. It is drawn frame by frame into the phone's own encoder and can be continued after an interruption. */
internal class FilmMaker(private val context: Context) {
    /** A photo as large as the film's picture with room for coming closer. */
    private fun prepare(chosen: Chosen, width: Int, height: Int): Bitmap {
        val photo = PhotoThumbnail.load(context, chosen.id.toUri(), max(width, height) * 2) ?: throw IOException("Photo unavailable"); val out = createBitmap(width, height); val canvas = Canvas(out); val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val own = photo.width.toFloat() / photo.height; val wanted = width.toFloat() / height; val part = Collage.part(own, wanted, chosen.x, chosen.y)
        fun source(c: Cell) = Rect((c.x * photo.width).roundToInt(), (c.y * photo.height).roundToInt(), ((c.x + c.width) * photo.width).roundToInt(), ((c.y + c.height) * photo.height).roundToInt())
        if (part.width * part.height >= KEPT) canvas.drawBitmap(photo, source(part), Rect(0, 0, width, height), paint)
        else { // Too much would be cut off: the whole photo stands before a soft copy of itself.
            var soft = createBitmap(max(2, width / 16), max(2, height / 16)); Canvas(soft).drawBitmap(photo, source(part), Rect(0, 0, soft.width, soft.height), paint)
            for (k in 0 until 2) { val less = soft.scale(max(2, soft.width / 3), max(2, soft.height / 3)); val more = less.scale(less.width * 3, less.height * 3); if (less !== soft) soft.recycle(); if (more !== less) less.recycle(); soft = more }
            canvas.drawBitmap(soft, null, Rect(0, 0, width, height), paint); soft.recycle(); canvas.drawColor(0x66000000)
            val w = if (own > wanted) width else (height * own).roundToInt(); val h = if (own > wanted) (width / own).roundToInt() else height; canvas.drawBitmap(photo, null, Rect((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2), paint) }
        photo.recycle(); return out
    }
    private fun words(title: String, width: Int, height: Int): Bitmap { val out = createBitmap(width, height); val short = minOf(width, height)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = short * 0.085f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); setShadowLayer(short * 0.02f, 0f, 0f, 0x99000000.toInt()) }
        val room = (width * 0.82f).toInt(); @Suppress("DEPRECATION") val layout = StaticLayout(title, paint, room, Layout.Alignment.ALIGN_CENTER, 1.05f, 0f, false)
        Canvas(out).apply { translate((width - room) / 2f, (height - layout.height) / 2f); layout.draw(this) }; return out }

    fun make(photos: List<Chosen>, title: String, file: File, folder: File, progress: (Float) -> Unit, stopped: () -> Boolean) {
        // Photos that were deleted meanwhile are left out.
        val there = photos.filter { runCatching { context.contentResolver.openFileDescriptor(it.id.toUri(), "r")?.use { } != null }.getOrDefault(false) }.take(FilmPlan.MOST); if (there.isEmpty()) throw IOException("No photo left")
        val upright = there.count { val small = PhotoThumbnail.load(context, it.id.toUri(), 64); val tall = small != null && small.height > small.width; small?.recycle(); tall } * 2 >= there.size
        check(folder.isDirectory || folder.mkdirs())
        // Encoders like lying pictures best, so an upright film lies on its side and carries a mark that turns it.
        var last: Exception? = null
        for (long in intArrayOf(1920, 1280)) { val short = long * 9 / 16
            try { EncodedFilm(folder, FilmFormat.mime(context)).use { film -> val recorded = Recorded(long, short, if (upright) 90 else 0, 0, MediaFormat())
                try { draw(there, title, film, recorded, upright, progress, stopped) } catch (_: FrameWriter.Unlike) { film.clear(); draw(there, title, film, recorded, upright, progress, stopped) }
                film.store(context, there.first().id.toUri(), file, recorded.rotation, false, 0) { if (stopped()) throw CancellationException("Finishing cancelled") } }; progress(1f); return
            } catch (error: CancellationException) { throw error } catch (error: Exception) { last = error; File(folder, "index").delete(); File(folder, "pictures").delete(); File(folder, "setup").delete() } }
        throw checkNotNull(last)
    }
    private fun draw(photos: List<Chosen>, title: String, film: EncodedFilm, recorded: Recorded, upright: Boolean, progress: (Float) -> Unit, stopped: () -> Boolean) {
        val plan = FilmPlan(photos.map { it.x to it.y }); val width = if (upright) recorded.height else recorded.width; val height = if (upright) recorded.width else recorded.height; val large = 1.1f
        val reader = Executors.newSingleThreadExecutor { work -> Thread({ Process.setThreadPriority(VideoFinisher.GIVE_WAY); work.run() }, "film-photos") }
        try { FrameWriter(film, recorded, FilmPlan.RATE).use { writer -> VideoGl(writer.surface).use { gl ->
            val pictures = Array(2) { gl.table(smooth = true) }; val held = IntArray(2) { -1 }; val coming = HashMap<Int, Future<Bitmap>>(); val words = gl.table(smooth = true)
            fun ask(index: Int) { if (index in photos.indices && index !in held && index !in coming) coming[index] = reader.submit(Callable { prepare(photos[index], (width * large).toInt(), (height * large).toInt()) }) }
            fun fill(table: Int, picture: Bitmap) { GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, table); GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, picture, 0); picture.recycle() }
            fun texture(index: Int): Int { val at = index % 2; if (held[at] != index) { ask(index); fill(pictures[at], checkNotNull(coming.remove(index)).get()); held[at] = index; ask(index + 1) }; return pictures[at] }
            fill(words, words(title, width / 2, height / 2))
            for (frame in film.count until plan.frames) { if (stopped()) throw CancellationException("Finishing cancelled")
                val now = plan.at(frame); val first = texture(now.index); val second = now.next?.let(::texture) ?: first; val a = now.view; val b = now.nextView ?: a
                gl.draw(VideoShaders.FILM, null, recorded.width, recorded.height, Canvas2D(first, 0, width, height), recorded.width, recorded.height) { picture("other", 1, second); picture("words", 2, words)
                    set("first", a.x, a.y, a.width, a.height); set("second", b.x, b.y, b.width, b.height); set("mixed", now.mix); set("light", now.light); set("title", if (title.isEmpty()) 0f else now.title); set("turned", if (upright) 1f else 0f) }
                gl.present(frame * 1_000_000L / FilmPlan.RATE); writer.drain(false); if (frame % 5 == 0) progress(frame.toFloat() / plan.frames * 0.97f) }
            for (left in coming.values) runCatching { left.get().recycle() }; writer.drain(true)
        } } } finally { reader.shutdownNow() }
    }
    private companion object { /** A photo that would lose more than this is shown whole. */ const val KEPT = 0.6f }
}
