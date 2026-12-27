package com.precisioncam.core.camera

import com.precisioncam.core.device.ManualExposure
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * How fast things go through the picture, in picture sides per second. The [camera] is what most of the picture does, the
 * [subject] whatever moves fastest over a noticeable area, for example somebody running.
 */
data class SceneSpeed(val camera: Double, val subject: Double) { val fastest get() = max(camera, subject) }

/** Compares two small pictures taken a few hundredths of a second apart. */
object SpeedMeter {
    const val SIDE = 128
    private const val BLOCK = 16
    private const val REACH = 11
    /** Null when the pictures say nothing, because they are flat or too far apart in time. Both hold brightness in rows of [SIDE]. */
    fun read(first: IntArray, second: IntArray, seconds: Double): SceneSpeed? {
        require(first.size == SIDE * SIDE && second.size == first.size)
        if (seconds !in 0.008..0.2) return null
        val steps = ArrayList<IntArray>()
        for (top in 0..SIDE - BLOCK step BLOCK) for (left in 0..SIDE - BLOCK step BLOCK) {
            // An even surface looks the same wherever it goes, and one that has edges in a single direction hides movement along them.
            var across = 0; var down = 0
            for (y in top until top + BLOCK - 1) for (x in left until left + BLOCK - 1) { val at = y * SIDE + x; across += abs(first[at + 1] - first[at]); down += abs(first[at + SIDE] - first[at]) }
            if (min(across, down) < 450) continue
            var best = Int.MAX_VALUE; var bx = 0; var by = 0; val rest = difference(first, second, left, top, 0, 0, Int.MAX_VALUE)
            for (dy in -REACH..REACH) for (dx in -REACH..REACH) {
                if (left + dx < 0 || top + dy < 0 || left + dx + BLOCK > SIDE || top + dy + BLOCK > SIDE) continue
                // Standing still is the simplest answer; noise must not turn it into movement.
                val value = difference(first, second, left, top, dx, dy, best) + (abs(dx) + abs(dy)) * 6
                if (value < best) { best = value; bx = dx; by = dy }
            }
            if (best > rest * 0.75) { bx = 0; by = 0 }
            // What fits nowhere was covered, or changed its light.
            if (best <= 128 * 13) steps += intArrayOf(bx, by, left / BLOCK, top / BLOCK)
        }
        if (steps.size < 5) return null
        fun middle(k: Int) = steps.map { it[k] }.sorted()[steps.size / 2].toDouble()
        // Fields that agree with two of their neighbours are a subject; one alone may be a mistake.
        val together = steps.filter { own -> steps.count { it !== own && abs(it[2] - own[2]) <= 1 && abs(it[3] - own[3]) <= 1 && abs(it[0] - own[0]) + abs(it[1] - own[1]) <= 2 } >= 2 }
        fun size(x: Double, y: Double) = hypot(x, y) / SIDE / seconds
        return SceneSpeed(size(middle(0), middle(1)), together.maxOfOrNull { size(it[0].toDouble(), it[1].toDouble()) } ?: 0.0)
    }
    private fun difference(first: IntArray, second: IntArray, left: Int, top: Int, dx: Int, dy: Int, limit: Int): Int {
        var sum = 0
        for (y in top until top + BLOCK) { var at = y * SIDE + left + (y and 1); val other = dy * SIDE + dx; repeat(BLOCK / 2) { sum += abs(first[at] - second[at + other]); at += 2 }; if (sum >= limit) return limit }
        return sum
    }
}

/**
 * Lamps on the mains go dark a hundred times a second, or a hundred and twenty. A sensor reads its rows one after the other, so an
 * exposure shorter than one such pulse shows the darkness as coloured bands, which nothing takes out again. Not thread safe.
 */
