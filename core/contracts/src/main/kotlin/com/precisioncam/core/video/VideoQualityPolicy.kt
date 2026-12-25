package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState

enum class RecordingQuality { SD, HD, FHD, QHD, UHD }
enum class QualitySelectionReason { BALANCED_CANDIDATE, RESOURCE_FALLBACK, EXPLICIT, REQUEST_UNAVAILABLE, NO_SAFE_CANDIDATE }
data class QualitySelection(val selected: RecordingQuality?, val eligible: List<RecordingQuality>, val reason: QualitySelectionReason)

/** Advertised encoder profiles are candidates. Binding/capture evidence is acquired separately. */
object VideoQualityPolicy {
    /** Prefers profiles that have not failed to bind. A failed bind (a stalled camera, for example) does not
     * prove a profile unusable, so earlier failures never leave the session without its last safe profile.
     * Resource limits always apply, and callers keep their own bound on automatic retries. */
    fun selectAvoiding(failed: Set<RecordingQuality>, advertised: Set<RecordingQuality>, requested: RecordingQuality?,
        thermal: ThermalState, managedHeadroom: Long): QualitySelection {
        val alternative = select(advertised - failed, requested, thermal, managedHeadroom)
        return if (alternative.selected != null || failed.isEmpty()) alternative else select(advertised, requested, thermal, managedHeadroom)
    }
    fun select(advertised: Set<RecordingQuality>, requested: RecordingQuality?, thermal: ThermalState,
        managedHeadroom: Long): QualitySelection {
        // Frames go from the camera to the encoder without passing through the app's memory; the thresholds only keep the app itself alive.
        val short = managedHeadroom < 48L * 1024 * 1024
        val constrained = short || thermal in setOf(ThermalState.UNKNOWN, ThermalState.MODERATE)
        val eligible = RecordingQuality.entries.filter { it in advertised && when {
            thermal in setOf(ThermalState.SEVERE, ThermalState.CRITICAL) || managedHeadroom < 16L * 1024 * 1024 -> false
            short -> it in setOf(RecordingQuality.SD, RecordingQuality.HD)
            constrained -> it <= RecordingQuality.FHD
            it in setOf(RecordingQuality.QHD, RecordingQuality.UHD) -> managedHeadroom >= 96L * 1024 * 1024
            else -> true
        } }
        val choice = requested?.takeIf { it in eligible } ?: eligible.maxOrNull()
        return QualitySelection(choice, eligible, when {
            choice == null -> QualitySelectionReason.NO_SAFE_CANDIDATE
            requested == choice -> QualitySelectionReason.EXPLICIT
            requested != null -> QualitySelectionReason.REQUEST_UNAVAILABLE
            constrained -> QualitySelectionReason.RESOURCE_FALLBACK
            else -> QualitySelectionReason.BALANCED_CANDIDATE
        })
    }
}
