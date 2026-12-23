package com.precisioncam.denoiselab

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.Looper
import android.os.SystemClock
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/** Isolated trained grayscale model on a registered authored chart. No camera/gallery entry point. */
class DenoiseLab(private val context: Context) {
    companion object {
        const val MODEL_HASH = "59bc280342afd08357282232784d135c29a4ec64cd61b5172921e4d3d881d9fd"
        const val INPUT_HASH = "3a4d442ecc9b2ce5ff8563e541756c9fd112557455b607ca4bf25222c20b60de"
        const val REFERENCE_HASH = "710804c0a2c6beb965bf74ba5e7a990f3b5085744cd434967cef71eb063ad9da"
        const val CLEAN_HASH = "a5f973f69a3139abfa0d5d4cf4f4d63efae6ea75ea6215e3817e01ba6fca0e21"
        const val RESERVE_BYTES = 192L * 1024 * 1024
        const val CELLS = 256 * 256
    }
    private class Abort(val status: String) : RuntimeException()
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    private fun asset(name: String, length: Int, expected: String): ByteArray {
        val payload = context.assets.open("denoise/$name").use { stream ->
            val bytes = ByteArray(length + 1); var count = 0
            while (count < bytes.size) { val n = stream.read(bytes, count, bytes.size - count); if (n < 0) break; count += n }
            bytes.copyOf(count)
        }
        if (payload.size != length || hash(payload) != expected) throw Abort("INTEGRITY")
        return payload
    }
    private fun floats(name: String, expected: String): FloatArray {
        val buffer = ByteBuffer.wrap(asset(name, CELLS * 4, expected)).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(CELLS).also(buffer::get)
    }
    fun run(cancelled: () -> Boolean = { false }, deadlineMillis: Long = 120_000,
        budgetBytes: Long = RESERVE_BYTES, modelOverride: ByteArray? = null): JSONObject {
        val report = JSONObject().put("schema", 1).put("app_version", BuildConfig.VERSION_NAME)
            .put("android_api", android.os.Build.VERSION.SDK_INT).put("model", "DnCNN trained grayscale sigma25")
            .put("model_sha256", MODEL_HASH).put("reference_sha256", REFERENCE_HASH)
            .put("backend", "LiteRT 2.3.0 CompiledModel CPU only; one thread")
            .put("fixture", "registered authored synthetic 256x256 chart; NOT a photograph")
            .put("photographic_qualification", false).put("camera_pipeline_enabled", false)
        fun early(value: String) = report.put("status", value)
        if (Looper.myLooper() == Looper.getMainLooper()) return early("WORKER_REQUIRED")
        if (budgetBytes < RESERVE_BYTES) return early("MEMORY")
        val started = SystemClock.elapsedRealtimeNanos()
        fun checkpoint() {
            if (cancelled()) throw Abort("CANCELLED")
            if (deadlineMillis !in 1..120_000 || (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000 >= deadlineMillis) throw Abort("DEADLINE")
        }
        val runtime = Runtime.getRuntime()
        fun managed() = runtime.totalMemory() - runtime.freeMemory()
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        if (memory.lowMemory || memory.availMem < RESERVE_BYTES + 64L * 1024 * 1024 || runtime.maxMemory() - managed() < 32L * 1024 * 1024) return early("MEMORY")
        report.put("managed_before_bytes", managed()).put("native_before_bytes", Debug.getNativeHeapAllocatedSize())
        var model: CompiledModel? = null; var inputs: List<TensorBuffer> = emptyList(); var outputs: List<TensorBuffer> = emptyList()
        var temporary: File? = null; var status = "ENGINE_FAILURE"
        try {
            checkpoint()
            val bytes = modelOverride ?: asset("dncnn.tflite", 2_227_980, MODEL_HASH)
            if (bytes.size != 2_227_980 || hash(bytes) != MODEL_HASH) throw Abort("INTEGRITY")
            val image = floats("input.bin", INPUT_HASH); val reference = floats("reference.bin", REFERENCE_HASH); val clean = floats("clean.bin", CLEAN_HASH)
            checkpoint()
            temporary = File.createTempFile("dncnn-reviewed-", ".tflite", context.cacheDir)
            temporary.outputStream().use { it.write(bytes) }
            val init = SystemClock.elapsedRealtimeNanos()
            model = CompiledModel.create(temporary.absolutePath, CompiledModel.Options(Accelerator.CPU).apply {
                cpuOptions = CompiledModel.CpuOptions(numThreads = 1)
            })
            inputs = model.createInputBuffers(); outputs = model.createOutputBuffers()
            check(inputs.size == 1 && outputs.size == 1)
            report.put("initialization_ms", (SystemClock.elapsedRealtimeNanos() - init) / 1_000_000.0)
                .put("native_after_initialization_bytes", Debug.getNativeHeapAllocatedSize())
            checkpoint(); inputs.single().writeFloat(image)
            val invoke = SystemClock.elapsedRealtimeNanos()
            model.run(inputs, outputs)
            report.put("inference_ms", (SystemClock.elapsedRealtimeNanos() - invoke) / 1_000_000.0)
            checkpoint()
            val actual = outputs.single().readFloat()
            if (actual.size != CELLS || actual.any { !it.isFinite() }) throw Abort("REFERENCE_MISMATCH")
            var maximumError = 0f; var inputError = 0.0; var outputError = 0.0
            var high = 0.0; var low = 0.0; var highCount = 0; var lowCount = 0; var flat = 0.0
            for (y in 0 until 256) {
                checkpoint()
                for (x in 0 until 256) {
                    val i = y * 256 + x; val value = actual[i]
                    maximumError = max(maximumError, abs(value - reference[i]))
                    inputError += (image[i].toDouble() - clean[i]) * (image[i].toDouble() - clean[i])
                    outputError += (value.toDouble() - clean[i]) * (value.toDouble() - clean[i])
                    if (x in 144..239 && y in 144..239) {
                        if (clean[i] > .5f) { high += value; highCount++ } else { low += value; lowCount++ }
                    }
                    if (x in 24..119 && y in 24..119) flat += value
                }
            }
            val before = -10 * log10(inputError / CELLS)
            val after = -10 * log10(outputError / CELLS)
            val contrast = (high / highCount - low / lowCount) / .6
            val shift = abs(flat / (96 * 96) - .5)
            report.put("max_reference_error", maximumError).put("input_psnr_db", before).put("output_psnr_db", after)
                .put("texture_contrast_ratio", contrast).put("flat_patch_mean_shift", shift)
                .put("chart_gates_passed", after - before >= .5 && contrast >= .85 && shift <= .02)
                .put("quality_scope", "registered synthetic ground truth only; no universal or physical photographic quality claim")
                .put("tensor_io_bytes", 2 * CELLS * 4).put("declared_reserve_bytes", RESERVE_BYTES)
                .put("native_after_inference_bytes", Debug.getNativeHeapAllocatedSize())
            if (maximumError > .0002f) throw Abort("REFERENCE_MISMATCH")
            status = "PASS_REFERENCE"
        } catch (failure: Abort) { status = failure.status }
        catch (_: LinkageError) { status = "RUNTIME_UNAVAILABLE" }
        catch (_: OutOfMemoryError) { status = "MEMORY" }
        catch (_: Exception) { status = "ENGINE_FAILURE" }
        finally {
            for (resource in outputs + inputs + listOfNotNull(model)) if (runCatching { resource.close() }.isFailure) status = "CLEANUP_FAILED"
            temporary?.let { if (it.exists() && !it.delete()) status = "CLEANUP_FAILED" }
            report.put("total_ms", (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0)
                .put("managed_after_bytes", managed()).put("native_after_cleanup_bytes", Debug.getNativeHeapAllocatedSize())
                .put("memory_scope", "process snapshots; native mapped buffers/peak/thermal/energy NOT qualified")
        }
        return report.put("status", status)
    }
}
