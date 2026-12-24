package com.precisioncam.app

import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Gives the main looper a chance to go idle without requiring it.
 *
 * A live viewfinder and the recording pulse draw continuously, so on a software renderer the
 * looper may have no idle gap for tens of seconds and `waitForIdleSync` has no limit of its own.
 * This is never evidence: every caller must still observe the actual UI or runtime state. */
internal object UiSettle {
    private const val LIMIT_SECONDS = 2L
    fun briefly() {
        val idle = CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().waitForIdle { idle.countDown() }
        idle.await(LIMIT_SECONDS, TimeUnit.SECONDS)
    }
}
