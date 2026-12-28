package com.precisioncam.app.media

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/**
 * How the videos that the app finishes are compressed. The newer way needs about two fifths less room for the same picture, but an old
 * computer may not open it, so it is only used when the owner asks for it. What the camera records keeps the format of the recorder.
 */
object FilmFormat {
    private const val STORE = "video"; private const val LIGHT = "light_files"
    /** Null until it has been looked up, off the main thread. */ var offered by mutableStateOf<Boolean?>(null); private set
    var light by mutableStateOf(false); private set
    fun load(context: Context) { light = context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE).getBoolean(LIGHT, false); if (offered == null) offered = able() }
    fun choose(context: Context, wanted: Boolean) { light = wanted; context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit { putBoolean(LIGHT, wanted) } }
    fun mime(context: Context): String = if (context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE).getBoolean(LIGHT, false) && able()) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
    /** Only an encoder of the phone's own chip: one in software would take many times as long. */
    private val able by lazy { Build.VERSION.SDK_INT >= 24 && runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any(::fits) }.getOrDefault(false) }
    private fun able() = able
    private fun fits(codec: MediaCodecInfo): Boolean {
        if (!codec.isEncoder || codec.supportedTypes.none { it.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, true) }) return false
        val own = if (Build.VERSION.SDK_INT >= 29) codec.isHardwareAccelerated else !codec.name.startsWith("OMX.google.") && !codec.name.startsWith("c2.android.")
        return own && codec.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_HEVC).videoCapabilities?.isSizeSupported(1920, 1080) == true
    }
}
