package com.precisioncam.app.media

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.graphics.scale
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** One decoder + at most one pending task, no Gallery enumeration, disk cache or publication worker.
 * API23–26 has no scaled frame, so there the whole frame is read and made small. Native codec work
 * may outlive cancellation; discard its result and never start another decoder concurrently. */
object VideoThumbnail {
    private val worker = ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, ArrayBlockingQueue<Runnable>(1),
        { runnable -> Thread(runnable, "OwnedVideoThumbnail").apply { isDaemon = true } }, ThreadPoolExecutor.AbortPolicy())
    suspend fun load(context: Context, uri: Uri, /** Its longer side at most. */ side: Int = 128): Bitmap? = suspendCancellableCoroutine { continuation ->
        val hidden = Build.VERSION.SDK_INT >= 29 && uri.scheme == "file" && PrivateAlbum.holds(context, uri)
        if (!hidden && (uri.scheme != "content" || uri.authority != "media" || !uri.path.orEmpty().contains("/video/"))) {
            continuation.resume(null); return@suspendCancellableCoroutine
        }
        try {
            val task = worker.submit {
                val retriever = MediaMetadataRetriever()
                var bitmap: Bitmap? = null
                var asset: AssetFileDescriptor? = null
                val started = SystemClock.elapsedRealtime()
                try {
                    if (!continuation.isActive) return@submit
                    val runtime = Runtime.getRuntime()
                    check(hidden || VideoRepository(context).ownsPublishedThumbnail(uri))
                    check(runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()) >= 32L * 1024 * 1024)
                    // Explicit FD fails closed on a deleted/revoked URI. The Context/Uri
                    // overload may fall back to native URI handling after a SecurityException.
                    val descriptor = requireNotNull(context.contentResolver.openAssetFileDescriptor(uri, "r"))
                    asset = descriptor
                    if (descriptor.declaredLength < 0) {
                        check(descriptor.startOffset == 0L)
                        retriever.setDataSource(descriptor.fileDescriptor)
                    } else retriever.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.declaredLength)
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toLongOrNull() ?: 0
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toLongOrNull() ?: 0
                    // Restrict codec working set as well as the returned bitmap. Not a capture limit.
                    check(w in 1..4096 && h in 1..4096 && (Build.VERSION.SDK_INT >= 27 || runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()) >= w * h * 4 + (16L shl 20)))
                    if (!continuation.isActive) return@submit
                    bitmap = if (Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side) else small(retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC), side)
                    check(bitmap != null && bitmap!!.width <= side && bitmap!!.height <= side)
                    check(SystemClock.elapsedRealtime() - started <= 5_000 && continuation.isActive)
                } catch (_: Exception) { bitmap?.recycle(); bitmap = null }
                finally { runCatching { retriever.release() }; runCatching { asset?.close() } }
                if (continuation.isActive) continuation.resume(bitmap) else bitmap?.recycle()
            }
            continuation.invokeOnCancellation { task.cancel(true); worker.remove(task as Runnable) }
        } catch (_: java.util.concurrent.RejectedExecutionException) { continuation.resume(null) }
    }
    private fun small(whole: Bitmap?, side: Int): Bitmap? { whole ?: return null; val part = side.toFloat() / maxOf(whole.width, whole.height); if (part >= 1) return whole
        return whole.scale((whole.width * part).toInt().coerceAtLeast(1), (whole.height * part).toInt().coerceAtLeast(1)).also { if (it !== whole) whole.recycle() } }
}
