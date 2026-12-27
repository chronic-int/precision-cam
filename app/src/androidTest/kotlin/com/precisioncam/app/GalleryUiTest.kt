package com.precisioncam.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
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
import com.precisioncam.app.media.MediaLibrary
import com.precisioncam.app.media.MediaNotes
import com.precisioncam.app.ui.GalleryActions
import com.precisioncam.app.ui.MediaGallery
import com.precisioncam.app.ui.ObsidianTheme
import com.precisioncam.core.library.Album
import com.precisioncam.core.library.Library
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

/** The real gallery over photos and a video that are made here and really stand in Android's own media store. No camera is involved. */
@RunWith(AndroidJUnit4::class)
class GalleryUiTest {
    private val instrument = InstrumentationRegistry.getInstrumentation(); private val context = advancedLabContext(grantCamera = false); private val made = mutableListOf<Uri>()
    private fun photo(tag: String?, daysAgo: Int, shade: Int): Uri {
        val taken = System.currentTimeMillis() - daysAgo * 86_400_000L; val file = File.createTempFile("own", ".jpg", context.cacheDir)
        try {
            val picture = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888); picture.eraseColor(shade); file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }; picture.recycle()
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
    private fun find(what: String, press: Int = AccessibilityNodeInfo.ACTION_CLICK, match: (String) -> Boolean): AccessibilityNodeInfo {
        val end = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < end) {
            for (node in instrument.uiAutomation.liveNodes()) { if (!node.isVisibleToUser || listOf(node.contentDescription, node.text).none { it != null && match(it.toString()) }) continue
                var holder: AccessibilityNodeInfo? = node; repeat(4) { holder?.let { if (it.isEnabled && it.actionList.any { action -> action.id == press }) return it; holder = it.parent } } }
            Thread.sleep(80)
        }
        throw AssertionError("Not on the screen: $what")
    }
    private fun press(label: String) { assertTrue(find(label) { it == label }.performAction(AccessibilityNodeInfo.ACTION_CLICK)); UiSettle.briefly() }
    private fun press(label: Int) = press(context.getString(label))
    private fun shown(what: String, match: (String) -> Boolean) { val end = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < end) { if (instrument.uiAutomation.liveNodes().any { node -> node.isVisibleToUser && listOf(node.contentDescription, node.text).any { it != null && match(it.toString()) } }) return; Thread.sleep(80) }
        throw AssertionError("Not on the screen: $what") }
    private fun shown(label: String) = shown(label) { it == label }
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
                scenario.onActivity { activity -> activity.setContent { ObsidianTheme { MediaGallery(CameraUiState(), false, GalleryActions({}, { _, _, _ -> }, { 1 }, {}, { shared.addAndGet(it.size) }, {})) { closed.incrementAndGet() } } } }
                shown(many(R.plurals.library_count, front.size)); EmulatedUiEvidence.capture("gallery-library")

                press(R.string.library_collections)
                val improved = items.count(Album.IMPROVED_PHOTOS::holds); press("${context.getString(R.string.album_improved_photos)}, ${many(R.plurals.library_count, improved)}")
                shown(many(R.plurals.library_count, improved)); press(R.string.library_back)
                val normal = items.count(Album.PLAIN_PHOTOS::holds); shown("${context.getString(R.string.album_plain_photos)}, ${many(R.plurals.library_count, normal)}"); EmulatedUiEvidence.capture("gallery-collections")

                press(R.string.library_title); press(R.string.library_years)
                val year = Library.years(front).last(); val yearName = SimpleDateFormat("yyyy", Locale.ROOT).format(Date(year.millis)); find("a year") { it.startsWith("$yearName, ") }.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                shown("months of the year") { yearName in it && it.endsWith(many(R.plurals.library_count, Library.months(front).last().items.size)) }
                // A month leads to its own photos, however many newer ones there are.
                press(R.string.library_all); press(R.string.library_months); val month = Library.months(front).first { period -> period.items.any { it.id == night.toString() } }
                val monthName = DateUtils.formatDateTime(context, month.millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_SHOW_YEAR); assertTrue(find("a month") { it.startsWith("$monthName, ", true) }.performAction(AccessibilityNodeInfo.ACTION_CLICK))

                // Holding a finger on one starts choosing; the next ones need only a tap.
                val night2 = context.getString(R.string.gallery_tag_night); assertTrue(find("a night photo", AccessibilityNodeInfo.ACTION_LONG_CLICK) { it.startsWith("$night2, ") }.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK))
                shown(many(R.plurals.library_selected, 1)); EmulatedUiEvidence.capture("gallery-choosing"); press(R.string.gallery_share); assertEquals(1, shared.get()); press(R.string.library_like)
                val end = SystemClock.elapsedRealtime() + 5_000; while (night !in notes.liked() && SystemClock.elapsedRealtime() < end) Thread.sleep(50); assertTrue(night in notes.liked())

                find("the photo itself") { it.startsWith("$night2, ") }.performAction(AccessibilityNodeInfo.ACTION_CLICK); shown(context.getString(R.string.library_unlike)); EmulatedUiEvidence.capture("gallery-photo")
                press(R.string.gallery_delete); shown(context.getString(R.string.gallery_delete_question)); press(R.string.gallery_delete); val gone = SystemClock.elapsedRealtime() + 8_000
                while (library.load().any { it.id == night.toString() } && SystemClock.elapsedRealtime() < gone) Thread.sleep(80)
                val left = library.load(); assertFalse(left.any { it.id == night.toString() }); assertTrue(left.any { it.id == old.toString() } && left.any { it.id == film.toString() } && left.any { it.id == plain.toString() })
            }
        } finally { for (uri in made) runCatching { context.contentResolver.delete(uri, null, null) }; notes.forget(made) }
    }
}
