package com.precisioncam.core.library

import com.precisioncam.core.video.VideoFinish

/** Which files the gallery could do without, and how much room that would give. It only proposes; the owner decides. */
object Storing {
    /** Steps after which the result shows everything that the picture before it did. A cut, a collage or an edit leaves something out, so there the source stays. */
    private val WHOLE_PHOTOS = setOf("improved", "night", "portrait", "macro", "merged", "burst"); private val WHOLE_VIDEOS = setOf(VideoFinish.STEADY, VideoFinish.TIME_LAPSE, VideoFinish.SLOW_MOTION)
    /** Photos or videos that a better version of themselves stands for. Whatever the owner likes by itself, or changed by hand later, is left out. */
    fun replaced(items: List<LibraryItem>, video: Boolean): List<LibraryItem> {
        val made = items.filter { it.source != null }.groupBy { it.source!! }
        return items.filter { item -> val after = made[item.id].orEmpty(); item.video == video && !item.liked && !item.foreign && after.isNotEmpty() && after.any { if (it.video) it.finish in WHOLE_VIDEOS else it.tag in WHOLE_PHOTOS } && after.none { if (it.video) it.finish !in WHOLE_VIDEOS else it.tag !in WHOLE_PHOTOS } }
    }
    /** Those of [items] that are at least [days] old. */
    fun older(items: List<LibraryItem>, days: Int, now: Long): List<LibraryItem> = items.filter { it.millis in 1..(now - days * DAY) }
    /** Everything in it that takes room, by kind, largest first. */
    fun shares(items: List<LibraryItem>): List<StoredKind> = items.groupBy { when { it.foreign -> StoredKind.Kind.OTHERS; it.video -> if (it.improved) StoredKind.Kind.FINISHED_VIDEOS else StoredKind.Kind.RECORDINGS; else -> if (it.improved) StoredKind.Kind.FINISHED_PHOTOS else StoredKind.Kind.PHOTOS } }
        .map { (kind, of) -> StoredKind(kind, of.size, of.sumOf { it.bytes }) }.sortedByDescending { it.bytes }
    const val DAY = 24L * 3_600_000
}
data class StoredKind(val kind: Kind, val count: Int, val bytes: Long) { enum class Kind { FINISHED_PHOTOS, PHOTOS, FINISHED_VIDEOS, RECORDINGS, OTHERS } }
