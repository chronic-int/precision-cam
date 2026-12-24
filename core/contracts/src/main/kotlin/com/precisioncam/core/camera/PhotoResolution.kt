package com.precisioncam.core.camera

/** MAXIMUM_SENSOR needs a session in the sensor's own full-resolution mode; ordinary sessions cannot reach it. */
enum class SensorRoute { STANDARD, MAXIMUM_SENSOR }
data class ResolutionOption(val size: PhotoDimensions, val route: SensorRoute) {
    val megapixels: Int get() = Math.round(size.pixels / 1_000_000.0).toInt()
}

/** Every still size this phone offers to applications, read from the phone and never inferred from its model. */
object ResolutionCatalog {
    /** Largest accepted still. It bounds malformed descriptions while leaving room above 200 MP sensors. */
    const val MAX_PIXELS = 220_000_000L
    fun larger(inventory: JpegResolutionInventory?): List<ResolutionOption> {
        if (inventory == null) return emptyList()
        val ordinary = JpegCapturePolicy.preferred(inventory.normal)?.pixels ?: 0
        val standard = (inventory.normal + inventory.slowHighResolution.orEmpty()).map { ResolutionOption(it, SensorRoute.STANDARD) }
        val maximum = inventory.maximumSensorMode.orEmpty().map { ResolutionOption(it, SensorRoute.MAXIMUM_SENSOR) }
        return (standard + maximum).distinctBy { it.size }
            .filter { it.size.pixels in JpegCapturePolicy.MAX_PIXELS + 1..MAX_PIXELS && it.size.pixels > ordinary * 5 / 4 }
            // Aspect variants of one sensor mode are one choice: keep the full 4:3 frame.
            .sortedWith(compareByDescending<ResolutionOption> { it.size.isFourThree }.thenByDescending { it.size.pixels })
            .fold(emptyList<ResolutionOption>()) { kept, next ->
                if (kept.any { next.size.pixels in it.size.pixels * 7 / 10..it.size.pixels * 13 / 10 }) kept else kept + next
            }.sortedBy { it.size.pixels }
    }
    /** Megapixels on the sensor that its manufacturer does not deliver to applications, or null when nothing is withheld. */
    fun withheldMegapixels(inventory: JpegResolutionInventory?): Int? {
        val sensor = inventory?.sensorPixels ?: return null
        val best = larger(inventory).maxOfOrNull { it.size.pixels } ?: JpegCapturePolicy.preferred(inventory.normal)?.pixels ?: return null
        return if (sensor > best * 13 / 10) Math.round(sensor / 1_000_000.0).toInt() else null
    }
}
