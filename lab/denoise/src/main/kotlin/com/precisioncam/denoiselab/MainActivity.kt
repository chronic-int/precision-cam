package com.precisioncam.denoiselab

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Explicit opt-in and run; no automatic inference, user media or external input. */
class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val cancel = AtomicBoolean(false)
    private val main = Handler(Looper.getMainLooper())
    private var enabled = false; private var busy = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(padding, padding, padding, padding) }
        root.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(padding + insets.systemWindowInsetLeft, padding + insets.systemWindowInsetTop,
                padding + insets.systemWindowInsetRight, padding + insets.systemWindowInsetBottom)
            insets
        }
        val status = TextView(this).apply { id = R.id.denoise_status; text = getString(R.string.disclosure, BuildConfig.VERSION_NAME) }
        val enable = Button(this).apply { id = R.id.denoise_enable; setText(R.string.enable) }
        val run = Button(this).apply { id = R.id.denoise_run; setText(R.string.run); isEnabled = false }
        val stop = Button(this).apply { id = R.id.denoise_cancel; setText(R.string.cancel); isEnabled = false }
        enable.setOnClickListener { enabled = true; enable.isEnabled = false; run.isEnabled = true }
        stop.setOnClickListener { cancel.set(true) }
        run.setOnClickListener {
            if (!enabled || busy) return@setOnClickListener
            busy = true; cancel.set(false); run.isEnabled = false; stop.isEnabled = true; status.setText(R.string.running)
            worker.execute {
                val result = DenoiseLab(applicationContext).run(cancelled = cancel::get)
                main.post { if (!isDestroyed) { busy = false; run.isEnabled = true; stop.isEnabled = false; status.text = result.toString(2) } }
            }
        }
        root.addView(ScrollView(this).apply { addView(status, ViewGroup.LayoutParams(-1, -2)) }, LinearLayout.LayoutParams(-1, 0, 1f))
        for (button in listOf(enable, run, stop)) { button.minHeight = (48 * resources.displayMetrics.density).toInt(); root.addView(button) }
        setContentView(root); root.requestApplyInsets()
    }
    override fun onStop() { cancel.set(true); super.onStop() }
    override fun onDestroy() { cancel.set(true); worker.shutdown(); main.removeCallbacksAndMessages(null); super.onDestroy() }
}
