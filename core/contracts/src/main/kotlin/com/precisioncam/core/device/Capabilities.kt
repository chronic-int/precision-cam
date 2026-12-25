package com.precisioncam.core.device

import java.util.Collections

enum class Support { UNKNOWN, UNSUPPORTED, ADVERTISED, VERIFIED }
enum class EvidenceOrigin { SYNTHETIC, DEVICE_OBSERVATION }
enum class Facing { FRONT, BACK, EXTERNAL, UNKNOWN }
enum class HardwareLevel { LEGACY, LIMITED, FULL, LEVEL_3, EXTERNAL, UNKNOWN }
enum class Feature { RAW, MANUAL_EXPOSURE, MANUAL_FOCUS, FLASH, STABILIZATION, HIGH_SPEED, HDR_EXTENSION, NIGHT_EXTENSION, PORTRAIT_EXTENSION }
enum class OutputFormat { PRIVATE_PREVIEW, PRIVATE_ENCODER, JPEG, YUV_420_888, RAW_SENSOR }
enum class StreamRole { PREVIEW, STILL, ANALYSIS, VIDEO }
enum class DynamicRange { SDR, HLG10, HDR10 }
enum class ExtensionMode { NONE, HDR, NIGHT, PORTRAIT }
enum class SensorMode { DEFAULT, MAXIMUM_RESOLUTION }
enum class InvalidationReason { PERMISSION_LOST, DISCONNECTED, SURFACE_RECREATED, CAMERA_SWITCH, CONFIGURATION_CHANGED, SOFTWARE_CHANGED, BIND_FAILED }

/** Process nonce prevents a persisted generation from becoming current after process restart. */
data class SessionGeneration(val cameraId: String, val processNonce: String, val number: Long) {
    init { require(cameraId.isNotBlank() && processNonce.isNotBlank() && number >= 0) }
    fun invalidate(reason: InvalidationReason): InvalidatedGeneration {
        check(number < Long.MAX_VALUE) { "Generation exhausted; start a new process nonce" }
        return InvalidatedGeneration(copy(number = number + 1), reason)
    }
}
data class InvalidatedGeneration(val current: SessionGeneration, val reason: InvalidationReason)

/** Only a trusted live probe may assert DEVICE_OBSERVATION; imported reports are never proofs. */
data class CapabilityEvidence(
    val support: Support,
    val source: String,
    val origin: EvidenceOrigin = EvidenceOrigin.SYNTHETIC,
    val generation: SessionGeneration? = null,
) {
    init { require(source.isNotBlank()) }
    fun isVerifiedFor(current: SessionGeneration): Boolean =
        support == Support.VERIFIED && origin == EvidenceOrigin.DEVICE_OBSERVATION && generation == current
}

data class StreamSpec(
    val format: OutputFormat, val width: Int, val height: Int, val role: StreamRole,
    val physicalCameraId: String? = null,
) {
    init {
        require(width > 0 && height > 0)
        require(physicalCameraId == null || physicalCameraId.isNotBlank())
    }
}
data class FrameRateRange(val min: Int, val max: Int) {
    init { require(min > 0 && max >= min) }
}
data class SessionSettings(
    val frameRate: FrameRateRange? = null,
    val dynamicRange: DynamicRange = DynamicRange.SDR,
    val stabilization: Boolean = false,
    val extension: ExtensionMode = ExtensionMode.NONE,
    val highSpeed: Boolean = false,
    val sensorMode: SensorMode = SensorMode.DEFAULT,
)

/** Immutable snapshot: a caller-owned set cannot mutate the configuration after verification. */
class SessionConfiguration(streams: Set<StreamSpec>, val settings: SessionSettings = SessionSettings()) {
    val streams: Set<StreamSpec> = Collections.unmodifiableSet(LinkedHashSet(streams))
    init {
        require(this.streams.isNotEmpty())
        require(this.streams.count { it.role == StreamRole.PREVIEW } <= 1)
    }
    override fun equals(other: Any?): Boolean = other is SessionConfiguration && streams == other.streams && settings == other.settings
    override fun hashCode(): Int = 31 * streams.hashCode() + settings.hashCode()
    fun isBaselineStill(format: OutputFormat): Boolean =
        streams.size == 2 && settings.dynamicRange == DynamicRange.SDR && settings.extension == ExtensionMode.NONE &&
            !settings.highSpeed && settings.sensorMode == SensorMode.DEFAULT &&
            streams.any { it.role == StreamRole.PREVIEW && it.format == OutputFormat.PRIVATE_PREVIEW } &&
            streams.any { it.role == StreamRole.STILL && it.format == format && it.physicalCameraId == null }
}

/** Verification retains its own exact configuration; a copied combination cannot extend that proof. */
data class SessionVerification(val configuration: SessionConfiguration, val evidence: CapabilityEvidence)
data class SessionCombination(val configuration: SessionConfiguration, val verification: SessionVerification? = null) {
    fun isVerifiedFor(requested: SessionConfiguration, current: SessionGeneration): Boolean {
        val proof = verification ?: return false
        return configuration == requested && proof.configuration == requested && proof.evidence.isVerifiedFor(current)
    }
}
data class VideoProfile(
    val configuration: SessionConfiguration, val framesPerSecond: Int, val mimeType: String,
    val verification: SessionVerification? = null,
) {
    init { require(framesPerSecond > 0 && mimeType.isNotBlank()) }
}

data class CameraCapabilities(
    val cameraId: String, val facing: Facing, val hardwareLevel: HardwareLevel,
    val generation: SessionGeneration,
    val physicalCameraIds: Set<String> = emptySet(),
    val features: Map<Feature, CapabilityEvidence> = emptyMap(),
    val sessions: List<SessionCombination> = emptyList(),
    val videoProfiles: List<VideoProfile> = emptyList(),
    val controls: ControlCapabilities = ControlCapabilities(),
) {
    init { require(cameraId.isNotBlank() && generation.cameraId == cameraId) }
    /** The phone says that it has this. That it works is only known once it did. */
    fun advertises(feature: Feature): Boolean = features[feature]?.support.let { it == Support.ADVERTISED || it == Support.VERIFIED }
    fun supports(feature: Feature, current: SessionGeneration): Boolean =
        generation == current && features[feature]?.isVerifiedFor(current) == true
    fun sessionFor(requested: SessionConfiguration, current: SessionGeneration): SessionCombination? =
        if (generation != current) null else sessions.firstOrNull { it.isVerifiedFor(requested, current) }
    /** Multi-output callers supply an exact configuration to sessionFor instead. */
    fun baselineStillSession(format: OutputFormat, current: SessionGeneration): SessionCombination? =
        if (generation != current) null else sessions.firstOrNull {
            it.configuration.isBaselineStill(format) && it.isVerifiedFor(it.configuration, current)
        }
}
interface CapabilityProbe {
    /** No Android adapter exists in P0. Never import diagnostic/test reports as live observations. */
    suspend fun inspect(generation: SessionGeneration): CameraCapabilities
}
