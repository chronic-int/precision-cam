package com.precisioncam.core.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class HeldTurnTest {
    @Test fun aClearTurnIsFollowedAndAnUnsteadyHandIsNot() {
        assertEquals(0, HeldTurn.next(10, 0)); assertEquals("Between two positions", 0, HeldTurn.next(50, 0)); assertEquals(-90, HeldTurn.next(65, 0))
        assertEquals("And back only as clearly", -90, HeldTurn.next(40, -90)); assertEquals(0, HeldTurn.next(25, -90))
        assertEquals(90, HeldTurn.next(270, 0)); assertEquals(90, HeldTurn.next(310, 90)); assertEquals(0, HeldTurn.next(340, 90)); assertEquals(180, HeldTurn.next(180, 90)); assertEquals(180, HeldTurn.next(130, 180))
    }
    @Test fun lyingFlatChangesNothing() { for (turn in listOf(0, 90, 180, -90)) assertEquals(turn, HeldTurn.next(-1, turn)) }
    @Test fun theSurfaceRotationGoesTheOtherWayThanThePhone() {
        // Turned clockwise by a quarter, the picture needs Surface.ROTATION_270; the other way ROTATION_90.
        assertEquals(3, HeldTurn.surface(HeldTurn.next(90, 0))); assertEquals(1, HeldTurn.surface(HeldTurn.next(270, 0)))
        for (surface in 0..3) assertEquals(surface, HeldTurn.surface(HeldTurn.of(surface)))
    }
}
