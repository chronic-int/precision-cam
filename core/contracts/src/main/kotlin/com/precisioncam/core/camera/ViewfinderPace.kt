package com.precisioncam.core.camera

/** One second of the viewfinder. Times are in nanoseconds; null where the phone does not say. */
data class PaceReading(
    /** Middle time from one picture of the camera to the next, and the time that nineteen of twenty stay under. */ val gap: Long?, val late: Long?,
    val exposure: Long?, val iso: Int?, val mostIso: Int?,
    /** Between two drawings of the screen, nineteen of twenty. */ val screen: Long?,
)
/** What the app gives up so that the viewfinder flows. */
enum class PaceRelief {
    /** The camera waits for light longer than a picture may last: more sensitivity instead of more time. */ QUICK_LIGHT,
    /** Drawing takes too long: the light of the finished photo is no longer shown on the screen. */ PLAIN_SCREEN,
    /** The session itself is slow: faces are no longer looked for by the phone, and photos leave out the sizes that hold the sensor back. */ LIGHT_SESSION,
    /** Even that one is slow: the smallest viewfinder, and in video the plain stream. */ SMALL_SESSION }

/**
 * Watches whether the viewfinder flows, on whatever phone it runs, and says which burden to take from it. The same session flows on
 * one phone and stumbles on another, and no list of models could know them all. Each step needs several slow seconds in a row,
 * and what was given up stays so for this camera. Not thread safe.
 */
class ViewfinderPace {
    private val taken = mutableSetOf<PaceRelief>()
    private var slow = 0; private var heavy = 0; private var dark = 0; private var full = 0
    /** What this camera is known to need from before. */
    fun reset(known: Set<PaceRelief> = emptySet()) { taken.clear(); taken += known; restart() }
    /** The next seconds say nothing about the last ones, for example after a photo. */
    fun restart() { slow = 0; heavy = 0; dark = 0; full = 0 }
    val given: Set<PaceRelief> get() = taken.toSet()
    /** [expected] is the time between two pictures that was asked for. */
    fun next(now: PaceReading, expected: Long = 33_333_333): PaceRelief? {
        val gap = now.gap ?: return null
        heavy = if (now.screen != null && now.screen > SCREEN) heavy + 1 else 0
        // Twice the time it should take is seen as jerks, and so is every single long wait.
        val crawls = gap > expected * 3 / 2; val stumbles = (now.late ?: 0) > expected * 3 && (now.late ?: 0) > gap * 2
        val waits = crawls && now.exposure != null && now.exposure > gap * 6 / 10
        dark = if (waits) dark + 1 else 0; slow = if ((crawls || stumbles) && !waits) slow + 1 else 0
        // More sensitivity has to be there, or the picture would only become dark.
        if (dark >= PATIENCE && PaceRelief.QUICK_LIGHT !in taken) { val needed = (now.iso ?: 0).toDouble() * now.exposure!! / expected
            if (now.iso != null && now.mostIso != null && needed <= now.mostIso * 0.85) return take(PaceRelief.QUICK_LIGHT) }
        if (heavy >= PATIENCE && PaceRelief.PLAIN_SCREEN !in taken) return take(PaceRelief.PLAIN_SCREEN)
        if (slow >= PATIENCE + 1) for (step in listOf(PaceRelief.LIGHT_SESSION, PaceRelief.SMALL_SESSION)) if (step !in taken) return take(step)
        return null
    }
    /** True when the camera has no sensitivity left, so that it gets its time back: a slow picture is better than none. */
    fun darkened(now: PaceReading): Boolean {
        full = if (PaceRelief.QUICK_LIGHT in taken && now.iso != null && now.mostIso != null && now.iso >= now.mostIso * 0.98) full + 1 else 0
        if (full < PATIENCE) return false
        taken -= PaceRelief.QUICK_LIGHT; restart(); return true
    }
    private fun take(relief: PaceRelief): PaceRelief { taken += relief; restart(); return relief }
    companion object { const val PATIENCE = 3; /** Three drawings of an ordinary screen. */ const val SCREEN = 50_000_000L }
}
