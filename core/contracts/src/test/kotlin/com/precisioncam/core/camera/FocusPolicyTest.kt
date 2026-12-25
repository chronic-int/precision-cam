package com.precisioncam.core.camera

import org.junit.Assert.*
import org.junit.Test

class FocusPolicyTest {
    @Test fun androidStatesBecomePhases() {
        assertEquals(FocusPhase.SETTLED, FocusPhase.of(null, null)); assertEquals(FocusPhase.SETTLED, FocusPhase.of(0, 1)); assertEquals(FocusPhase.SETTLED, FocusPhase.of(4, 0))
        assertEquals(FocusPhase.SEARCHING, FocusPhase.of(4, 1)); assertEquals(FocusPhase.SEARCHING, FocusPhase.of(1, 3))
        assertEquals(FocusPhase.FOCUSED, FocusPhase.of(4, 2)); assertEquals(FocusPhase.FOCUSED, FocusPhase.of(1, 4))
        assertEquals(FocusPhase.MISSED, FocusPhase.of(4, 6)); assertEquals(FocusPhase.MISSED, FocusPhase.of(1, 5))
    }
    @Test fun theShutterWaitsForAMovingLensButNeverForLong() {
        assertEquals(ShutterFocus.Step.SHOOT, ShutterFocus.step(FocusPhase.FOCUSED, 0, false))
        assertEquals(ShutterFocus.Step.SHOOT, ShutterFocus.step(FocusPhase.SETTLED, 0, false))
        assertEquals(ShutterFocus.Step.WAIT, ShutterFocus.step(FocusPhase.SEARCHING, 100, false))
        assertEquals(ShutterFocus.Step.SHOOT, ShutterFocus.step(FocusPhase.SEARCHING, 700, false))
        assertEquals(ShutterFocus.Step.SWEEP, ShutterFocus.step(FocusPhase.MISSED, 0, false))
        assertEquals("Only one more try", ShutterFocus.Step.SHOOT, ShutterFocus.step(FocusPhase.MISSED, 300, true))
        for (phase in FocusPhase.entries) assertEquals(ShutterFocus.Step.SHOOT, ShutterFocus.step(phase, 1_300, true))
    }
    private fun box(x: Int, y: Int, side: Int) = SubjectBox(x, y, x + side, y + side)
    @Test fun focusFollowsTheNearestFaceCalmlyAndLetsGoWhenItLeaves() {
        val follower = FaceFollower()
        assertNull(follower.seen(emptyList(), 0))
        assertEquals(FaceFollower.Change.Follow(box(500, 500, 400)), follower.seen(listOf(box(0, 0, 100), box(500, 500, 400)), 0))
        assertNull("Small movement", follower.seen(listOf(box(530, 510, 400)), 1_000))
        assertNull("Too soon", follower.seen(listOf(box(900, 500, 400)), 100))
        assertEquals(FaceFollower.Change.Follow(box(900, 500, 400)), follower.seen(listOf(box(900, 500, 400)), 1_100))
        assertNull("A blink", follower.seen(emptyList(), 1_500))
        assertEquals(FaceFollower.Change.Release, follower.seen(emptyList(), 2_200))
        assertNull(follower.seen(emptyList(), 2_300))
        follower.seen(listOf(box(1, 1, 50)), 3_000); follower.reset()
        assertNotNull("After a reset the same face is followed again", follower.seen(listOf(box(1, 1, 50)), 3_010))
    }
}
