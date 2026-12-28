package com.precisioncam.app.camera

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.precisioncam.core.camera.*
import com.precisioncam.core.device.EvidenceOrigin
import com.precisioncam.core.device.SessionGeneration
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/** Per-generation OEM queries only. Availability never grants an extension capture session. */
@androidx.annotation.OptIn(markerClass = [androidx.camera.camera2.interop.ExperimentalCamera2Interop::class])
class ExtensionDiscovery(context: Context) {
    private val app = context.applicationContext
    private val main = ContextCompat.getMainExecutor(app)
    private val handler = Handler(Looper.getMainLooper())
    private var revision = 0L
    private var manager: ExtensionsManager? = null
    private var inventory: ExtensionInventory? = null
    companion object {
        // A stalled vendor query cannot create an unbounded queue on repeated mode changes.
        /** The answers do not change while the app runs, and a maker's own library may take long to give them. */
        private val answered = java.util.concurrent.ConcurrentHashMap<String, Map<OemExtension, ExtensionAvailability>>()
        /** The viewfinder comes first: the maker's library is only loaded when it has been running for a while. */ private const val LATER_MILLIS = 2_500L
        /** The maker's library stays loaded once it has answered. */ @android.annotation.SuppressLint("StaticFieldLeak") private var loaded: ExtensionsManager? = null
        private val worker = ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, ArrayBlockingQueue(1), ThreadPoolExecutor.DiscardOldestPolicy())
    }
    private fun selector(id: String) = CameraSelector.Builder().addCameraFilter { infos ->
        infos.filter { Camera2CameraInfo.from(it).cameraId == id }
    }.build()
    private fun native(kind: OemExtension) = when (kind) {
        OemExtension.BOKEH -> ExtensionMode.BOKEH
        OemExtension.NIGHT -> ExtensionMode.NIGHT
        OemExtension.HDR -> ExtensionMode.HDR
    }
    fun invalidate() { revision++; manager = null; inventory = null }
    fun discover(provider: ProcessCameraProvider, generation: SessionGeneration, result: (ExtensionInventory) -> Unit) {
        val version = ++revision
        val completed = AtomicBoolean(false)
        fun finish(values: Map<OemExtension, ExtensionAvailability>, runtime: ExtensionsManager? = null) {
            main.execute {
                if (version != revision || !completed.compareAndSet(false, true)) return@execute
                manager = runtime; if (runtime != null) loaded = runtime
                val value = ExtensionInventory(generation, values.mapValues { (kind, status) ->
                    ExtensionObservation(generation, kind, status, EvidenceOrigin.DEVICE_OBSERVATION)
                })
                inventory = value; result(value)
            }
        }
        answered[generation.cameraId]?.let { finish(it, loaded); return }
        handler.postDelayed({ if (version == revision) ask(provider, generation, { completed.get() || version != revision }, ::finish) }, LATER_MILLIS)
    }
    private fun ask(provider: ProcessCameraProvider, generation: SessionGeneration, over: () -> Boolean, finish: (Map<OemExtension, ExtensionAvailability>, ExtensionsManager?) -> Unit) {
        fun unavailable() = finish(OemExtension.entries.associateWith { ExtensionAvailability.RUNTIME_UNAVAILABLE }, null)
        handler.postDelayed({ if (!over()) unavailable() }, 4_000)
        try {
            val future = ExtensionsManager.getInstanceAsync(app, provider)
            future.addListener({
                val runtime = runCatching { future.get() }.getOrNull()
                if (runtime == null) unavailable() else worker.execute {
                    val base = selector(generation.cameraId)
                    val values = OemExtension.entries.associateWith { kind ->
                        try {
                            if (!runtime.isExtensionAvailable(base, native(kind))) ExtensionAvailability.UNSUPPORTED
                            else {
                                val extended = runtime.getExtensionEnabledCameraSelector(base, native(kind))
                                val matches = extended.filter(provider.availableCameraInfos)
                                if (matches.isNotEmpty() && matches.all { Camera2CameraInfo.from(it).cameraId == generation.cameraId }) ExtensionAvailability.ADVERTISED_BIND_REQUIRED
                                else ExtensionAvailability.QUERY_FAILED
                            }
                        } catch (_: LinkageError) { ExtensionAvailability.RUNTIME_UNAVAILABLE }
                        catch (_: Exception) { ExtensionAvailability.QUERY_FAILED }
                    }
                    if (values.values.none { it == ExtensionAvailability.QUERY_FAILED }) answered[generation.cameraId] = values
                    finish(values, runtime)
                }
            }, main)
        } catch (_: LinkageError) { unavailable() }
        catch (_: Exception) { unavailable() }
    }
    /** The maker's own mode on this camera, for one photo in a session of its own, or null when it is not offered. */
    fun selectorFor(kind: OemExtension, observed: SessionGeneration): CameraSelector? =
        if (inventory?.observation(kind, observed)?.availability != ExtensionAvailability.ADVERTISED_BIND_REQUIRED) null else runCatching { manager?.getExtensionEnabledCameraSelector(selector(observed.cameraId), native(kind)) }.getOrNull()
    /** Produces an OEM selector for a separately generated plan, never an ordinary-JPEG substitution. */
    fun selectorFor(plan: ExtensionBindingPlan, observed: SessionGeneration): CameraSelector? {
        val entry = inventory?.observation(plan.extension, observed) ?: return null
        if (ExtensionRoutePolicy.plan(entry, observed, false, true, true) != plan) return null
        if (!entry.canPlan(observed) || plan.generation.cameraId != observed.cameraId || plan.generation.processNonce != observed.processNonce ||
            observed.number == Long.MAX_VALUE || plan.generation.number != observed.number + 1) return null
        return runCatching { manager?.getExtensionEnabledCameraSelector(selector(observed.cameraId), native(plan.extension)) }.getOrNull()
    }
}
