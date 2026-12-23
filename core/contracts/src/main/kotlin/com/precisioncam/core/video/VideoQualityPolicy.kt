package com.precisioncam.core.video

import com.precisioncam.core.performance.ThermalState

enum class RecordingQuality { SD, HD, FHD, QHD, UHD }
enum class QualitySelectionReason { BALANCED_CANDIDATE, RESOURCE_FALLBACK, EXPLICIT, REQUEST_UNAVAILABLE, NO_SAFE_CANDIDATE }
data class QualitySelection(val selected: RecordingQuality?, val eligible: List<RecordingQuality>, val reason: QualitySelectionReason)

/** Advertised encoder profiles are candidates. Binding/capture evidence is acquired separately. */
object VideoQualityPolicy {
    fun select(advertised: Set<RecordingQuality>, requested: RecordingQuality?, thermal: ThermalState,
        managedHeadroom: Long): QualitySelection {
        val constrained = thermal in setOf(ThermalState.UNKNOWN, ThermalState.MODERATE) || managedHeadroom < 48L * 1024 * 1024
        val eligible = RecordingQuality.entries.filter { it in advertised && when {
            thermal in setOf(ThermalState.SEVERE, ThermalState.CRITICAL) || managedHeadroom < 16L * 1024 * 1024 -> false
            constrained -> it in setOf(RecordingQuality.SD, RecordingQuality.HD)
            it in setOf(RecordingQuality.QHD, RecordingQuality.UHD) -> managedHeadroom >= 96L * 1024 * 1024
            else -> true
        } }
        val balanced = listOf(RecordingQuality.FHD, RecordingQuality.HD, RecordingQuality.SD).firstOrNull { it in eligible }
        // Do not automatically choose an ultra-high profile if it is the only advertised choice.
        val choice = requested?.takeIf { it in eligible } ?: balanced
        return QualitySelection(choice, eligible, when {
            choice == null -> QualitySelectionReason.NO_SAFE_CANDIDATE
            requested == choice -> QualitySelectionReason.EXPLICIT
            requested != null -> QualitySelectionReason.REQUEST_UNAVAILABLE
            constrained -> QualitySelectionReason.RESOURCE_FALLBACK
            else -> QualitySelectionReason.BALANCED_CANDIDATE
        })
    }
}
