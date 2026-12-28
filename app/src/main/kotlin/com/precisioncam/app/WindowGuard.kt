package com.precisioncam.app

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.View
import android.view.ViewTreeObserver
import com.precisioncam.core.camera.WindowPulse

/**
 * Brings a frozen window back. On a very busy phone Android's renderer can wait too long for a buffer; it then lets go of the window's
 * surface and nobody asks for a new one. The app keeps running behind a picture that never changes, and the camera waits for a viewfinder
 * that is never drawn. Setting the window's attributes, even to what they are, makes Android give it a surface again. Since Android 13
 * a window that keeps its place and size is not asked about that any more, and only one that was hidden and is shown again gets a new surface.
 */
internal class WindowGuard(private val activity: Activity) {
    private val handler = Handler(Looper.getMainLooper())
    private val pulse = WindowPulse()
    private var draws = 0L
    private var running = false
    private var tried = -1L
    private var hidden = false
    private val counter = ViewTreeObserver.OnDrawListener { draws++ }
    private val beat = object : Runnable { override fun run() {
        if (!running) return
        val root = activity.window.decorView
        if (pulse.beat(root.isDirty, draws)) {
            // The gentle way first, where it can work. If nothing was drawn since, it did not.
            if (Build.VERSION.SDK_INT >= 33 || tried == draws) renew(root) else activity.window.attributes = activity.window.attributes
            tried = draws
        }
        handler.postDelayed(this, BEAT_MILLIS)
    } }
    /** Hidden for one whole frame. Nobody sees that: the picture on the screen stands still anyway. */
    private fun renew(root: View) {
        if (hidden || root.visibility != View.VISIBLE) return
        hidden = true; root.visibility = View.INVISIBLE
        val frames = Choreographer.getInstance(); frames.postFrameCallback { frames.postFrameCallback { shown() } }
    }
    private fun shown() { if (!hidden) return; hidden = false; if (!activity.isFinishing) activity.window.decorView.visibility = View.VISIBLE }
    fun start() {
        if (running) return
        running = true; tried = -1; pulse.reset(); activity.window.decorView.viewTreeObserver.addOnDrawListener(counter)
        handler.postDelayed(beat, BEAT_MILLIS)
    }
    fun stop() {
        if (!running) return
        running = false; shown(); handler.removeCallbacks(beat); activity.window.decorView.viewTreeObserver.removeOnDrawListener(counter)
    }
    private companion object { const val BEAT_MILLIS = 1_000L }
}
