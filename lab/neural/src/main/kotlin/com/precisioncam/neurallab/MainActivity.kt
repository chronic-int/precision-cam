package com.precisioncam.neurallab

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

/** No camera/gallery permissions, network, model download, telemetry or automatic inference. */
class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val cancel = AtomicBoolean(false)
    private val main = Handler(Looper.getMainLooper())
    private var enabled = false
    private var busy = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val padding = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(padding, padding, padding, padding) }
        // Keep controls outside the diagnostic scroll. Insets are applied to the entire root.
        column.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(padding + insets.systemWindowInsetLeft, padding + insets.systemWindowInsetTop,
                padding + insets.systemWindowInsetRight, padding + insets.systemWindowInsetBottom)
            insets
        }
        val controls = mutableListOf<Button>()
        val cancelButton = Button(this).apply { id = R.id.lab_cancel; setText(R.string.cancel_control); isEnabled = false; setOnClickListener { cancel.set(true) } }
        val status = TextView(this).apply { id = R.id.lab_status; text = getString(R.string.disclosure, BuildConfig.VERSION_NAME) }
        val enable = Button(this).apply { id = R.id.lab_enable; text = getString(R.string.enable_controls); minHeight = (48 * resources.displayMetrics.density).toInt() }
        enable.setOnClickListener { enabled = true; enable.isEnabled = false; controls.forEach { it.isEnabled = true }; status.setText(R.string.enabled_disclosure) }
        column.addView(ScrollView(this).apply { addView(status, ViewGroup.LayoutParams(-1, -2)) }, LinearLayout.LayoutParams(-1, 0, 1f))
        column.addView(enable)
        for (control in Control.entries) {
            val button = Button(this).apply { id = if (control == Control.IDENTITY) R.id.lab_run_identity else R.id.lab_run_gaussian; setText(if (control == Control.IDENTITY) R.string.run_identity else R.string.run_gaussian); isEnabled = false; minHeight = (48 * resources.displayMetrics.density).toInt() }
            button.setOnClickListener {
                if (!enabled || busy) return@setOnClickListener
                busy = true; cancel.set(false); controls.forEach { it.isEnabled = false }; cancelButton.isEnabled = true; status.setText(R.string.running)
                worker.execute {
                    val report = CpuControlLab(applicationContext).run(control, cancelled = cancel::get)
                    main.post { if (!isDestroyed) { busy = false; controls.forEach { it.isEnabled = enabled }; cancelButton.isEnabled = false; status.text = report.toString(2) } }
                }
            }
            controls += button; column.addView(button)
        }
        column.addView(cancelButton)
        setContentView(column); column.requestApplyInsets()
    }
    override fun onDestroy() { cancel.set(true); worker.shutdown(); main.removeCallbacksAndMessages(null); super.onDestroy() }
}
