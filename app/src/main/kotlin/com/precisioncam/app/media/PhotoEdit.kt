package com.precisioncam.app.media

import android.net.Uri
import androidx.core.net.toUri
import com.precisioncam.core.library.LibraryItem
import com.precisioncam.core.processing.Backdrop
import com.precisioncam.core.processing.PhotoLook
import com.precisioncam.core.processing.PhotoStyle
import com.precisioncam.core.processing.PictureShape
import com.precisioncam.core.processing.Wipe
import org.json.JSONArray
import org.json.JSONObject

/** Everything the editor was told about a photo. Kept beside the edited photo, it lets the owner go on from the untouched one whenever they like. */
data class PhotoEdit(val look: PhotoLook = PhotoLook.AUTOMATIC, /** Null once a slider has moved. */ val style: PhotoStyle? = PhotoStyle.AUTO, /** 0 leaves the background as it is. */ val blur: Float = 0f, val backdrop: Backdrop = Backdrop.BLUR,
    val shape: PictureShape = PictureShape.WHOLE, val wipes: List<Wipe> = emptyList()) {
    /** Light, colour and background suit other photos too; what was cut away or erased belongs to this one alone. */
    fun forOthers() = copy(shape = PictureShape.WHOLE, wipes = emptyList())
    /** No pixel changes, only the way the photo is seen. */
    val onlyTurned get() = look == PhotoStyle.ORIGINAL.look && blur == 0f && wipes.isEmpty() && !shape.cuts
    fun json(): JSONObject = JSONObject().put("look", JSONArray(look.values().map { it.toDouble() })).put("style", style?.name.orEmpty()).put("blur", blur.toDouble()).put("backdrop", backdrop.name)
        .put("shape", JSONArray(listOf(shape.x, shape.y, shape.width, shape.height, shape.degrees).map { it.toDouble() })).put("turns", shape.turns).put("mirrored", shape.mirrored)
        .put("wipes", JSONArray(wipes.map { wipe -> JSONArray(listOf(wipe.radius.toDouble()) + wipe.places.flatMap { listOf(it.first.toDouble(), it.second.toDouble()) }) }))
    companion object {
        fun of(from: JSONObject): PhotoEdit { fun list(all: JSONArray) = FloatArray(all.length()) { all.getDouble(it).toFloat() }
            val shape = list(from.getJSONArray("shape")); val wipes = from.getJSONArray("wipes"); val style = PhotoStyle.entries.firstOrNull { it.name == from.getString("style") }
            return PhotoEdit(PhotoLook.of(list(from.getJSONArray("look"))), style, from.getDouble("blur").toFloat(), Backdrop.entries.firstOrNull { it.name == from.getString("backdrop") } ?: Backdrop.BLUR,
                PictureShape(shape[0], shape[1], shape[2], shape[3], shape[4], from.getInt("turns"), from.getBoolean("mirrored")), List(wipes.length()) { i -> list(wipes.getJSONArray(i)).let { v -> Wipe(v[0], List((v.size - 1) / 2) { v[1 + 2 * it] to v[2 + 2 * it] }) } }) }
    }
}

/** Where the editor begins with a photo. An edited photo that still has its original goes on from there, so that nothing is ever edited twice over. */
data class EditStart(val photo: Uri, val edit: PhotoEdit, /** The version that the new one takes the place of. */ val instead: Uri?)
fun MediaNotes.start(item: LibraryItem, there: (String) -> Boolean): EditStart { val uri = item.id.toUri(); val known = edit(uri); val source = item.source
    return if (known != null && source != null && there(source)) EditStart(source.toUri(), known, uri)
        // What was finished once already needs no second finishing.
        else EditStart(uri, if (item.improved) PhotoEdit(PhotoStyle.ORIGINAL.look, PhotoStyle.ORIGINAL) else PhotoEdit(), null) }
/** The photo with the light, colour and background of [copied], and still cut the way it was. */
fun EditStart.like(copied: PhotoEdit) = copy(edit = copied.copy(shape = edit.shape, wipes = edit.wipes))
