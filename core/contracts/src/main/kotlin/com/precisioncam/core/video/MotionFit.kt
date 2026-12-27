package com.precisioncam.core.video

import com.precisioncam.core.processing.PersonMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Finds the one movement that followed places share. The camera's own movement is what the scenery does: a person in front of it
 * moves on their own, and a selfie shows more of the person than of the wall behind.
 */
object MotionFit {
    /** All places of a picture without people. */
    fun whole(tracks: Tracks): FrameMotion = fit(tracks, null, null)
    /** The movement of the places that [wanted] holds. [guess] is where to start, besides standing still. Trust is 0 when they say nothing. */
    fun fit(tracks: Tracks, wanted: BooleanArray?, guess: FrameMotion?): FrameMotion {
        val used = IntArray(tracks.count); var n = 0; var all = 0.0
        for (i in 0 until tracks.count) if (wanted == null || wanted[i]) { used[n++] = i; all += tracks.sureXX[i] + tracks.sureYY[i] }
        if (n < LEAST || all < SPEAKS) return FrameMotion.NONE
        val radius = tracks.width / 3.0; val best = DoubleArray(4); var most = -1.0; val held = DoubleArray(4)
        fun attempt(scale: Double, angle: Double, x: Double, y: Double) { held[0] = scale * radius; held[1] = angle * radius; held[2] = x; held[3] = y
            for (reach in REACHES) solve(tracks, used, n, held, reach, radius)
            val value = agreed(tracks, used, n, held, radius) - 0.004 * all * (abs(held[2]) + abs(held[3])) / tracks.width
            if (value > most) { most = value; held.copyInto(best) } }
        attempt(0.0, 0.0, 0.0, 0.0)
        if (guess != null && guess.trust > 0) attempt(guess.scale, guess.angle, guess.x * tracks.width, guess.y * tracks.width)
        // Starts that places themselves propose, always the same ones, so results repeat. Nearby places move alike, so a corner speaks for its surroundings.
        var seed = 12345L; repeat(PROPOSALS) { seed = (seed * 1103515245 + 12345) and 0x7fffffff; val i = used[(seed shr 8).toInt() % n]
            if (tracks.sureXX[i] * tracks.sureYY[i] - tracks.sureXY[i] * tracks.sureXY[i] > 0.12f) attempt(0.0, 0.0, tracks.moveX[i].toDouble(), tracks.moveY[i].toDouble()) }
        // Two far places also propose a turn.
        repeat(PROPOSALS) { seed = (seed * 1103515245 + 12345) and 0x7fffffff; val i = used[(seed shr 8).toInt() % n]; seed = (seed * 1103515245 + 12345) and 0x7fffffff; val j = used[(seed shr 8).toInt() % n]
            fun corner(k: Int) = tracks.sureXX[k] * tracks.sureYY[k] - tracks.sureXY[k] * tracks.sureXY[k] > 0.12f
            val dx = (tracks.x[j] - tracks.x[i]).toDouble(); val dy = (tracks.y[j] - tracks.y[i]).toDouble(); val far = dx * dx + dy * dy
            if (far > radius * radius / 4 && corner(i) && corner(j)) { val ux = (tracks.moveX[j] - tracks.moveX[i]).toDouble(); val uy = (tracks.moveY[j] - tracks.moveY[i]).toDouble()
                val a = (ux * dx + uy * dy) / far; val b = (uy * dx - ux * dy) / far; if (abs(a) < 0.15 && abs(b) < 0.2) attempt(a, b, tracks.moveX[i] - a * tracks.x[i] + b * tracks.y[i], tracks.moveY[i] - b * tracks.x[i] - a * tracks.y[i]) } }
        val known = solve(tracks, used, n, best, LIMIT, radius, last = true)
        if (abs(best[0] / radius) > 0.15 || abs(best[1] / radius) > 0.2) return FrameMotion.NONE
        var inside = 0.0; val near = IntArray(n); var m = 0
        for (k in 0 until n) { val i = used[k]; val e = off(tracks, i, best, radius); if (e < LIMIT * LIMIT) { inside += (tracks.sureXX[i] + tracks.sureYY[i]) * (1 - e / (LIMIT * LIMIT)); near[m++] = i } }
        if (m < LEAST / 2) return FrameMotion.NONE
        val noise = FloatArray(m) { tracks.miss[near[it]] }.also { it.sort() }[m / 2]; val slant = slant(tracks, near, m, best, radius)
        return FrameMotion(best[2] / tracks.width, best[3] / tracks.width, best[1] / radius, best[0] / radius, slant.first, slant.second, inside / all * known, noise.toDouble())
    }
    private fun off(t: Tracks, i: Int, m: DoubleArray, radius: Double): Double {
        val px = t.x[i] / radius; val py = t.y[i] / radius; val ex = m[0] * px - m[1] * py + m[2] - t.moveX[i]; val ey = m[1] * px + m[0] * py + m[3] - t.moveY[i]
        return t.sureXX[i] * ex * ex + 2 * t.sureXY[i] * ex * ey + t.sureYY[i] * ey * ey }
    private fun agreed(t: Tracks, used: IntArray, n: Int, m: DoubleArray, radius: Double): Double { var sum = 0.0
        for (k in 0 until n) { val i = used[k]; val e = off(t, i, m, radius) / (LIMIT * LIMIT); if (e < 1) sum += (t.sureXX[i] + t.sureYY[i]) * (1 - e) * (1 - e) }; return sum }
    /**
     * One step towards the movement in [m]: size, turn, across and down, all in pixels. Places further off than [reach] do not count.
     * On the [last] step a direction that nothing in the picture speaks about is taken as standing still, and the answer is how much was known at all.
     */
    private fun solve(t: Tracks, used: IntArray, n: Int, m: DoubleArray, reach: Double, radius: Double, last: Boolean = false): Double {
        val a = Array(4) { DoubleArray(4) }; val b = DoubleArray(4)
        repeat(if (last) 1 else 2) {
            for (row in a) row.fill(0.0); b.fill(0.0)
            for (k in 0 until n) { val i = used[k]; val e = off(t, i, m, radius) / (reach * reach); if (e >= 1) continue; val w = (1 - e) * (1 - e); val px = t.x[i] / radius; val py = t.y[i] / radius
                val xx = t.sureXX[i] * w; val xy = t.sureXY[i] * w; val yy = t.sureYY[i] * w; val ux = t.moveX[i].toDouble(); val uy = t.moveY[i].toDouble(); val gx = xx * ux + xy * uy; val gy = xy * ux + yy * uy
                // The rows of a place's movement are (px, -py, 1, 0) and (py, px, 0, 1).
                a[0][0] += px * px * xx + 2 * px * py * xy + py * py * yy; a[0][1] += -px * py * xx + (px * px - py * py) * xy + px * py * yy; a[1][1] += py * py * xx - 2 * px * py * xy + px * px * yy
                a[0][2] += px * xx + py * xy; a[0][3] += px * xy + py * yy; a[1][2] += -py * xx + px * xy; a[1][3] += -py * xy + px * yy; a[2][2] += xx; a[2][3] += xy; a[3][3] += yy
                b[0] += px * gx + py * gy; b[1] += -py * gx + px * gy; b[2] += gx; b[3] += gy }
            for (i in 0..3) for (j in 0 until i) a[i][j] = a[j][i]
            if (!last) { // Held near where it is wherever nothing is known, so that a guess survives a bare wall.
                for (i in 0..3) { val hold = if (i < 2) 0.6 else 0.05; a[i][i] += hold; b[i] += hold * (if (i < 2) 0.0 else m[i]) }; Small.solve(a, b).copyInto(m) } }
        if (!last) return 1.0
        val (values, vectors) = Small.own(a); m.fill(0.0); var least = 1.0
        for (k in 0..3) { val sure = ((values[k] - UNKNOWN) / (WELL - UNKNOWN)).coerceIn(0.0, 1.0); var along = 0.0; for (i in 0..3) along += vectors[i][k] * b[i]
            if (sure > 0) for (i in 0..3) m[i] += vectors[i][k] * along / values[k] * sure
            // Only what moves the whole picture decides about trust; a turn that nobody can see does no harm.
            least = min(least, 1 - (1 - sure) * (vectors[2][k] * vectors[2][k] + vectors[3][k] * vectors[3][k]) * 0.5) }
        return least
    }
    /** What rows read one after the other add. It is small, so only a picture full of corners can tell. */
    private fun slant(t: Tracks, near: IntArray, n: Int, m: DoubleArray, radius: Double): Pair<Double, Double> {
        var yy = 0.0; var shear = 0.0; var stretch = 0.0; var corners = 0; var sy = 0.0; var sx = 0.0; var sz = 0.0; var weight = 0.0
        for (k in 0 until n) { val i = near[k]; val w = (t.sureXX[i] * t.sureYY[i] - t.sureXY[i] * t.sureXY[i]).toDouble(); if (w < 0.12) continue; corners++; weight += w; sy += w * t.y[i]; val px = t.x[i] / radius; val py = t.y[i] / radius
            sx += w * (t.moveX[i] - (m[0] * px - m[1] * py + m[2])); sz += w * (t.moveY[i] - (m[1] * px + m[0] * py + m[3])) }
        if (corners < 24) return 0.0 to 0.0
        sy /= weight; sx /= weight; sz /= weight
        for (k in 0 until n) { val i = near[k]; val w = (t.sureXX[i] * t.sureYY[i] - t.sureXY[i] * t.sureXY[i]).toDouble(); if (w < 0.12) continue; val px = t.x[i] / radius; val py = t.y[i] / radius; val d = t.y[i] - sy
            yy += w * d * d; shear += w * d * (t.moveX[i] - (m[0] * px - m[1] * py + m[2]) - sx); stretch += w * d * (t.moveY[i] - (m[1] * px + m[0] * py + m[3]) - sz) }
        return if (yy < 1) 0.0 to 0.0 else shear / yy to stretch / yy }
    private const val LEAST = 6; /** Together the places must know at least as much as this many corners do twice. */ private const val SPEAKS = 3.0; private const val PROPOSALS = 10
    private const val LIMIT = 1.0; private val REACHES = doubleArrayOf(6.0, 3.0, 1.5, LIMIT); private const val UNKNOWN = 0.5; private const val WELL = 2.0
}

