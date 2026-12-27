package com.precisioncam.app

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.ViewTreeObserver
import com.precisioncam.core.camera.WindowPulse

/**
 * Brings a frozen window back. On a very busy phone Android's renderer can wait too long for a buffer; it then lets go of the window's
 * surface and nobody asks for a new one. The app keeps running behind a picture that never changes, and the camera waits for a viewfinder
 * that is never drawn. Setting the window's attributes, even to what they are, makes Android give it a surface again.
 */
internal class WindowGuard(private val activity: Activity) {
    private val handler = Handler(Looper.getMainLooper())
    private val pulse = WindowPulse()
    private var draws = 0L
    private var running = false
    private val counter = ViewTreeObserver.OnDrawListener { draws++ }
    private val beat = object : Runnable { override fun run() {
        if (!running) return
        val root = activity.window.decorView
        if (pulse.beat(root.isDirty, draws)) activity.window.attributes = activity.window.attributes
        handler.postDelayed(this, BEAT_MILLIS)
    } }
    fun start() {
        if (running) return
        running = true; pulse.reset(); activity.window.decorView.viewTreeObserver.addOnDrawListener(counter)
        handler.postDelayed(beat, BEAT_MILLIS)
    }
    fun stop() {
        if (!running) return
        running = false; handler.removeCallbacks(beat); activity.window.decorView.viewTreeObserver.removeOnDrawListener(counter)
    }
    private companion object { const val BEAT_MILLIS = 1_000L }
}
