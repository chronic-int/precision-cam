package com.precisioncam.core.device

enum class Support { UNKNOWN, UNSUPPORTED, ADVERTISED, VERIFIED }
enum class Facing { FRONT, BACK, EXTERNAL, UNKNOWN }
enum class HardwareLevel { LEGACY, LIMITED, FULL, LEVEL_3, EXTERNAL, UNKNOWN }
enum class Feature { RAW, MANUAL_EXPOSURE, MANUAL_FOCUS, FLASH, STABILIZATION, HIGH_SPEED, HDR_EXTENSION, NIGHT_EXTENSION, PORTRAIT_EXTENSION }
enum class OutputFormat { PRIVATE_PREVIEW, JPEG, YUV_420_888, RAW_SENSOR }

/** VERIFIED means this exact configuration bound successfully; it is not a quality certification. */
data class CapabilityEvidence(val support: Support, val source: String) {
    init { require(source.isNotBlank()) }
}

data class StreamSpec(val format: OutputFormat, val width: Int, val height: Int) {
    init { require(width > 0 && height > 0) }
}

data class SessionCombination(
    val streams: Set<StreamSpec>,
    val evidence: CapabilityEvidence,
) {
    init {
        require(streams.isNotEmpty())
        require(streams.count { it.format == OutputFormat.PRIVATE_PREVIEW } <= 1)
    }

    fun isVerifiedStillSession(format: OutputFormat): Boolean =
        evidence.support == Support.VERIFIED &&
            streams.size == 2 &&
            streams.any { it.format == OutputFormat.PRIVATE_PREVIEW } &&
            streams.any { it.format == format }
}

data class VideoProfile(
    val width: Int,
    val height: Int,
    val framesPerSecond: Int,
    val mimeType: String,
    val dynamicRange: String,
    val stabilizationEnabled: Boolean,
    val evidence: CapabilityEvidence,
) {
    init {
        require(width > 0 && height > 0 && framesPerSecond > 0)
        require(mimeType.isNotBlank() && dynamicRange.isNotBlank())
    }
}

/** One report per accessible camera ID; never inherit rear-camera features onto front/physical IDs. */
data class CameraCapabilities(
    val cameraId: String,
    val facing: Facing,
    val hardwareLevel: HardwareLevel,
    val physicalCameraIds: Set<String> = emptySet(),
    val features: Map<Feature, CapabilityEvidence> = emptyMap(),
    val sessions: List<SessionCombination> = emptyList(),
    val videoProfiles: List<VideoProfile> = emptyList(),
) {
    init { require(cameraId.isNotBlank()) }

    fun supports(feature: Feature): Boolean = features[feature]?.support == Support.VERIFIED
    fun stillSession(format: OutputFormat): SessionCombination? =
        sessions.firstOrNull { it.isVerifiedStillSession(format) }
}

interface CapabilityProbe {
    /** Requires permission at the adapter boundary. Unavailable keys remain UNKNOWN. */
    suspend fun inspect(): List<CameraCapabilities>
}
