package com.precisioncam.app.feedback

import com.precisioncam.app.camera.VideoUiState
import org.json.JSONObject

/** Numeric, opt-in stage evidence; never exports absolute clocks, tokens, URIs or source hashes. */
object VideoDiagnostics {
    fun create(value: VideoUiState): JSONObject = JSONObject().apply {
            put("storage_queue_ms", value.timings?.storageQueueMillis ?: JSONObject.NULL)
            put("repository_ms", value.timings?.repositoryMillis ?: JSONObject.NULL)
            put("retained_inventory_ms", value.timings?.retainedInventoryMillis ?: JSONObject.NULL)
            put("main_delivery_ms", value.timings?.mainDeliveryMillis ?: JSONObject.NULL)
            put("ack_to_composition_ms", value.timings?.acknowledgementToCompositionMillis ?: JSONObject.NULL)
            put("repository_total_ms", value.storageProfile?.totalMillis ?: JSONObject.NULL)
            put("durable_acknowledged", value.storageProfile?.durableAcknowledgementNanos != null)
            put("stages", JSONObject().apply { value.storageProfile?.stages?.forEach { (stage, timing) ->
                put(stage.name, JSONObject().put("calls", timing.calls).put("elapsed_ms", timing.elapsedMillis ?: JSONObject.NULL))
            } })
    }
}
