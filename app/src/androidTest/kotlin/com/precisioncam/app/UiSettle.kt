package com.precisioncam.app

import android.app.UiAutomation
import android.view.accessibility.AccessibilityNodeInfo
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
    /** What the main thread says between two frames. `ActivityScenario.onActivity` waits for an idle looper first, and a whole series of photos passes meanwhile on a slow phone. */
    fun <T> between(work: () -> T): T {
        val task = java.util.concurrent.FutureTask(work); android.os.Handler(android.os.Looper.getMainLooper()).post(task); return try { task.get(20, TimeUnit.SECONDS) } catch (error: java.util.concurrent.ExecutionException) { throw error.cause ?: error }
    }
    /** What the camera says now, however busy the screen is. An idle wait inside a reading would use up the whole time a test allows for the state itself. */
    fun camera(scenario: androidx.test.core.app.ActivityScenario<MainActivity>): com.precisioncam.app.camera.CameraUiState = act(scenario) { controller(it).ui }
    /** Does something with the living activity between two frames, without the idle wait of `onActivity`. */
    fun <T> act(scenario: androidx.test.core.app.ActivityScenario<MainActivity>, work: (MainActivity) -> T): T {
        val said = between { living<MainActivity>()?.let { listOf(work(it)) } }
        if (said != null) return said.single()
        var value: List<T>? = null; scenario.onActivity { value = listOf(work(it)) }; return value!!.single()
    }
    private fun controller(activity: MainActivity) = androidx.lifecycle.ViewModelProvider(activity)[CameraViewModel::class.java].camera
    /** The living activity of this kind, asked on the main thread. */
    inline fun <reified A : android.app.Activity> living(): A? { val monitor = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
        return androidx.test.runner.lifecycle.Stage.entries.filter { it != androidx.test.runner.lifecycle.Stage.DESTROYED && it != androidx.test.runner.lifecycle.Stage.PRE_ON_CREATE }.flatMap { monitor.getActivitiesInStage(it) }.filterIsInstance<A>().firstOrNull() }
}

/** Current nodes of the active window, breadth first.
 *
 * Queries the live provider, not UiAutomation's cached pre-click nodes. Re-applying the service info
 * clears that cache once per query, so nodes arrive in prefetched batches. Refreshing every node
 * separately cost one main-thread round trip each while the viewfinder was drawing. */
internal fun UiAutomation.liveNodes(): List<AccessibilityNodeInfo> {
    val queue = java.util.ArrayDeque<AccessibilityNodeInfo>(); val result = mutableListOf<AccessibilityNodeInfo>()
    serviceInfo = serviceInfo
    rootInActiveWindow?.let(queue::add)
    while (queue.isNotEmpty()) {
        val node = queue.removeFirst()
        result += node; repeat(node.childCount) { node.getChild(it)?.let(queue::add) }
    }
    return result
}
