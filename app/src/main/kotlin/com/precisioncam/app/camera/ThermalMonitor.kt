package com.precisioncam.app.camera

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.edit
import com.precisioncam.core.camera.ThermalRecoveryGate
import com.precisioncam.core.performance.ThermalState

/** Live OS status, a persisted critical latch and conservative observed baseline recovery. */
class ThermalMonitor(context: Context, private val observed: (ThermalState, Boolean, Boolean) -> Unit) {
    private val preferences = context.getSharedPreferences("runtime-safety", Context.MODE_PRIVATE)
    private val gate = ThermalRecoveryGate(preferences.getBoolean("thermal-blocked", false))
    private val power = context.getSystemService(PowerManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var foreground = false
    private var closed = false
    private val listener = if (Build.VERSION.SDK_INT >= 29) PowerManager.OnThermalStatusChangedListener { sample() } else null
    private val tick = object : Runnable {
        override fun run() { if (!closed && foreground) { sample(); handler.postDelayed(this, 1_000) } }
    }
    fun start() {
        if (Build.VERSION.SDK_INT >= 29) listener?.let { value -> runCatching { power.addThermalStatusListener(value) } }
        sample()
    }
    fun foreground(value: Boolean) {
        foreground = value; handler.removeCallbacks(tick); sample()
        if (value) handler.postDelayed(tick, 1_000)
    }
    private fun sample() {
        if (closed) return
        val state = now(power)
        val recovered = gate.observe(state, SystemClock.elapsedRealtime(), foreground)
        // Deliberate synchronous safety latch: do not lose a critical block on immediate process death.
        if (preferences.getBoolean("thermal-blocked", false) != gate.blocked) preferences.edit(commit = true) { putBoolean("thermal-blocked", gate.blocked) }
        observed(state, gate.blocked, recovered)
    }
    fun close() {
        closed = true
        handler.removeCallbacks(tick)
        if (Build.VERSION.SDK_INT >= 29) listener?.let { value -> runCatching { power.removeThermalStatusListener(value) } }
    }
    companion object {
        /** What Android says at this moment, also without a camera or a screen. */
        fun now(power: PowerManager?): ThermalState = if (Build.VERSION.SDK_INT >= 29 && power != null) runCatching {
            when (power.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> ThermalState.NOMINAL
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalState.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalState.MODERATE
                PowerManager.THERMAL_STATUS_SEVERE -> ThermalState.SEVERE
                PowerManager.THERMAL_STATUS_CRITICAL, PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalState.CRITICAL
                else -> ThermalState.UNKNOWN
            }
        }.getOrDefault(ThermalState.UNKNOWN) else ThermalState.UNKNOWN
    }
}