/**
 * Where the person is in every frame. The network looks only now and then; in between, the person's own movement carries its answer on.
 * Frames have to come in order.
 */
class PersonTrail(private val turn: Int) {
    private var spots: BooleanArray? = null; private var x = 0.0; private var y = 0.0; private var grow = 1.0
    private var lastOwn: FrameMotion? = null
    /** The person's own movement, null without one, what of the frame before they hide, null when nothing, and where to start looking for the scenery's movement. */
    class Seen(val person: FrameMotion?, val hidden: BooleanArray?, val guesses: List<FrameMotion>)
    /** The network has looked at the frame that was given last, and found [person] in it, or nobody. */
    fun look(person: PersonMap?) { x = 0.0; y = 0.0; grow = 1.0; spots = person?.let { map -> val core = BooleanArray(SIDE * SIDE) { val u = (it % SIDE + 0.5f) / SIDE; val v = (it / SIDE + 0.5f) / SIDE
        when (turn.mod(360)) { 90 -> map.at(1 - v, u); 180 -> map.at(1 - u, 1 - v); 270 -> map.at(v, 1 - u); else -> map.at(u, v) } > 0.4f }; core } }
    /** 0 far from the person, 1 at their edge, 2 inside. [px] and [py] are parts of the width about the middle. */
    private fun side(px: Double, py: Double, aspect: Double): Int { val at = spots ?: return 0; val cx = ((px - x) / grow + 0.5) * SIDE; val cy = ((py - y) / grow / aspect + 0.5) * SIDE; var n = 0; var all = 0
        for (j in -2..2) for (i in -2..2) { val sx = (cx + i * REACH).toInt().coerceIn(0, SIDE - 1); val sy = (cy + j * REACH).toInt().coerceIn(0, SIDE - 1); all++; if (at[sy * SIDE + sx]) n++ }
        return if (n == 0) 0 else if (n == all) 2 else 1 }
    fun next(tracks: Tracks?): Seen {
        if (tracks == null || spots == null) { lastOwn = null; return Seen(null, null, emptyList()) }
        val aspect = tracks.height.toDouble() / tracks.width; val behind = BooleanArray(tracks.count); val inside = BooleanArray(tracks.count)
        for (i in 0 until tracks.count) { val s = side((tracks.x[i] / tracks.width).toDouble(), (tracks.y[i] / tracks.width).toDouble(), aspect); behind[i] = s == 0; inside[i] = s == 2 }
        val own = MotionFit.fit(tracks, inside, lastOwn); lastOwn = own; val wide = tracks.width / 2; val high = tracks.height / 2
        val hidden = BooleanArray(wide * high); for (y in 0 until high step 2) for (x in 0 until wide step 2) if (side((x + 1.0) / wide - 0.5, ((y + 1.0) / high - 0.5) * aspect, aspect) > 0) { for (j in y..min(high - 1, y + 1)) for (i in x..min(wide - 1, x + 1)) hidden[j * wide + i] = true }
        // The person may be what the hand follows, so their movement is a good first guess for the scenery, but never the answer.
        val scattered = MotionFit.fit(tracks, behind, own); val m = if (own.trust >= 0.3) own else scattered
        if (m.trust > 0) { val g = 1 + m.scale; x = x * g + m.x; y = y * g + m.y; grow *= g }
        return Seen(own.takeIf { it.trust >= 0.3 }, hidden, listOf(own, scattered))
    }
    private companion object { const val SIDE = 64; const val REACH = 1.4 }
}
