package com.precisioncam.core.camera

import com.precisioncam.core.device.*
import com.precisioncam.core.performance.ThermalState
import java.util.Collections

enum class HighResolutionSource { NORMAL_CAMERA2, SLOW_CAMERA2 }
data class HighResolutionCandidate(val generation: SessionGeneration, val dimensions: PhotoDimensions, val source: HighResolutionSource)
enum class HighResolutionBlock {
    NO_CANDIDATE, STALE_GENERATION, PERMISSION, NO_FILE_CAPTURE_ADAPTER, SESSION_UNVERIFIED,
    UNQUALIFIED_RESOURCES, FILE_LIMIT, MEMORY, DISK, THERMAL_UNKNOWN, THERMAL, DEADLINE, RECORDING, CANCELLED,
}
data class HighResolutionBudget(val availableMemoryBytes: Long, val availableDiskBytes: Long,
    val remainingMillis: Long, val thermal: ThermalState, val recording: Boolean = false) {
    init { require(availableMemoryBytes >= 0 && availableDiskBytes >= 0 && remainingMillis >= 0) }
}
/** Trusted workload evidence, never populated from imported diagnostics or a RAM/chipset tier. */
class HighResolutionQualification(val cameraId: String, val dimensions: PhotoDimensions, val routeVersion: String,
    val origin: EvidenceOrigin, val physicallyMeasured: Boolean, val peakMemoryBytes: Long,
    val fileUpperBoundBytes: Long, val p95CaptureMillis: Long, thermal: Set<ThermalState>) {
    val thermal: Set<ThermalState> = Collections.unmodifiableSet(LinkedHashSet(thermal))
    init { require(cameraId.isNotBlank() && routeVersion.isNotBlank() && peakMemoryBytes > 0 && fileUpperBoundBytes > 0 && p95CaptureMillis > 0) }
}
data class HighResolutionDecision(val candidate: HighResolutionCandidate?, val blockers: Set<HighResolutionBlock>) {
    /** Admission plan only; does not execute a rebind, shutter or publication. */
    val admitted: Boolean get() = candidate != null && blockers.isEmpty()
}

/** CameraX normal/slow exploration only. Maximum-sensor-mode maps need a different Camera2 adapter. */
object HighResolutionPolicy {
    const val MAX_LAB_FILE_BYTES = 128L * 1024 * 1024
    const val DISK_RESERVE_BYTES = 16L * 1024 * 1024
    const val ROUTE_VERSION = "camerax-file-v1"
    fun candidate(inventory: JpegResolutionInventory?, current: SessionGeneration): HighResolutionCandidate? {
        if (inventory?.generation != current) return null
        return (inventory.normal.map { it to HighResolutionSource.NORMAL_CAMERA2 } +
            inventory.slowHighResolution.orEmpty().map { it to HighResolutionSource.SLOW_CAMERA2 })
            .distinctBy { it.first }.filter { it.first.pixels > JpegCapturePolicy.MAX_PIXELS }
            .sortedWith(compareByDescending<Pair<PhotoDimensions, HighResolutionSource>> { it.first.isFourThree }
                .thenBy { it.first.pixels }).firstOrNull()?.let { HighResolutionCandidate(current, it.first, it.second) }
    }
    fun assess(candidate: HighResolutionCandidate?, current: SessionGeneration, camera: CameraCapabilities?,
        session: SessionConfiguration?, budget: HighResolutionBudget, qualification: HighResolutionQualification?,
        fileCaptureAdapterImplemented: Boolean, permission: Boolean, cancelled: Boolean = false): HighResolutionDecision {
        val reasons = mutableSetOf<HighResolutionBlock>()
        if (candidate == null || candidate.dimensions.pixels <= JpegCapturePolicy.MAX_PIXELS) reasons += HighResolutionBlock.NO_CANDIDATE
        if (candidate != null && candidate.generation != current || camera?.generation != current) reasons += HighResolutionBlock.STALE_GENERATION
        if (!permission) reasons += HighResolutionBlock.PERMISSION
        if (!fileCaptureAdapterImplemented) reasons += HighResolutionBlock.NO_FILE_CAPTURE_ADAPTER
        if (cancelled) reasons += HighResolutionBlock.CANCELLED
        if (budget.recording) reasons += HighResolutionBlock.RECORDING
        val streams = session?.streams.orEmpty()
        if (session == null || camera?.sessionFor(session, current) == null || session.settings != SessionSettings() ||
            streams.size != 2 || streams.any { it.physicalCameraId != null } ||
            streams.count { it.role == StreamRole.PREVIEW && it.format == OutputFormat.PRIVATE_PREVIEW } != 1 ||
            streams.count { it.role == StreamRole.STILL && it.format == OutputFormat.JPEG &&
                it.width == candidate?.dimensions?.width && it.height == candidate.dimensions.height } != 1)
            reasons += HighResolutionBlock.SESSION_UNVERIFIED
        if (qualification == null || qualification.origin != EvidenceOrigin.DEVICE_OBSERVATION || !qualification.physicallyMeasured ||
            qualification.cameraId != current.cameraId || qualification.dimensions != candidate?.dimensions || qualification.routeVersion != ROUTE_VERSION)
            reasons += HighResolutionBlock.UNQUALIFIED_RESOURCES
        if (qualification != null) {
            if (qualification.fileUpperBoundBytes > MAX_LAB_FILE_BYTES) reasons += HighResolutionBlock.FILE_LIMIT
            if (qualification.peakMemoryBytes > budget.availableMemoryBytes) reasons += HighResolutionBlock.MEMORY
            // Original, derived, EXIF temporary and publication; reserve independently. No multiplication/sum overflow.
            var disk = budget.availableDiskBytes
            for (size in listOf(DISK_RESERVE_BYTES) + List(4) { qualification.fileUpperBoundBytes }) {
                if (size > disk) { reasons += HighResolutionBlock.DISK; break }; disk -= size
            }
            if (qualification.p95CaptureMillis > budget.remainingMillis) reasons += HighResolutionBlock.DEADLINE
        }
        when (budget.thermal) {
            ThermalState.UNKNOWN -> reasons += HighResolutionBlock.THERMAL_UNKNOWN
            ThermalState.SEVERE, ThermalState.CRITICAL -> reasons += HighResolutionBlock.THERMAL
            else -> if (budget.thermal !in qualification?.thermal.orEmpty()) reasons += HighResolutionBlock.THERMAL
        }
        return HighResolutionDecision(candidate, Collections.unmodifiableSet(LinkedHashSet(reasons)))
    }
}
