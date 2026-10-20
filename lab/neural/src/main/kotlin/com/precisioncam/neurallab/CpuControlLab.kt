package com.precisioncam.neurallab

import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Looper
import android.os.SystemClock
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max

enum class Control(val asset: String, val hash: String, val strength: Float) {
    IDENTITY("identity", "c2ae61af8b9081ea1707608e8cd4bbffbd733cab4183f8b2e57c6dfaa6597c7a", 0f),
    GAUSSIAN("blur_control", "c6b5543e0841fe5ee10f06fa59b1ed6b9594e335ea22ffe7e642a231fd30ce23", 1f),
}
enum class LabStatus { PASS_CONTROL, WORKER_REQUIRED, UNSUPPORTED_API, MODEL_INTEGRITY, INPUT_LIMIT, MEMORY,
    CANCELLED, DEADLINE, RUNTIME_UNAVAILABLE, ENGINE_FAILURE, REFERENCE_MISMATCH, CLEANUP_FAILED }

/** CPU controls on authored pixels, never a photographic profile or camera adapter. */
class CpuControlLab(private val context: Context) {
    private class Abort(val reason: LabStatus) : RuntimeException()
    fun run(control: Control, width: Int = 37, height: Int = 35, iterations: Int = 3,
        budgetBytes: Long = 32L * 1024 * 1024, deadlineMillis: Long = 5_000,
        cancelled: () -> Boolean = { false }, modelOverride: ByteArray? = null): JSONObject {
        val report = JSONObject().put("schema", 1).put("app_version", BuildConfig.VERSION_NAME)
            .put("android_api", Build.VERSION.SDK_INT).put("control", control.asset).put("model_sha256", control.hash)
            .put("backend", "LiteRT 2.3.0 CompiledModel CPU only, one thread")
            .put("photographic_enhancement", false).put("physical_qualification", false)
        fun early(status: LabStatus) = report.put("status", status.name)
        if (Looper.myLooper() == Looper.getMainLooper()) return early(LabStatus.WORKER_REQUIRED)
        // The separately installable APK's minSdk24 rejects older OS versions before this class loads.
        if (width <= 0 || height <= 0 || width.toLong() * height > 16_384 || iterations !in 1..10) return early(LabStatus.INPUT_LIMIT)
        val cells = width * height * 3
        // Includes small full input/output/reference arrays and tile buffers. Native reserve is NOT measured peak.
        val required = cells.toLong() * 4 * 3 + (34L * 34 + 32L * 32) * 3 * 4 + 4096 + 16L * 1024 * 1024
        if (budgetBytes < required) return early(LabStatus.MEMORY)
        val started = SystemClock.elapsedRealtimeNanos()
        fun checkpoint() {
            if (cancelled()) throw Abort(LabStatus.CANCELLED)
            if (deadlineMillis <= 0 || (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000 >= deadlineMillis) throw Abort(LabStatus.DEADLINE)
        }
        val heap = Runtime.getRuntime()
        fun managed() = heap.totalMemory() - heap.freeMemory()
        report.put("managed_before_bytes", managed()).put("native_before_bytes", Debug.getNativeHeapAllocatedSize())
        var model: CompiledModel? = null
        var inputs: List<TensorBuffer> = emptyList()
        var outputs: List<TensorBuffer> = emptyList()
        var file: File? = null
        var status = LabStatus.ENGINE_FAILURE
        try {
            checkpoint()
            val manifest = context.assets.open("controls/model_manifest.json").bufferedReader().use { JSONObject(it.readText()) }
            val spec = manifest.getJSONObject("models").getJSONObject(control.asset)
            check(spec.getString("sha256") == control.hash && spec.getInt("bytes") == 1000)
            val bytes = modelOverride ?: context.assets.open("controls/${control.asset}.tflite").use { input ->
                val bounded = ByteArray(1001)
                var count = 0
                while (count < bounded.size) { val n = input.read(bounded, count, bounded.size - count); if (n < 0) break; count += n }
                bounded.copyOf(count)
            }
            if (bytes.size != 1000 || MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } != control.hash)
                throw Abort(LabStatus.MODEL_INTEGRITY)
            checkpoint()
            val image = FloatArray(cells) { i ->
                val pixel = i / 3; val x = pixel % width; val y = pixel / width
                when (i % 3) { 0 -> ((x + y) % 2).toFloat(); 1 -> x.toFloat() / max(1, width - 1); else -> y.toFloat() / max(1, height - 1) }
            }
            val reference = FloatArray(cells)
            val weights = floatArrayOf(1f, 2f, 1f)
            for (y in 0 until height) {
                checkpoint()
                for (x in 0 until width) for (c in 0..2) {
                    var value = 0f
                    for (dy in -1..1) for (dx in -1..1) {
                        var weight = control.strength * weights[dy + 1] * weights[dx + 1] / 16f
                        if (dx == 0 && dy == 0) weight += 1 - control.strength
                        value += image[((y + dy).coerceIn(0, height - 1) * width + (x + dx).coerceIn(0, width - 1)) * 3 + c] * weight
                    }
                    reference[(y * width + x) * 3 + c] = value
                }
            }
            file = File.createTempFile("cpu-control-", ".tflite", context.cacheDir)
            file.outputStream().use { it.write(bytes) }
            val initStarted = SystemClock.elapsedRealtimeNanos()
            val options = CompiledModel.Options(Accelerator.CPU).apply { cpuOptions = CompiledModel.CpuOptions(numThreads = 1) }
            model = CompiledModel.create(file.absolutePath, options)
            inputs = model.createInputBuffers(); outputs = model.createOutputBuffers()
            check(inputs.size == 1 && outputs.size == 1)
            report.put("initialization_ms", (SystemClock.elapsedRealtimeNanos() - initStarted) / 1_000_000.0)
            val tile = FloatArray(34 * 34 * 3)
            val output = FloatArray(cells)
            val inference = JSONArray()
            var error = 0f
            var textureChange = 0f
            repeat(iterations) {
                val inferenceStarted = SystemClock.elapsedRealtimeNanos()
                var invokeNanos = 0L
                for (y in 0 until height step 32) for (x in 0 until width step 32) {
                    checkpoint()
                    for (ty in 0 until 34) for (tx in 0 until 34) for (c in 0..2)
                        tile[(ty * 34 + tx) * 3 + c] = image[((y + ty - 1).coerceIn(0, height - 1) * width + (x + tx - 1).coerceIn(0, width - 1)) * 3 + c]
                    inputs.single().writeFloat(tile)
                    val invokeStarted = SystemClock.elapsedRealtimeNanos()
                    model.run(inputs, outputs)
                    invokeNanos += SystemClock.elapsedRealtimeNanos() - invokeStarted
                    checkpoint() // Native invocation is cooperative, not forcibly preempted.
                    val inferred = outputs.single().readFloat()
                    check(inferred.size == 32 * 32 * 3)
                    for (ty in 0 until minOf(32, height - y)) for (tx in 0 until minOf(32, width - x)) for (c in 0..2) {
                        val value = inferred[(ty * 32 + tx) * 3 + c]
                        if (!value.isFinite() || value < -0.00001f || value > 1.00001f) throw Abort(LabStatus.REFERENCE_MISMATCH)
                        output[((y + ty) * width + x + tx) * 3 + c] = value
                    }
                }
                for (i in output.indices) { error = max(error, abs(output[i] - reference[i])); textureChange = max(textureChange, abs(output[i] - image[i])) }
                inference.put(JSONObject().put("invoke_ms", invokeNanos / 1_000_000.0)
                    .put("iteration_with_transfers_ms", (SystemClock.elapsedRealtimeNanos() - inferenceStarted) / 1_000_000.0))
            }
            if (error > 0.00001f) throw Abort(LabStatus.REFERENCE_MISMATCH)
            report.put("iterations", inference).put("max_reference_error", error).put("max_input_change", textureChange)
                .put("tensor_io_bytes", (34 * 34 + 32 * 32) * 3 * 4).put("declared_policy_bytes", required)
                .put("native_reserve_is_measurement", false).put("fixture", "authored checkerboard and RGB ramps ${width}x$height")
                .put("texture_qualification", if (control == Control.GAUSSIAN) "FAIL: blur destroys checker texture" else "identity control only")
            status = LabStatus.PASS_CONTROL
        } catch (error: Abort) { status = error.reason }
        catch (_: LinkageError) { status = LabStatus.RUNTIME_UNAVAILABLE }
        catch (_: OutOfMemoryError) { status = LabStatus.MEMORY }
        catch (_: Exception) { status = LabStatus.ENGINE_FAILURE }
        finally {
            val cleanupStarted = SystemClock.elapsedRealtimeNanos()
            for (resource in outputs + inputs + listOfNotNull(model))
                if (runCatching { resource.close() }.isFailure) status = LabStatus.CLEANUP_FAILED
            file?.let { if (it.exists() && !it.delete()) status = LabStatus.CLEANUP_FAILED }
            report.put("cleanup_ms", (SystemClock.elapsedRealtimeNanos() - cleanupStarted) / 1_000_000.0)
                .put("total_ms", (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0)
                .put("managed_after_bytes", managed()).put("native_after_bytes", Debug.getNativeHeapAllocatedSize())
                .put("memory_scope", "process snapshots, NOT peak or Android photographic qualification")
        }
        return report.put("status", status.name)
    }
}
