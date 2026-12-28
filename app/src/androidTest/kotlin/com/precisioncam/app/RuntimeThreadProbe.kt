package com.precisioncam.app

import android.os.Bundle
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

/** Test APK only: fixed roles + code frames, never thread IDs, arguments, paths or media. */
internal class RuntimeThreadProbe(private val caseName: String) : AutoCloseable {
    private val instrument = InstrumentationRegistry.getInstrumentation()
    private val testThread = Thread.currentThread()
    private val active = AtomicBoolean(true)
    @Volatile private var phase = "ENTRY"
    private val watcher = Thread({
        try {
            while (active.get()) {
                Thread.sleep(15_000)
                if (!active.get()) break
                val selected = mutableListOf("MAIN" to Looper.getMainLooper().thread, "TEST" to testThread)
                Thread.getAllStackTraces().keys.firstOrNull { it.name == "OwnedVideoThumbnail" }?.let { selected += "THUMBNAIL" to it }
                val threads = JSONArray()
                selected.forEach { (role, thread) ->
                    val frames = thread.stackTrace.take(12).map { frame ->
                        val value = frame.className + "#" + frame.methodName
                        if (value.length <= 240 && value.matches(Regex("(?:android|androidx|com\\.precisioncam|kotlin|kotlinx|java|dalvik)\\.[A-Za-z0-9_.$]+#[A-Za-z0-9_$<>-]+"))) value else "OTHER"
                    }
                    threads.put(JSONObject().put("role", role).put("state", thread.state.name).put("frames", JSONArray(frames)))
                }
                if (active.get()) instrument.sendStatus(2, Bundle().apply { putString("p25_thread_probe", JSONObject().put("case", caseName).put("phase", phase).put("threads", threads).toString()) })
            }
        } catch (_: InterruptedException) { /* bounded test cleanup */ }
    }, "TestOnlyRuntimeProbe").apply { isDaemon = true; start() }
    fun step(value: String) {
        check(value in setOf("ENTRY","PHOTO_BASELINE","VIDEO_BIND","START","ZOOM","FOCUS","TURN","PAUSE","RESUME","STOP","INSPECT","COMPOSITION","FRAME_DECODE","PENDING_QUERY","SWITCH","REOPEN","PHOTO_RETURN","SECOND_VIDEO","CLEANUP"))
        phase = value
        instrument.sendStatus(2, Bundle().apply { putString("p25_video_step", value) })
    }
    override fun close() { active.set(false); watcher.interrupt(); watcher.join(100) }
}
