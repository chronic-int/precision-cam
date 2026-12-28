package com.precisioncam.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaFormat
import android.net.Uri
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.StatFs
import androidx.core.net.toUri
import com.precisioncam.core.camera.MomentCut
import com.precisioncam.core.camera.MomentFile
import com.precisioncam.core.video.RecordingResult
import com.precisioncam.core.video.VideoAdmissionPolicy
import com.precisioncam.core.video.VideoFinish
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * The seconds around photos: small pictures of the viewfinder, each a JPEG, together in one private file per press of the button.
 * [MediaNotes] knows which photos belong to it. Nothing here may run on the main thread.
 */
class Moments(private val context: Context) {
    private val folder = File(context.filesDir, "moments")
    private fun file(id: String) = File(folder, id)
    fun has(id: String) = file(id).isFile
    /** Writes it whole or not at all. The oldest ones go when there are too many. */
    fun keep(id: String, moment: MomentFile): Boolean {
        check(folder.isDirectory || folder.mkdirs()); if (StatFs(folder.path).availableBytes < ROOM) return false
        val part = File(folder, "$id.part"); try { part.outputStream().buffered().use(moment::write); check(part.renameTo(file(id))) } finally { part.delete() }
        val all = folder.listFiles().orEmpty().sortedByDescending { it.lastModified() }; all.drop(MOST).forEach { it.delete() }; return true
    }
    fun read(id: String): MomentFile? = runCatching { file(id).inputStream().buffered().use(MomentFile::read) }.getOrNull()
    fun drop(ids: Collection<String>) = ids.forEach { file(it).delete() }

    /** One picture as the photo stands: upright, and mirrored only when the photo is. */
    fun picture(moment: MomentFile, at: Int): Bitmap? { val bytes = moment.pictures[at]; val plain = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (moment.turn == 0 && !moment.flipped) return plain
        return Bitmap.createBitmap(plain, 0, 0, plain.width, plain.height, Matrix().apply { if (moment.flipped) postScale(-1f, 1f); postRotate(moment.turn.toFloat()) }, true).also { if (it !== plain) plain.recycle() } }
    /** The same with the shape of its photo, which may have been cut. */
    private fun shaped(moment: MomentFile, at: Int, ratio: Float): Bitmap? { val whole = picture(moment, at) ?: return null; val part = MomentCut.of(whole.width, whole.height, ratio)
        return if (part.width == whole.width && part.height == whole.height) whole else Bitmap.createBitmap(whole, part.x, part.y, part.width, part.height).also { if (it !== whole) whole.recycle() } }
    /** One picture of the moment as a photo of its own. It is as small as the viewfinder was. */
    fun still(moment: MomentFile, at: Int, ratio: Float): Uri { val picture = shaped(moment, at, ratio) ?: throw IOException("No picture")
        try { return PhotoImprover(context, PhotoRepository(context)).sheet(picture, "still") } finally { picture.recycle() } }
    /** The moment as a video that every app can show. It runs a few times, because once is over before anybody has looked. */
    fun film(moment: MomentFile, ratio: Float): Uri {
        val repository = VideoRepository(context); check(repository.availableBytes() > ROOM / 4 + VideoAdmissionPolicy.DISK_RESERVE) { "Not enough room" }
        val made = repository.prepareFinished(null, VideoFinish.FILM); val work = File(context.cacheDir, "moment-${UUID.randomUUID()}"); var published: Uri? = null
        try { check(work.mkdirs()); draw(moment, ratio, work, made.file)
            published = (repository.publishFinished(made.token).result as? RecordingResult.Published)?.media?.uri?.value?.toUri() ?: throw IOException("Not published"); return published
        } finally { work.deleteRecursively(); if (published == null) runCatching { repository.discardFinished(made.token) } }
    }
    private fun draw(moment: MomentFile, ratio: Float, work: File, file: File) {
        // Encoders like lying pictures best, so an upright film lies on its side and carries a mark that turns it.
        val upright = ratio < 1; val long = LONG; val short = (long * (if (upright) ratio else 1 / ratio) / 16 + 0.5f).toInt() * 16; val recorded = Recorded(long, short, if (upright) 90 else 0, 0, MediaFormat())
        EncodedFilm(work).use { film ->
            fun all() = FrameWriter(film, recorded, RATE).use { writer -> VideoGl(writer.surface).use { gl -> val table = gl.table(smooth = true); val clear = gl.table(smooth = true)
                fun fill(into: Int, picture: Bitmap) { GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, into); GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, picture, 0); picture.recycle() }
                fill(clear, androidx.core.graphics.createBitmap(2, 2)); val each = moment.length * 1_000L
                repeat(TIMES) { round -> for (i in moment.pictures.indices) { fill(table, shaped(moment, i, ratio) ?: continue)
                    gl.draw(VideoShaders.FILM, null, long, short, Canvas2D(table, 0, long, short), long, short) { picture("other", 1, table); picture("words", 2, clear)
                        set("first", 0f, 0f, 1f, 1f); set("second", 0f, 0f, 1f, 1f); set("mixed", 0f); set("light", 1f); set("title", 0f); set("turned", if (upright) 1f else 0f) }
                    gl.present(round * each + moment.times[i] * 1_000L); writer.drain(false) } }
                writer.drain(true) } }
            try { all() } catch (_: FrameWriter.Unlike) { film.clear(); all() }
            film.store(context, Uri.EMPTY, file, recorded.rotation, false, 0) {}
        }
    }
    companion object {
        /** So many photos keep their moment; for older ones it goes. */ const val MOST = 200
        private const val ROOM = 400L * 1024 * 1024; private const val LONG = 960; private const val RATE = 12; private const val TIMES = 3
    }
}
