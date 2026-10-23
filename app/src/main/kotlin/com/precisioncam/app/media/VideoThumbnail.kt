package com.precisioncam.app.media

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** One decoder + at most one pending task, no Gallery enumeration, disk cache or publication worker.
 * API23–26 keeps the review icon: it has no safely scaled frame API. Native codec work
 * may outlive cancellation; discard its result and never start another decoder concurrently. */
object VideoThumbnail {
    private val worker = ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, ArrayBlockingQueue<Runnable>(1),
        { runnable -> Thread(runnable, "OwnedVideoThumbnail").apply { isDaemon = true } }, ThreadPoolExecutor.AbortPolicy())
    suspend fun load(context: Context, uri: Uri): Bitmap? = suspendCancellableCoroutine { continuation ->
        if (uri.scheme != "content" || uri.authority != "media" || !uri.path.orEmpty().contains("/video/") || Build.VERSION.SDK_INT < 27) {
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
                    check(VideoRepository(context).ownsPublishedThumbnail(uri))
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
                    check(w in 1..4096 && h in 1..4096 && w * h <= 2_100_000)
                    if (!continuation.isActive) return@submit
                    bitmap = if (Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,128,128) else null
                    check(bitmap != null && bitmap!!.width <= 128 && bitmap!!.height <= 128)
                    check(SystemClock.elapsedRealtime() - started <= 5_000 && continuation.isActive)
                } catch (_: Exception) { bitmap?.recycle(); bitmap = null }
                finally { runCatching { retriever.release() }; runCatching { asset?.close() } }
                if (continuation.isActive) continuation.resume(bitmap) else bitmap?.recycle()
            }
            continuation.invokeOnCancellation { task.cancel(true); worker.remove(task as Runnable) }
        } catch (_: java.util.concurrent.RejectedExecutionException) { continuation.resume(null) }
    }
}
