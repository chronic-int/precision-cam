package com.precisioncam.app.camera

import android.content.SharedPreferences
import androidx.core.content.edit
import com.precisioncam.core.camera.CameraMode
import com.precisioncam.core.camera.ModeBand
import com.precisioncam.core.processing.PhotoStyle
import com.precisioncam.core.processing.StyleFilter

/** Help for somebody who sets everything by hand. Each one is wanted by itself. */
enum class ProAid { HISTOGRAM, BURNT, FOCUS }

/** What the owner has chosen once and for all about the camera. Nothing in here needs a running camera to be changed. */
data class CameraWishes(
    /** Colours that the photo gets and the viewfinder already shows. */ val style: PhotoStyle = PhotoStyle.ORIGINAL,
    /** Modes below the viewfinder, in their order. */ val band: List<CameraMode> = ModeBand.USUAL,
    val aids: Set<ProAid> = emptySet(),
    /** A click when the photo is taken. */ val click: Boolean = false,
    /** Photos and videos remember where they were taken. */ val place: Boolean = false,
    /** Codes in the viewfinder are read. */ val codes: Boolean = true,
    /** The moment around each photo is kept as well. */ val moment: Boolean = false,
    /** Photos for screens that can shine brighter than white, where the phone makes them. */ val radiant: Boolean = false,
) {
    fun keep(store: SharedPreferences) = store.edit { putString(STYLE, style.name); putString(BAND, band.joinToString(",") { it.name }); putStringSet(AIDS, aids.map { it.name }.toSet())
        putBoolean(CLICK, click); putBoolean(PLACE, place); putBoolean(CODES, codes); putBoolean(MOMENT, moment); putBoolean(RADIANT, radiant) }
    companion object {
        private const val STYLE = "style"; private const val BAND = "band"; private const val AIDS = "aids"; private const val CLICK = "click"; const val PLACE = "place"; private const val CODES = "codes"; private const val MOMENT = "moment"; private const val RADIANT = "radiant"
        fun of(store: SharedPreferences) = CameraWishes(StyleFilter.LIVE.firstOrNull { it.name == store.getString(STYLE, null) } ?: PhotoStyle.ORIGINAL, ModeBand.of(store.getString(BAND, null)?.split(",").orEmpty()),
            store.getStringSet(AIDS, null).orEmpty().mapNotNull { name -> ProAid.entries.firstOrNull { it.name == name } }.toSet(), store.getBoolean(CLICK, false), store.getBoolean(PLACE, false),
            store.getBoolean(CODES, true), store.getBoolean(MOMENT, false), store.getBoolean(RADIANT, false))
    }
}
