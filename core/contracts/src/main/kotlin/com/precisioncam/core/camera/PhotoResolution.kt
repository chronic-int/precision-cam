package com.precisioncam.core.camera

/**
 * How a size is obtained. MAXIMUM_SENSOR needs a session in the sensor's own full-resolution mode. FRAMES are full-size
 * uncompressed frames that the app encodes itself. MERGED is computed from several slightly shifted frames.
 */
enum class SensorRoute { STANDARD, MAXIMUM_SENSOR, FRAMES, MERGED }
/** [source] is the frame size that a MERGED picture is computed from, and [stills] says that only finished JPEG photos have that size. */
data class ResolutionOption(val size: PhotoDimensions, val route: SensorRoute, val source: PhotoDimensions = size, val stills: Boolean = false) {
    val megapixels: Int get() = Math.round(size.pixels / 1_000_000.0).toInt()
}

/** Every still size this phone can give, read from the phone and never inferred from its model. */
object ResolutionCatalog {
    /** Largest accepted still. It bounds malformed descriptions while leaving room above 200 MP sensors. */
    const val MAX_PIXELS = 220_000_000L
    /** Merged pictures stop here: beyond 1.5 times the frame's width a handheld burst adds pixels but hardly any detail. */
    const val MAX_MERGED_PIXELS = 24_500_000L
    const val MAX_MERGED_SCALE = 1.5

    /** [delivered] is what the live session really negotiated, which may be less than the phone's lists promise. */
    fun larger(inventory: JpegResolutionInventory?, delivered: PhotoDimensions? = null): List<ResolutionOption> {
        if (inventory == null) return emptyList()
        val ordinary = (delivered ?: JpegCapturePolicy.preferred(inventory.live))?.pixels ?: 0
        val real = distinctSizes(captured(inventory).filter { it.size.pixels <= MAX_PIXELS && it.size.pixels > ordinary * 23 / 20 })
        val best = maxOf(ordinary, real.maxOfOrNull { it.size.pixels } ?: 0)
        return (real + listOfNotNull(merged(inventory, best))).sortedBy { it.size.pixels }
    }
    private fun captured(inventory: JpegResolutionInventory): List<ResolutionOption> =
        ((inventory.normal + inventory.slowHighResolution.orEmpty()).map { ResolutionOption(it, SensorRoute.STANDARD) } +
            inventory.maximumSensorMode.orEmpty().map { ResolutionOption(it, SensorRoute.MAXIMUM_SENSOR) } +
            // A phone may list a size only for uncompressed frames; the picture in them is the same.
            inventory.frames.map { ResolutionOption(it, SensorRoute.FRAMES) }).distinctBy { it.size }
    /** Aspect variants of one sensor mode are one choice: the full 4:3 frame. */
    private fun distinctSizes(options: List<ResolutionOption>) = options
        .sortedWith(compareByDescending<ResolutionOption> { it.size.isFourThree }.thenByDescending { it.size.pixels })
        .fold(emptyList<ResolutionOption>()) { kept, next ->
            if (kept.any { next.size.pixels in it.size.pixels * 7 / 10..it.size.pixels * 13 / 10 }) kept else kept + next
        }
    /**
     * The phone's own statement of its sensor is no limit here: phones often describe only the reduced size they hand to apps,
     * and movement between frames samples places that no single frame has.
     */
    private fun merged(inventory: JpegResolutionInventory, best: Long): ResolutionOption? {
        val frames = JpegCapturePolicy.preferred(inventory.frames)
        // Some phones keep uncompressed frames small and give their full picture only as a JPEG. Several of those merge as well.
        val photos = JpegCapturePolicy.preferred(inventory.normal + inventory.slowHighResolution.orEmpty())
        val stills = photos != null && (frames == null || photos.pixels * 9 / 10 > frames.pixels)
        val source = (if (stills) photos else frames) ?: return null
        val target = minOf(MAX_MERGED_PIXELS, (source.pixels * MAX_MERGED_SCALE * MAX_MERGED_SCALE).toLong())
        if (target <= best * 5 / 4) return null
        val scale = Math.sqrt(target.toDouble() / source.pixels)
        return ResolutionOption(PhotoDimensions((source.width * scale).toInt() / 2 * 2, (source.height * scale).toInt() / 2 * 2), SensorRoute.MERGED, source, stills)
    }
    /** Megapixels on the sensor that no route delivers as one exposure, or null when nothing is withheld. */
    fun withheldMegapixels(inventory: JpegResolutionInventory?): Int? {
        val sensor = inventory?.sensorPixels ?: return null
        val best = captured(inventory).map { it.size.pixels }.filter { it <= MAX_PIXELS }.maxOrNull() ?: return null
        return if (sensor > best * 13 / 10) Math.round(sensor / 1_000_000.0).toInt() else null
    }
    /**
     * The phone's main camera among those facing one way. The first one listed is normally it, but some phones list
     * a small auxiliary sensor first. [best] is the largest picture of each camera, in the phone's own order.
     */
    fun mainCamera(best: List<Pair<String, Long>>): String? {
        val first = best.firstOrNull() ?: return null
        val largest = best.maxBy { it.second }
        return if (first.second * 2 <= largest.second) largest.first else first.first
    }
}
