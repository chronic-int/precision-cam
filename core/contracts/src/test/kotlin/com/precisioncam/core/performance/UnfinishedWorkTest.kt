package com.precisioncam.core.performance

import org.junit.Test
import org.junit.Assert.assertEquals

class UnfinishedWorkTest {
    @Test fun onlyWhatThePhoneTookAwayDoesNotCount() {
        assertEquals(1, UnfinishedWork.attempts(2, WorkEnd.TAKEN)); assertEquals(0, UnfinishedWork.attempts(0, WorkEnd.TAKEN))
        assertEquals(2, UnfinishedWork.attempts(2, WorkEnd.FAULT)); assertEquals(2, UnfinishedWork.attempts(2, WorkEnd.UNKNOWN))
    }
    @Test fun aPhoneThatEndsTheAppEveryTimeNeverLosesAPhoto() { var counted = 0; repeat(20) { counted = UnfinishedWork.attempts(counted + 1, WorkEnd.TAKEN) }; assertEquals(0, counted) }
}
