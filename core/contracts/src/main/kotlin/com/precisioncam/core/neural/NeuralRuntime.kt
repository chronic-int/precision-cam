package com.precisioncam.core.neural

enum class Accelerator { CPU, GPU, NPU }

data class RuntimeQualification(
    val modelSha256: String,
    val runtimeVersion: String,
    val accelerator: Accelerator,
    val driverFingerprint: String,
    val correctnessPassed: Boolean,
    val p95LatencyMillis: Long,
    val peakMemoryBytes: Long,
)

interface NeuralRuntime {
    /** A device label or successful delegate creation alone cannot qualify a backend. */
    suspend fun qualify(modelSha256: String, accelerator: Accelerator): RuntimeQualification?
    fun close()
}
