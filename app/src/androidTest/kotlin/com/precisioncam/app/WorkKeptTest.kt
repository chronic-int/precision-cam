package com.precisioncam.app

import android.app.ApplicationExitInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.media.PhoneMemory
import com.precisioncam.app.media.WorkKept
import com.precisioncam.core.performance.WorkEnd
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkKeptTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @SdkSuppress(minSdkVersion = 30) @Test fun aMakerThatEndsTheAppIsNotTheWorksFault() {
        for (reason in listOf(ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_OTHER, ApplicationExitInfo.REASON_DEPENDENCY_DIED)) assertEquals(WorkEnd.TAKEN, WorkKept.judge(reason, false))
        for (reason in listOf(ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR)) assertEquals(WorkEnd.FAULT, WorkKept.judge(reason, false))
        assertEquals("Out of sight every app may have to go", WorkEnd.TAKEN, WorkKept.judge(ApplicationExitInfo.REASON_LOW_MEMORY, false))
        assertEquals("On the screen it was this app that took too much", WorkEnd.FAULT, WorkKept.judge(ApplicationExitInfo.REASON_LOW_MEMORY, true))
    }
    @Test fun theAppNeverCountsOnMoreMemoryThanItsOwnLimit() { val room = PhoneMemory.room(context); assertTrue("$room", room in 1..Runtime.getRuntime().maxMemory()) }
    /** Once may be the owner's own doing, and an app that was understood is not told again. */
    @Test fun whatWasUnderstoodIsNotSaidAgain() { InstrumentationRegistry.getInstrumentation().runOnMainSync { WorkKept.understood(context); WorkKept.start(context) }; assertFalse(WorkKept.stopped) }
}
