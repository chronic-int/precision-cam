package com.precisioncam.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.media.Moments
import com.precisioncam.core.camera.MomentFile
import com.precisioncam.app.media.*
import com.precisioncam.core.library.Library
import com.precisioncam.core.video.VideoFinish
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The gallery's tools on real files in Android's own media store. */
@RunWith(AndroidJUnit4::class)
class GalleryToolsTest {
    private val context = advancedLabContext(grantCamera = false); private val resolver = context.contentResolver; private val made = mutableListOf<Uri>()
    private fun insert(video: Boolean, name: String, content: ByteArray): Uri { val uri = checkNotNull(resolver.insert(if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/jpeg"); put(MediaStore.MediaColumns.RELATIVE_PATH, "${if (video) "Movies" else "Pictures"}/${BuildConfig.MEDIA_ALBUM}/") }))
        made += uri; checkNotNull(resolver.openOutputStream(uri)).use { it.write(content) }; return uri }
    private fun jpeg(shade: Int, width: Int = 320, height: Int = 240): ByteArray { val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); picture.eraseColor(shade); return java.io.ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, 90, it); picture.recycle() }.toByteArray() }
    private fun photo(shade: Int, tag: String) = insert(false, "PCLAB_20260101_120000_000_${java.util.UUID.randomUUID().toString().replace("-", "")}_$tag.jpg", jpeg(shade))
    private fun film() = insert(true, "PCVID_LAB_${java.util.UUID.randomUUID()}.mp4", InstrumentationRegistry.getInstrumentation().context.assets.open("authored-gray-control.mp4").use { it.readBytes() })
    private fun sum(uri: Uri) = checkNotNull(resolver.openInputStream(uri)).use { MessageDigest.getInstance("SHA-256").digest(it.readBytes()).toList() }
    private fun done() { for (uri in made) runCatching { resolver.delete(uri, null, null) }; MediaNotes.of(context).forget(made) }
    private fun length(uri: Uri): Long { val reader = MediaMetadataRetriever(); try { resolver.openFileDescriptor(uri, "r").use { reader.setDataSource(checkNotNull(it).fileDescriptor) }; return reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() } finally { reader.release() } }

    @Test fun thePrivateAlbumKeepsEveryByteAndGivesItBack() { assumeTrue(Build.VERSION.SDK_INT >= 29); val library = MediaLibrary(context); val album = PrivateAlbum.of(context); val before = album.items().map { it.id }.toSet()
        try { val picture = photo(Color.rgb(30, 120, 60), "night"); val other = photo(Color.rgb(130, 20, 60), "macro"); val film = film(); val sums = listOf(picture, film).map(::sum)
            val items = library.load().filter { it.id.toUri() in made }; assertEquals(3, items.size); val safe = album.bring(items); assertEquals(3, safe.size)
            // One of them could not be taken out of the gallery, so it must not stand in both places.
            val gone = listOf(picture, film).filter { library.delete(it.toString()) }.map { it.toString() }.toSet(); assertEquals(2, gone.size); album.settle(safe, gone)
            val kept = album.items().filter { it.id !in before }; assertEquals(2, kept.size); assertEquals("night", kept.first { !it.video }.tag); assertTrue(library.load().none { it.id in gone }); assertTrue(library.load().any { it.id == other.toString() })
            assertNotNull(PhotoThumbnail.load(context, kept.first { !it.video }.id.toUri())); assertEquals(sums.toSet(), kept.map { sum(it.id.toUri()) }.toSet())
            val back = kept.map { album.release(it) }; made += back; assertEquals(sums.toSet(), back.map(::sum).toSet()); assertEquals(before, album.items().map { it.id }.toSet())
            val again = library.load().filter { it.id.toUri() in back }; assertEquals(items.filter { it.id in gone }.map { it.name }.toSet(), again.map { it.name }.toSet())
        } finally { album.items().filter { it.id !in before }.forEach(album::erase); done() } }

    @Test fun aKeptCopyBringsAlbumsHeartsAndEditsBackByName() { assumeTrue(Build.VERSION.SDK_INT >= 29); val notes = MediaNotes.of(context); val own = notes.albums().map { it.id }.toSet()
        try { val first = photo(Color.rgb(30, 120, 60), "single"); val better = photo(Color.rgb(40, 130, 70), "edited"); notes.pair(better, first); notes.like(listOf(better), true); notes.remember(better, PhotoEdit(blur = 0.5f)); val id = notes.newAlbum("Tofo", listOf(better.toString()))
            val copy = KeptCopy(context).write(); assertFalse("A copy holds no address of this installation", "content://" in copy.toString())
            // The phone forgets everything, as it does when the app is taken away; the files stay under their names.
            notes.removeAlbum(id); notes.forget(listOf(better)); assertTrue(better !in notes.liked()); assertNull(notes.edit(better))
            val told = KeptCopy(context).read(org.json.JSONObject(copy.toString())); assertTrue(told.items >= 1); assertTrue(better in notes.liked()); assertEquals(0.5f, notes.edit(better)!!.blur, 0f); assertEquals(first, notes.pairs()[better]); assertEquals(listOf(better.toString()), notes.albums().first { it.name == "Tofo" }.items)
            assertThrows(Exception::class.java) { KeptCopy(context).read(org.json.JSONObject("{\"a\":1}")) }
        } finally { notes.albums().filter { it.id !in own }.forEach { notes.removeAlbum(it.id) }; done() } }

    @Test fun aVideoIsCutAndSlowedWithoutBeingCompressedAgain() { assumeTrue(Build.VERSION.SDK_INT >= 29); val cutter = VideoCut(context); val source = film(); val parts = mutableListOf<File>()
        try { val whole = length(source); fun made(plan: CutPlan) = File.createTempFile("cut", ".mp4", context.cacheDir).also { parts += it; cutter.write(source, plan, it, {}, { false }) }.toUri()
            val short = length(made(CutPlan(0, whole * 500))); assertTrue("$short of $whole", short in whole * 3 / 10..whole * 8 / 10); val slow = length(made(CutPlan(0, whole * 1_000, 0.5f))); assertTrue("$slow of $whole", slow in whole * 17 / 10..whole * 22 / 10)
            assertThrows(java.util.concurrent.CancellationException::class.java) { cutter.write(source, CutPlan(0, whole * 1_000), File.createTempFile("cut", ".mp4", context.cacheDir).also { parts += it }, {}, { true }) }
            val still = cutter.still(source, whole * 300); made += still; assertNotNull(PhotoThumbnail.load(context, still)); val item = MediaLibrary(context).load().first { it.id == still.toString() }; assertEquals("still", item.tag); assertFalse(item.improved); assertEquals(VideoFinish.CUT, Library.finish("PCVID_LAB_${java.util.UUID.randomUUID()}_CUT.mp4"))
        } finally { parts.forEach { it.delete() }; done() } }

    @Test fun pagesBecomeOnePdfThatAndroidCanOpen() { assumeTrue(Build.VERSION.SDK_INT >= 29); var pdf: Uri? = null
        try { val pages = listOf(photo(Color.rgb(200, 30, 30), "document"), insert(false, "PCLAB_20260101_120000_001_${java.util.UUID.randomUUID().toString().replace("-", "")}_document.jpg", jpeg(Color.rgb(30, 30, 200), 240, 340)))
            val file = PageFile.make(context, pages.map { it.toString() }); pdf = file
            resolver.openFileDescriptor(file, "r").use { opened -> android.graphics.pdf.PdfRenderer(checkNotNull(opened)).use { reader -> assertEquals(2, reader.pageCount)
                for ((at, red) in listOf(0 to true, 1 to false)) reader.openPage(at).use { page -> assertEquals("Upright or on its side like the photo", red, page.width > page.height); val picture = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888); page.render(picture, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); val middle = picture.getPixel(50, 50); assertEquals(red, Color.red(middle) > Color.blue(middle)); picture.recycle() } } }
        } finally { pdf?.let { resolver.delete(it, null, null) }; done() } }

    @Test fun theMomentAroundAPhotoBecomesAPhotoAndAVideoAndGoesWithIt() { assumeTrue(Build.VERSION.SDK_INT >= 29); val moments = Moments(context); val notes = MediaNotes.of(context); val id = java.util.UUID.randomUUID().toString()
        try { val pictures = List(10) { jpeg(Color.rgb(20 * it, 120, 60), 480, 640) }; assertTrue(moments.keep(id, MomentFile(0, false, 6, IntArray(10) { it * 100 }, pictures)))
            val source = photo(Color.rgb(30, 120, 60), "single"); val better = photo(Color.rgb(40, 130, 70), "improved"); notes.moment(source, id); notes.carry(source, better); val moment = checkNotNull(moments.read(checkNotNull(notes.moment(better)))); assertEquals(6, moment.taken)
            // The photo was cut to a square, so what is made from its moment is one too.
            val still = moments.still(moment, 3, 1f); made += still; val picture = checkNotNull(PhotoThumbnail.load(context, still)); assertEquals(picture.width, picture.height)
            val film = moments.film(moment, 0.75f); made += film; val told = length(film); assertTrue("Three rounds of a second: $told", told in 2_600..3_400)
            val item = MediaLibrary(context).load().first { it.id == film.toString() }; assertTrue(item.video)
            notes.forget(listOf(source)); assertTrue("The improved photo still has it", moments.has(id)); notes.forget(listOf(better)); assertFalse(moments.has(id)); assertNull(notes.moment(better))
        } finally { moments.drop(listOf(id)); done() } }

    @Test fun aSharedPhotoIsTakenOverUnchanged() { assumeTrue(Build.VERSION.SDK_INT >= 29)
        try { val from = photo(Color.rgb(20, 90, 200), "macro"); val taken = Arrivals(context).take(from); made += taken; val item = MediaLibrary(context).load().first { it.id == taken.toString() }; assertEquals(Arrivals.TAG, item.tag); assertFalse(item.improved)
            val a = checkNotNull(PhotoThumbnail.load(context, from)); val b = checkNotNull(PhotoThumbnail.load(context, taken)); assertTrue(a.sameAs(b)) } finally { done() } }
}