class LampLight(/** Frequency of the mains where the phone is, if known. */ mains: Int? = null) {
    private var pulse = if (mains == 60) PULSE_60 else PULSE_50
    private var reports = false; private var flicker = 0
    /** [reported] is what the phone says about flicker: nothing, 0 for none, or 50 or 60 for the mains. */
    fun seen(reported: Int?) {
        flicker = reported ?: return
        if (flicker == 50) { pulse = PULSE_50; reports = true } else if (flicker == 60) { pulse = PULSE_60; reports = true }
    }
    /** The shortest time without bands for a scene that needs [light], as sensitivity times nanoseconds, or null where the sun shines. */
    fun shortest(light: Double?): Long? = when {
        flicker != 0 -> pulse
        // Many phones always answer that nothing flickers. Only one that has seen a lamp before is believed.
        reports -> null
        // No lamp lights a room as the sky does.
        light != null && light < DAYLIGHT -> null
        else -> pulse
    }
    /** Whole pulses that fit into [nanos], if there are any. */
    fun whole(nanos: Long) = if (nanos >= pulse) nanos / pulse * pulse else nanos
    companion object { const val PULSE_50 = 10_000_000L; const val PULSE_60 = 8_333_333L
        /** Sensitivity times nanoseconds at about four thousand lux through a phone's lens. */ const val DAYLIGHT = 0.25e9
        /** Countries whose mains swing sixty times a second. Japan has both, so nothing is assumed there. */
        private val SIXTY = "us ca mx br co ve pe ec kr tw ph sa gt hn ni cr pa sv do cu pr tt bs bz gy sr lr ht gu".split(' ').toSet()
        fun mains(country: String?): Int? = country?.lowercase()?.takeIf { it.length == 2 && it != "jp" }?.let { if (it in SIXTY) 60 else 50 } }
}

/**
 * Freezes movement. A phone measures light and not speed, so in a room it exposes a runner for a thirtieth of a second. Whatever
 * crosses the picture then becomes a smear that no processing brings back. This limits the time to what the speed allows and makes up
 * for it with sensitivity, whose noise can be cleaned afterwards. Not thread safe.
 */
class ShutterGuide(val lamps: LampLight = LampLight()) {
    data class Exposure(val iso: Int, val nanos: Long) { val light get() = iso.toDouble() * nanos }
    /** What is asked of the camera now; null leaves the exposure to the phone. */
    var exposure: Exposure? = null; private set
    private var movedAt = Long.MIN_VALUE / 2; private var changedAt = Long.MIN_VALUE / 2; private var speed = 0.0
    /** What the phone wanted before, and how bright the picture then was. */
    private var wanted = 0.0; private var level = 0; private var darker = 1.0
    /** For a phone that takes no exposure from an app: whether it should be asked to be quick. */
    var hurrying = false; private set
    /** [nanos] is how long the phone exposes by itself, if it says so. True when [hurrying] changed. */
    fun hurry(seen: SceneSpeed?, nanos: Long?, nowMillis: Long, light: Double? = null): Boolean {
        if (seen != null && seen.fastest > FAST) { movedAt = nowMillis; speed = seen.fastest }
        val wish = if (hurrying) nowMillis - movedAt <= CALM_MILLIS else nowMillis == movedAt && (nanos ?: Long.MAX_VALUE) > limit(light) * 5 / 4
        if (wish == hurrying) return false
        hurrying = wish; return true
    }
    fun reset() { hurrying = false; exposure = null; movedAt = Long.MIN_VALUE / 2; changedAt = Long.MIN_VALUE / 2; speed = 0.0 }

