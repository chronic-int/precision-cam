package com.precisioncam.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.text.format.DateUtils
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.camera.CameraUiState
import com.precisioncam.app.media.Chosen
import com.precisioncam.app.media.LibraryReader
import com.precisioncam.app.media.MediaLibrary
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.app.ui.GalleryActions
import com.precisioncam.app.ui.MediaGallery
import com.precisioncam.app.ui.ideaName
import com.precisioncam.app.ui.ObsidianTheme
import com.precisioncam.core.library.Album
import com.precisioncam.core.library.Library
import com.precisioncam.core.library.Ideas
import com.precisioncam.core.library.LibraryItem
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** The real gallery over photos and a video that are made here and really stand in Android's own media store. No camera is involved. */
@RunWith(AndroidJUnit4::class)
class GalleryUiTest {
    private val instrument = InstrumentationRegistry.getInstrumentation(); private val context = advancedLabContext(grantCamera = false); private val made = mutableListOf<Uri>()
    /** A sun over hills: something to compare, which one flat colour is not. */
    private fun scenery(on: Bitmap) { val canvas = Canvas(on); val paint = Paint(Paint.ANTI_ALIAS_FLAG); val w = on.width.toFloat(); val h = on.height.toFloat()
        paint.shader = LinearGradient(0f, 0f, 0f, h * 0.6f, Color.rgb(70, 95, 150), Color.rgb(190, 140, 240), Shader.TileMode.CLAMP); canvas.drawRect(0f, 0f, w, h, paint); paint.shader = null
        paint.color = Color.rgb(235, 215, 255); canvas.drawCircle(w * 0.3f, h * 0.35f, w * 0.08f, paint); paint.color = Color.rgb(140, 70, 125); canvas.drawOval(-w * 0.2f, h * 0.55f, w * 0.8f, h * 1.6f, paint); paint.color = Color.rgb(100, 50, 85); canvas.drawOval(w * 0.3f, h * 0.65f, w * 1.3f, h * 1.6f, paint) }
    private fun photo(tag: String?, daysAgo: Int, shade: Int, paint: (Bitmap) -> Unit = { it.eraseColor(shade) }): Uri {
        val taken = System.currentTimeMillis() - daysAgo * 86_400_000L; val file = File.createTempFile("own", ".jpg", context.cacheDir)
        try {
            val picture = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888); paint(picture); file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }; picture.recycle()
            ExifInterface(file).apply { setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(taken))); setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+00:00"); saveAttributes() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date(taken)); val token = java.util.UUID.randomUUID().toString().replace("-", "")
            return insert(false, "PCLAB_${stamp}_$token${if (tag == null) "" else "_$tag"}.jpg", taken) { file.inputStream() }
        } finally { file.delete() }
    }
    private fun insert(video: Boolean, name: String, taken: Long, content: () -> java.io.InputStream): Uri {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/jpeg"); put(MediaStore.MediaColumns.RELATIVE_PATH, "${if (video) "Movies" else "Pictures"}/${BuildConfig.MEDIA_ALBUM}/")
            put(MediaStore.MediaColumns.DATE_TAKEN, taken); put(MediaStore.MediaColumns.IS_PENDING, 1) }
        val uri = checkNotNull(context.contentResolver.insert(if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)); made += uri
        checkNotNull(context.contentResolver.openOutputStream(uri)).use { out -> content().use { it.copyTo(out) } }
        context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null); return uri
    }
    /** Counts what the test asked of the screen. The harness keeps the number, which leads back to the line. */ private var asked = 0
    private fun next() { asked++; instrument.sendStatus(2, Bundle().apply { putString("p24_step", "gallery:$asked") }) }
    private fun find(what: String, press: Int = AccessibilityNodeInfo.ACTION_CLICK, match: (String) -> Boolean): AccessibilityNodeInfo { next()
        val end = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < end) {
            for (node in instrument.uiAutomation.liveNodes()) { if (!node.isVisibleToUser || listOf(node.contentDescription, node.text).none { it != null && match(it.toString()) }) continue
                var holder: AccessibilityNodeInfo? = node; repeat(4) { holder?.let { if (it.isEnabled && it.actionList.any { action -> action.id == press }) return it; holder = it.parent } } }
            Thread.sleep(80)
        }
        throw AssertionError("Not on the screen: $what")
    }
    /** A slow phone may draw the element anew between finding and touching it. Then Android says that nothing was touched, and it is looked for again. */
    private fun touch(what: String, action: Int = AccessibilityNodeInfo.ACTION_CLICK, match: (String) -> Boolean) { val end = SystemClock.elapsedRealtime() + 12_000
        while (!find(what, action, match).performAction(action)) { if (SystemClock.elapsedRealtime() > end) throw AssertionError("Could not be touched: $what"); Thread.sleep(80) } }
    private fun press(label: String) { touch(label) { it == label }; UiSettle.briefly() }
    private fun press(label: Int) = press(context.getString(label))
    private fun shown(what: String, match: (String) -> Boolean) { next(); val end = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < end) { if (instrument.uiAutomation.liveNodes().any { node -> node.isVisibleToUser && listOf(node.contentDescription, node.text).any { it != null && match(it.toString()) } }) return; Thread.sleep(80) }
        throw AssertionError("Not on the screen: $what") }
    private fun shown(label: String) = shown(label) { it == label }
    private fun write(words: String) { next(); val end = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < end) { val field = instrument.uiAutomation.liveNodes().firstOrNull { it.isEditable && it.isVisibleToUser }
            if (field != null && field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, words) })) { UiSettle.briefly(); return }; Thread.sleep(80) }
        throw AssertionError("Nothing to write in") }
    private fun until(what: String, millis: Long = 12_000, done: () -> Boolean) { next(); val end = SystemClock.elapsedRealtime() + millis; while (!done()) { if (SystemClock.elapsedRealtime() > end) throw AssertionError("Not yet: $what"); Thread.sleep(80) } }
    private fun many(plural: Int, count: Int) = context.resources.getQuantityString(plural, count, count)

    @Test fun albumsFillThemselvesAndEveryPhotoCanBeFoundChosenAndDeleted() {
        assumeTrue(Build.VERSION.SDK_INT >= 29); val library = MediaLibrary(context); val notes = MediaNotes.of(context)
        try {
            val plain = photo("single", 1, Color.rgb(40, 90, 140)); val better = photo("improved", 1, Color.rgb(60, 130, 190)); val night = photo("night", 45, Color.rgb(50, 40, 90)); val old = photo("portrait", 400, Color.rgb(150, 90, 60)); notes.pair(better, plain)
            val film = insert(true, "PCVID_LAB_${java.util.UUID.randomUUID()}_STEADY.mp4", System.currentTimeMillis()) { instrument.context.assets.open("authored-gray-control.mp4") }
            val items = library.load(); val own = made.map { uri -> checkNotNull(items.firstOrNull { it.id == uri.toString() }) { "Not in the library" } }
            assertEquals(listOf("single", "improved", "night", "portrait", null), own.map { it.tag }); assertTrue(own.last().video && own.last().improved && own.last().lengthMillis > 0)
            for (item in own) assertEquals(1, Album.entries.count { it.main && it.holds(item) })
            assertEquals("Photos stand at the day they were taken", listOf(1L, 1L, 45L, 400L), own.take(4).map { (System.currentTimeMillis() - it.millis + 43_200_000L) / 86_400_000L })
            val front = Library.front(items); assertFalse(front.any { it.id == plain.toString() }); assertTrue(front.any { it.id == better.toString() }); val shared = AtomicInteger(); val closed = AtomicInteger()

            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity -> activity.setContent { ObsidianTheme { MediaGallery(CameraUiState(), false, GalleryActions({}, {}, { 1 }, {}, { shared.addAndGet(it.size) }, {}, { _, _ -> })) { closed.incrementAndGet() } } } }
                shown(many(R.plurals.library_count, front.size)); EmulatedUiEvidence.capture("gallery-library")

                press(R.string.library_collections)
                val improved = items.count(Album.IMPROVED_PHOTOS::holds); press("${context.getString(R.string.album_improved_photos)}, ${many(R.plurals.library_count, improved)}")
                shown(many(R.plurals.library_count, improved)); press(R.string.library_back)
                val normal = items.count(Album.PLAIN_PHOTOS::holds); shown("${context.getString(R.string.album_plain_photos)}, ${many(R.plurals.library_count, normal)}"); EmulatedUiEvidence.capture("gallery-collections")

                press(R.string.library_title); press(R.string.library_years)
                val year = Library.years(front).last(); val yearName = SimpleDateFormat("yyyy", Locale.ROOT).format(Date(year.millis)); touch("a year") { it.startsWith("$yearName, ") }
                shown("months of the year") { yearName in it && it.endsWith(many(R.plurals.library_count, Library.months(front).last().items.size)) }
                // A month leads to its own photos, however many newer ones there are.
                press(R.string.library_all); press(R.string.library_months); val month = Library.months(front).first { period -> period.items.any { it.id == night.toString() } }
                val monthName = DateUtils.formatDateTime(context, month.millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_SHOW_YEAR); touch("a month") { it.startsWith("$monthName, ", true) }

                // Holding a finger on one starts choosing; the next ones need only a tap.
                // A tall screen also shows the night photos that other tests took today, so this one is known by its day and time.
                val night2 = "${context.getString(R.string.gallery_tag_night)}, ${DateUtils.formatDateTime(context, own[2].millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)}"
                touch("a night photo", AccessibilityNodeInfo.ACTION_LONG_CLICK) { it == night2 }
                shown(many(R.plurals.library_selected, 1)); EmulatedUiEvidence.capture("gallery-choosing"); press(R.string.gallery_share); press(R.string.share_full); assertEquals(1, shared.get()); press(R.string.library_like)
                val end = SystemClock.elapsedRealtime() + 5_000; while (night !in notes.liked() && SystemClock.elapsedRealtime() < end) Thread.sleep(50); assertTrue(night in notes.liked())

                touch("the photo itself") { it == night2 }; shown(context.getString(R.string.library_unlike)); EmulatedUiEvidence.capture("gallery-photo")
                press(R.string.gallery_delete); if (!library.keepsDeleted) { shown(context.getString(R.string.gallery_delete_question)); press(R.string.gallery_delete) }; val gone = SystemClock.elapsedRealtime() + 8_000
                while (library.load().any { it.id == night.toString() } && SystemClock.elapsedRealtime() < gone) Thread.sleep(80)
                val left = library.load(); assertFalse(left.any { it.id == night.toString() }); assertTrue(left.any { it.id == old.toString() } && left.any { it.id == film.toString() } && left.any { it.id == plain.toString() })
            }
        } finally { for (uri in made) runCatching { context.contentResolver.delete(uri, null, null) }; notes.forget(made) }
    }

    @Test fun ownAlbumsCollagesFilmsAndTheSearchWorkOnThePhonesOwnPhotos() {
        assumeTrue(Build.VERSION.SDK_INT >= 29); val library = MediaLibrary(context); val notes = MediaNotes.of(context); val reader = LibraryReader.of(context); var collage: Uri? = null; val before = notes.albums().map { it.id }.toSet()
        try {
            val macro = photo("macro", 3, Color.rgb(200, 90, 40)); val night = photo("night", 4, Color.rgb(50, 40, 90)); val front = Library.front(library.load()); val filmed = AtomicReference<Pair<List<Chosen>, String>>()
            // Other tests leave photos of the same kinds behind, and newer ones stand first. The time belongs to this photo alone.
            fun name(tag: Int, photo: Uri) = "${context.getString(tag)}, ${DateUtils.formatDateTime(context, library.load().first { it.id == photo.toString() }.millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL)}"
            val macroName = name(R.string.gallery_tag_macro, macro); val nightName = name(R.string.gallery_tag_night, night)
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity -> activity.setContent { ObsidianTheme { MediaGallery(CameraUiState(), false, GalleryActions({}, {}, { 1 }, {}, {}, {}, { photos, title -> filmed.set(photos to title) })) { } } } }
                shown(many(R.plurals.library_count, front.size))
                // Every photo is looked through on the phone itself, by the networks that come with the app.
                until("photos looked through", 60_000) { reader.state.version > 0 && reader.state.left == 0 }; assertTrue(library.load().filter { it.id == macro.toString() || it.id == night.toString() }.all { it.faces == 0 && it.people.isEmpty() })

                fun choose() { reach("a macro photo") { it.startsWith(macroName) }; touch("a macro photo", AccessibilityNodeInfo.ACTION_LONG_CLICK) { it.startsWith(macroName) }; shown(many(R.plurals.library_selected, 1))
                    reach("a night photo") { it.startsWith(nightName) }; touch("a night photo") { it.startsWith(nightName) }; shown(many(R.plurals.library_selected, 2)) }
                choose(); press(R.string.album_add_title); press(R.string.album_new); write("Tofo"); press(R.string.album_create)
                until("an album") { notes.albums().any { it.name == "Tofo" } }; assertEquals(setOf(macro.toString(), night.toString()), notes.albums().first { it.name == "Tofo" }.items.toSet())

                choose(); press(R.string.create); press(R.string.create_film); write("Praia"); EmulatedUiEvidence.capture("gallery-film"); press(R.string.film_make)
                until("a film") { filmed.get() != null }; assertEquals("Praia", filmed.get().second); assertEquals(setOf(macro.toString(), night.toString()), filmed.get().first.map { it.id }.toSet())

                choose(); press(R.string.create); press(R.string.create_collage); shown(context.getString(R.string.collage_preview)); press(context.getString(R.string.collage_layout, 2)); EmulatedUiEvidence.capture("gallery-collage"); press(R.string.save_name)
                val made = AtomicReference<LibraryItem>(); until("a collage", 30_000) { made.set(library.load().firstOrNull { it.tag == "collage" }); made.get() != null }; collage = Uri.parse(made.get().id)
                val picture = checkNotNull(PhotoThumbnail.load(context, collage!!, 600)); val seen = listOf(0.25f to 0.5f, 0.75f to 0.5f, 0.5f to 0.25f, 0.5f to 0.75f).map { (x, y) -> picture.getPixel((x * picture.width).toInt(), (y * picture.height).toInt()) }; picture.recycle()
                assertTrue("The first photo is on it", seen.any { Color.red(it) > 160 && Color.blue(it) < 90 }); assertTrue("The second photo is on it", seen.any { Color.blue(it) > 60 && Color.red(it) < 90 })

                press(R.string.search_title); write("Tofo"); shown(many(R.plurals.library_count, 2)); write("no such thing"); shown(context.getString(R.string.search_nothing)); EmulatedUiEvidence.capture("gallery-search")
                press(R.string.library_collections); touch("the album") { it.startsWith("Tofo, ") }; shown(many(R.plurals.library_count, 2)); EmulatedUiEvidence.capture("gallery-own-album")
                press(R.string.more_options); press(R.string.album_remove); until("the album gone") { notes.albums().none { it.name == "Tofo" } }; assertTrue("The photos stay", library.load().map { it.id }.containsAll(listOf(macro.toString(), night.toString())))
                press(R.string.trash_undo); until("the album back") { notes.albums().any { it.name == "Tofo" && it.items.size == 2 } }
            }
            reader.turn(false); assertTrue(library.load().all { it.scenes.isEmpty() && it.people.isEmpty() }); assertTrue(reader.shown().isEmpty())
        } finally { reader.turn(true); collage?.let { made += it }; for (uri in made) runCatching { context.contentResolver.delete(uri, null, null) }; notes.albums().filter { it.id !in before }.forEach { notes.removeAlbum(it.id) }; notes.forget(made) }
    }

    /** Eight photos of one day are proposed as an album, which one tap creates, and seven of them only repeat the first. */
    @Test fun aDayWithManyPhotosIsProposedAsAnAlbumAndRepeatedPhotosAreFound() {
        assumeTrue(Build.VERSION.SDK_INT >= 29); val library = MediaLibrary(context); val notes = MediaNotes.of(context); val reader = LibraryReader.of(context); val before = notes.albums().map { it.id }.toSet(); val answered = notes.answered()
        try {
            val day = List(8) { photo(null, 40, 0, ::scenery).toString() }.toSet()
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity -> activity.setContent { ObsidianTheme { MediaGallery(CameraUiState(), false, GalleryActions({}, {}, { 1 }, {}, {}, {}, { _, _ -> })) { } } } }
                until("photos looked through", 60_000) { reader.state.version > 0 && reader.state.left == 0 && reader.looks().keys.containsAll(day) }
                val front = Library.front(library.load()); assertEquals(7, Ideas.spare(Ideas.alike(front) { reader.looks()[it.id] }, emptyList()).count { it.id in day })
                val idea = Ideas.of(front, emptySet(), notes.albums(), answered, System.currentTimeMillis()).first { it.items.map { item -> item.id }.toSet() == day }; val name = ideaName(context, idea, emptyList())
                press(R.string.library_collections); lower("the proposed album") { it.startsWith("$name, ") }; EmulatedUiEvidence.capture("gallery-ideas")
                touch("the proposed album") { it.startsWith("$name, ") }; shown(name); shown(many(R.plurals.library_count, 8)); UiSettle.briefly(); press(R.string.idea_make)
                until("the album") { notes.albums().any { it.name == name && it.items.toSet() == day } }; assertTrue(idea.key in notes.answered())
            }
        } finally { for (uri in made) runCatching { context.contentResolver.delete(uri, null, null) }; notes.albums().filter { it.id !in before }.forEach { notes.removeAlbum(it.id) }; (notes.answered() - answered).forEach { notes.answer(it, false) }; notes.forget(made) }
    }
    /** Wherever the list stands now: what is not on the screen may be above as well as below. Photos of other tests can fill a whole screen by themselves. */
    private fun reach(what: String, match: (String) -> Boolean) {
        fun there() = instrument.uiAutomation.liveNodes().any { node -> node.isVisibleToUser && node.contentDescription?.let { match(it.toString()) } == true }
        UiSettle.briefly(); if (there()) return
        repeat(40) { if (instrument.uiAutomation.liveNodes().filter { it.isVisibleToUser && it.isScrollable }.none { it.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id) }) return lower(what, match); UiSettle.briefly() }
        lower(what, match)
    }
    /** Scrolls down until it is there. */
    private fun lower(what: String, match: (String) -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 20_000
        while (SystemClock.elapsedRealtime() < end) { val nodes = instrument.uiAutomation.liveNodes().filter { it.isVisibleToUser }; if (nodes.any { node -> node.contentDescription?.let { match(it.toString()) } == true }) return
            nodes.filter { it.isScrollable }.forEach { it.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id) }; UiSettle.briefly() }
        throw AssertionError("Not in the list: $what")
    }
}
