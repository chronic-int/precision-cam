package com.precisioncam.core.video

import com.precisioncam.core.processing.PersonMap

/**
 * Takes a recording apart into the movement of the scenery, which is what the hand did, and the movement of a person before it. A selfie
 * is held so that the face hardly moves; whoever steadies the picture as a whole holds the face still and lets the room swing.
 * Frames come one after the other, on one thread at a time. [turn] is how far the stored picture has to be turned to stand upright.
 */
class SceneFollower(turn: Int) {
    class Moved(val scenery: FrameMotion, /** Null without a person who could be followed. */ val person: FrameMotion?)
    private val fit = SceneryFit(); private val trail = PersonTrail(turn); private var last: FrameMotion? = null
    /** The network looked at the frame that was given last and found [person] there, or nobody. */
    fun look(person: PersonMap?) = trail.look(person)
    /** [tracks] lead from [before] to [now]. */
    fun next(tracks: Tracks?, before: MotionMeter.Prepared?, now: MotionMeter.Prepared): Moved {
        val seen = trail.next(tracks); if (tracks == null || before == null) { last = null; return Moved(FrameMotion.NONE, null) }
        val whole = MotionFit.whole(tracks)
        // Without a person the followed places say it all, unless there are too few of them.
        val scenery = if (seen.hidden == null && whole.trust > ENOUGH) whole else fit.fit(before, now, seen.hidden, seen.guesses + listOfNotNull(last, whole))
        last = scenery; return Moved(scenery, seen.person)
    }
    private companion object { const val ENOUGH = 0.45 }
}