    /** [measured] is the phone's own exposure of the newest frame and [shown] the brightness in the middle of the picture. True when [exposure] changed. */
    fun next(seen: SceneSpeed?, measured: Exposure?, shown: Int, range: ManualExposure, nowMillis: Long): Boolean {
        if (seen != null && seen.fastest > FAST) { movedAt = nowMillis; speed = if (exposure == null) seen.fastest else max(seen.fastest, speed * 0.8) }
        val now = exposure
        if (nowMillis - movedAt > CALM_MILLIS) { if (now == null) return false; reset(); return true }
        if (nowMillis - changedAt < SETTLE_MILLIS) return false
        if (now == null) { wanted = (measured ?: return false).light; level = shown }
        else if (level in 12..243 && shown > 0) {
            // The phone no longer measures, so the light is followed here: a picture that turned darker gets more.
            val off = (level * darker.pow(1 / GAMMA) / shown).pow(GAMMA)
            if (off !in 0.78..1.28) wanted *= off.coerceIn(0.6, 1.7)
        }
        val limit = limit(wanted)
        val before = now ?: measured ?: return false
        // Bright daylight is short enough by itself.
        if (now == null && before.nanos <= limit * 5 / 4) return false
        val next = share(wanted, limit, range, lamps.shortest(wanted))
        if (now != null && next.light / now.light in 0.85..1.18 && next.nanos.toDouble() / now.nanos in 0.7..1.4) return false
        darker = min(1.0, next.light / wanted); exposure = next; changedAt = nowMillis; return true
    }
    /** What the speed allows, but never less than a lamp needs. */
    private fun limit(light: Double?) = max(lamps.whole((TOLERANCE / speed * 1e9).toLong().coerceIn(SHORTEST, LONGEST)), lamps.shortest(light) ?: 0)
    companion object {
        /** Slower than this nothing smears that the hand does not smear anyway. */ const val FAST = 0.10
        /** Part of the picture's side over which something may pass while it is exposed. */ private const val TOLERANCE = 1 / 800.0
        private const val SHORTEST = 500_000L; private const val LONGEST = 20_000_000L
        private const val SETTLE_MILLIS = 300L; private const val CALM_MILLIS = 1_800L; private const val GAMMA = 2.2
        /** More sensitivity than this only multiplies noise. */ private const val MOST_ISO = 6_400
        /** How dark a photo may become so that it is not smeared; the finishing opens it again. */ private const val DARKEST = 0.5
        internal fun share(light: Double, limit: Long, range: ManualExposure, /** Length of a lamp's pulse, if one lights the scene. */ pulse: Long? = null): Exposure {
            val most = min(range.maxIso, max(range.minIso, MOST_ISO)); val shortest = limit.coerceIn(range.minExposureNanos, range.maxExposureNanos)
            var iso = light / shortest; var nanos = shortest.toDouble()
            // Not enough light: first a darker photo, then more time than would be best.
            if (iso > most) { iso = most.toDouble(); nanos = max(nanos, light * DARKEST / most) }
            // Whole pulses here as well, and the sensitivity makes up for the rounding.
            if (pulse != null && nanos > pulse && pulse >= range.minExposureNanos) { val whole = floor(nanos / pulse + 0.7) * pulse; if (whole <= range.maxExposureNanos) { iso = min(most.toDouble(), iso * nanos / whole); nanos = whole } }
            if (iso < range.minIso) { iso = range.minIso.toDouble(); nanos = light / iso }
            return Exposure(iso.roundToInt().coerceIn(range.minIso, range.maxIso), nanos.toLong().coerceIn(range.minExposureNanos, range.maxExposureNanos))
        }
    }
}

/** Notices a view that is full of things everywhere, such as a landscape or a street, where no single spot deserves the focus. Not thread safe. */
class WideScene {
    var wide = false; private set
    private var since: Long? = null
    fun reset() { wide = false; since = null }
    /** True when [wide] changed. */
    fun next(reading: SceneReading, person: Boolean, nowMillis: Long): Boolean {
        val looks = !person && reading.spread >= (if (wide) 0.42 else 0.6) && (wide || reading.change < FocusWatch.STILL)
        if (looks == wide) { since = null; return false }
        val began = since ?: nowMillis.also { since = it }
        if (nowMillis - began < 700) return false
        wide = looks; since = null; return true
    }
}

/**
 * Landscapes. The phone's automatic focus chooses one spot, while a lens that stands at its hyperfocal distance is sharp from half
 * that distance to the horizon. As soon as the lens has settled far away, it is put there and left in peace. Not thread safe.
 */
class DistantFocus {
    /** Distance to set, in dioptres, or null while the phone focuses by itself. */
    var diopters: Float? = null; private set
    private var farSince: Long? = null; private var best = 0.0; private var softSince: Long? = null; private var releasedAt = Long.MIN_VALUE / 2
    fun reset() { diopters = null; farSince = null; best = 0.0; softSince = null }
    /** [distance] is where the lens stands and [hyperfocal] the characteristic of this lens, both in dioptres. True when [diopters] changed. */
    fun next(reading: SceneReading, phase: FocusPhase, distance: Float?, hyperfocal: Float?, person: Boolean, nowMillis: Long): Boolean {
        if (diopters != null) {
            best = max(best * 0.998, reading.crisp); val soft = reading.crisp < best * 0.72 && reading.change < FocusWatch.STILL
            if (!soft) softSince = null else if (softSince == null) softSince = nowMillis
            if (person || reading.change > TURNED || softSince?.let { nowMillis - it > 700 } == true) { reset(); releasedAt = nowMillis; return true }
            return false
        }
        val near = hyperfocal?.takeIf { it in 0.05f..2f }
        val far = near != null && !person && phase == FocusPhase.FOCUSED && distance != null && distance <= near * 1.6f && reading.change < FocusWatch.STILL
        if (!far) { farSince = null; return false }
        val since = farSince ?: nowMillis.also { farSince = it }
        if (nowMillis - since < 600 || nowMillis - releasedAt < 1_500) return false
        diopters = near; best = reading.crisp; softSince = null; return true
    }
    private companion object { /** The camera was turned to something else. */ const val TURNED = 26.0 }
}
