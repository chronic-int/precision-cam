package com.precisioncam.app.camera

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.precisioncam.core.performance.ThermalState
import com.precisioncam.core.performance.WorkloadBudget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Observes OS thermal telemetry on API 29+ via PowerManager.
 * On API 23-28 where thermal status API is absent, truthfully reports ThermalState.UNKNOWN.
 */
class ThermalMonitor(private val context: Context) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

    private val _thermalState = MutableStateFlow(readCurrentThermalState())
    val thermalState: StateFlow<ThermalState> = _thermalState.asStateFlow()

    private var registeredListener: PowerManager.OnThermalStatusChangedListener? = null

    fun start() {
        _thermalState.value = readCurrentThermalState()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null && registeredListener == null) {
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                _thermalState.value = mapPowerThermalStatus(status)
            }
            try {
                powerManager.addThermalStatusListener(listener)
                registeredListener = listener
            } catch (_: SecurityException) {
                _thermalState.value = ThermalState.UNKNOWN
            } catch (_: IllegalArgumentException) {
                _thermalState.value = ThermalState.UNKNOWN
            }
        }
    }

    fun stop() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            registeredListener?.let { listener ->
                try {
                    powerManager.removeThermalStatusListener(listener)
                } catch (_: IllegalArgumentException) {
                    // Already removed
                }
            }
            registeredListener = null
        }
    }

    fun buildWorkloadBudget(recordingActive: Boolean): WorkloadBudget {
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        // Reserve 75% of available memory for OS/camera HAL/encoder; cap incremental processing budget at 128 MB.
        val incrementalMemBytes = if (memInfo.availMem > 0L) {
            (memInfo.availMem / 4L).coerceIn(16L * 1024L * 1024L, 128L * 1024L * 1024L)
        } else {
            32L * 1024L * 1024L
        }
        return WorkloadBudget(
            processingMemoryBytes = incrementalMemBytes,
            maxPhotoFrames = if (memInfo.lowMemory) 1 else 6,
            maxProcessingMillis = 2_500L,
            thermalState = _thermalState.value,
            recordingActive = recordingActive,
        )
    }

    private fun readCurrentThermalState(): ThermalState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || powerManager == null) {
            return ThermalState.UNKNOWN
        }
        return try {
            mapPowerThermalStatus(powerManager.currentThermalStatus)
        } catch (_: Exception) {
            ThermalState.UNKNOWN
        }
    }

    private fun mapPowerThermalStatus(status: Int): ThermalState = when (status) {
        PowerManager.THERMAL_STATUS_NONE -> ThermalState.NOMINAL
        PowerManager.THERMAL_STATUS_LIGHT -> ThermalState.LIGHT
        PowerManager.THERMAL_STATUS_MODERATE -> ThermalState.MODERATE
        PowerManager.THERMAL_STATUS_SEVERE -> ThermalState.SEVERE
        PowerManager.THERMAL_STATUS_CRITICAL,
        PowerManager.THERMAL_STATUS_EMERGENCY,
        PowerManager.THERMAL_STATUS_SHUTDOWN,
        -> ThermalState.CRITICAL
        else -> ThermalState.UNKNOWN
    }
}
