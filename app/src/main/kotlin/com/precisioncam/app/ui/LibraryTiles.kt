package com.precisioncam.app.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.precisioncam.app.media.PhotoThumbnail
import com.precisioncam.app.media.VideoThumbnail
import com.precisioncam.core.library.KnownFace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Small pictures that were already seen, so that scrolling back and changing panels costs nothing. */
internal object Tiles {
    /* From Android 8 on pictures lie outside the app's own memory, so more of them may stay. */
    private val room = Runtime.getRuntime().maxMemory().let { if (Build.VERSION.SDK_INT >= 26) (it / 3).coerceIn(24L shl 20, 128L shl 20) else (it / 8).coerceAtMost(48L shl 20) }.toInt()
    private val held = object : LruCache<String, Bitmap>(room) { override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount }
    /** A fast finger passes hundreds of photos; only a few at a time are worth reading. */ private val readers = Dispatchers.IO.limitedParallelism(4)
    const val SMALL = 224; const val LARGE = 448; const val HUGE = 960; private val SIDES = listOf(LARGE, SMALL, HUGE)
    fun trim(context: Context) { if ((context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true) held.resize(room / 2) }
    /** The wanted size, or for the time being any other one of the same picture. */
    fun held(id: String, side: Int): Bitmap? = held.get("$side $id") ?: held(id)
    fun held(id: String): Bitmap? = SIDES.firstNotNullOfOrNull { held.get("$it $id") }
    suspend fun load(context: Context, id: String, video: Boolean, side: Int): Bitmap? { val uri = id.toUri(); held.get("$side $id")?.let { return it }
        // Android keeps small pictures of its own, which are far quicker than reading a photo of many megapixels.
        val quick = if (Build.VERSION.SDK_INT >= 29) withContext(readers) { runCatching { context.contentResolver.loadThumbnail(uri, Size(side, side), null) }.getOrNull() } else null
        val made = quick ?: if (video) { var found: Bitmap? = null; for (attempt in 0 until 6) { found = VideoThumbnail.load(context, uri, side); if (found != null) break; delay(400L + 200 * attempt) }; found } else withContext(readers) { PhotoThumbnail.load(context, uri, side) }
        return made?.also { held.put("$side $id", it) }
    }
    private fun key(face: KnownFace) = "face ${face.item} ${face.face.left} ${face.face.top}"
    fun held(face: KnownFace): Bitmap? = held.get(key(face))
    /** One face out of a photo, with a little of what is around it. */
    suspend fun load(context: Context, face: KnownFace): Bitmap? { held(face)?.let { return it }
        val whole = (if ("/video/" in face.item) VideoThumbnail.load(context, face.item.toUri()) else withContext(readers) { PhotoThumbnail.load(context, face.item.toUri(), 1_280) }) ?: return null
        return withContext(readers) { val f = face.face; val cx = (f.left + f.right) / 2 * whole.width; val cy = (f.top + f.bottom) / 2 * whole.height; val side = (maxOf((f.right - f.left) * whole.width, (f.bottom - f.top) * whole.height) * 1.6f).coerceIn(16f, minOf(whole.width, whole.height).toFloat()).toInt()
            Bitmap.createBitmap(whole, (cx - side / 2f).toInt().coerceIn(0, whole.width - side), (cy - side / 2f).toInt().coerceIn(0, whole.height - side), side, side).scale(224, 224).also { held.put(key(face), it) } }
    }
}
@Composable internal fun rememberTile(id: String, video: Boolean, side: Int = Tiles.LARGE): Bitmap? {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState(remember(id, side) { Tiles.held(id, side) }, id, side) { Tiles.load(context, id, video, side)?.let { value = it } }
    return bitmap
}
/** What was there already is simply there; what still had to be read comes in softly. */
@Composable internal fun TileImage(id: String, video: Boolean, side: Int, modifier: Modifier) {
    val bitmap = rememberTile(id, video, side); val shade = remember(id) { Animatable(if (Tiles.held(id) != null) 1f else 0f) }
    LaunchedEffect(id, bitmap != null) { if (bitmap != null) shade.animateTo(1f, tween(180)) }
    if (bitmap != null) Image(remember(bitmap) { bitmap.asImageBitmap() }, null, modifier.graphicsLayer { alpha = shade.value }, contentScale = ContentScale.Crop)
}
@Composable internal fun FaceImage(face: KnownFace, modifier: Modifier) {
    val context = LocalContext.current.applicationContext; val bitmap by produceState(remember(face) { Tiles.held(face) }, face) { Tiles.load(context, face)?.let { value = it } }
    bitmap?.let { Image(remember(it) { it.asImageBitmap() }, null, modifier, contentScale = ContentScale.Crop) }
}
