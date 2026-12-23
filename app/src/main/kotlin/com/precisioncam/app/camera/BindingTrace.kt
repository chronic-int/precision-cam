package com.precisioncam.app.camera

import org.json.JSONArray
import org.json.JSONObject

/** Process-local ordinals/dimensions only. Unbind return is NOT physical camera closure. */
internal class BindingTrace {
    private val events = ArrayDeque<JSONObject>()
    private var sequence = 0L
    var attempt = 0L; private set
    private val attempts = linkedMapOf<Long, Triple<Long, Int, String>>()
    fun begin(generation: Long, cameraOrdinal: Int, mode: String) {
        if (attempt < Long.MAX_VALUE) attempt++
        if (attempts.size == 16) attempts.remove(attempts.keys.first())
        attempts[generation] = Triple(attempt, cameraOrdinal, mode)
    }
    fun add(point: String, generation: Long?, mode: String, code: Int? = null, width: Int? = null, height: Int? = null,
        candidate: Int? = null, retry: Boolean? = null, nativeState: String? = null) {
        if (events.size == 64) events.removeFirst()
        if (sequence < Long.MAX_VALUE) sequence++
        events.addLast(JSONObject().put("sequence", sequence).put("attempt", attempts[generation]?.first ?: attempt).put("generation", generation ?: JSONObject.NULL)
            .put("camera_ordinal", attempts[generation]?.second ?: JSONObject.NULL).put("native_state", nativeState ?: JSONObject.NULL)
            .put("point", point).put("mode", attempts[generation]?.third ?: mode).put("code", code ?: JSONObject.NULL)
            .put("width", width ?: JSONObject.NULL).put("height", height ?: JSONObject.NULL)
            .put("candidate", candidate ?: JSONObject.NULL).put("retry", retry ?: JSONObject.NULL))
    }
    fun json(): String = JSONArray(events.toList()).toString()
}
