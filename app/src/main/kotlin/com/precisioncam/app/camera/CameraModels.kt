package com.precisioncam.app.camera

import android.content.Context
import androidx.core.content.edit
import com.precisioncam.core.camera.AppliedProcessing
import com.precisioncam.core.device.Facing
import com.precisioncam.core.device.HardwareLevel
import com.precisioncam.core.media.MediaKind
import com.precisioncam.core.media.MediaUri

enum class CaptureMode {
    PHOTO,
    VIDEO,
    PRO,
    NIGHT,
    PORTRAIT,
}

enum class FlashOption {
    OFF,
    AUTO,
    ON,
    TORCH,
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "OFF"),
    THREE_SEC(3, "3s"),
    TEN_SEC(10, "10s"),
}

enum class GridOverlayMode(val label: String) {
    OFF("Off"),
    THIRDS("3×3 Thirds"),
    CROSSHAIR("Optical Crosshair"),
}

enum class AspectRatioOption(val label: String, val ratioValue: Float) {
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f),
}

enum class WhiteBalancePreset(val label: String, val awbMode: Int) {
    AUTO("AUTO", 1),
    DAYLIGHT("5500K", 5),
    CLOUDY("6500K", 6),
    TUNGSTEN("3200K", 2),
    FLUORESCENT("4000K", 3),
}

data class DiscoveredCamera(
    val cameraId: String,
    val facing: Facing,
    val hardwareLevel: HardwareLevel,
    val displayLabel: String,
)

data class ProManualSettings(
    val manualExposureEnabled: Boolean = false,
    val iso: Int = 200,
    val exposureNanos: Long = 8_000_000L, // 1/125s
    val manualFocusEnabled: Boolean = false,
    val focusDistanceDiopters: Float = 0f,
    val whiteBalance: WhiteBalancePreset = WhiteBalancePreset.AUTO,
)

data class ExifSummary(
    val resolutionText: String = "",
    val isoText: String? = null,
    val exposureText: String? = null,
    val apertureText: String? = null,
    val focalLengthText: String? = null,
)

data class SessionCaptureItem(
    val id: String,
    val mediaUri: MediaUri?,
    val retainedToken: String?,
    val kind: MediaKind,
    val timestampMillis: Long,
    val applied: AppliedProcessing? = null,
    val hasAudio: Boolean? = null,
    val exifSummary: ExifSummary = ExifSummary(),
)

data class UserPreferences(
    val gridMode: GridOverlayMode = GridOverlayMode.THIRDS,
    val spiritLevelEnabled: Boolean = true,
    val histogramEnabled: Boolean = false,
    val saveMirroredSelfies: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val preferredVideoHeight: Int = 1080,
)

class PreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): UserPreferences {
        val gridName = prefs.getString(KEY_GRID, GridOverlayMode.THIRDS.name)
        val grid = GridOverlayMode.entries.firstOrNull { it.name == gridName } ?: GridOverlayMode.THIRDS
        val aspectName = prefs.getString(KEY_ASPECT, AspectRatioOption.RATIO_4_3.name)
        val aspect = AspectRatioOption.entries.firstOrNull { it.name == aspectName } ?: AspectRatioOption.RATIO_4_3
        return UserPreferences(
            gridMode = grid,
            spiritLevelEnabled = prefs.getBoolean(KEY_LEVEL, true),
            histogramEnabled = prefs.getBoolean(KEY_HISTOGRAM, false),
            saveMirroredSelfies = prefs.getBoolean(KEY_MIRROR_SELFIE, false),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            aspectRatio = aspect,
            preferredVideoHeight = prefs.getInt(KEY_VIDEO_HEIGHT, 1080),
        )
    }

    fun save(value: UserPreferences) {
        prefs.edit {
            putString(KEY_GRID, value.gridMode.name)
            putBoolean(KEY_LEVEL, value.spiritLevelEnabled)
            putBoolean(KEY_HISTOGRAM, value.histogramEnabled)
            putBoolean(KEY_MIRROR_SELFIE, value.saveMirroredSelfies)
            putBoolean(KEY_HAPTICS, value.hapticsEnabled)
            putString(KEY_ASPECT, value.aspectRatio.name)
            putInt(KEY_VIDEO_HEIGHT, value.preferredVideoHeight)
        }
    }

    companion object {
        private const val PREFS_NAME = "precision_cam_prefs"
        private const val KEY_GRID = "grid_mode"
        private const val KEY_LEVEL = "spirit_level"
        private const val KEY_HISTOGRAM = "luma_histogram"
        private const val KEY_MIRROR_SELFIE = "mirror_selfie"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_ASPECT = "aspect_ratio"
        private const val KEY_VIDEO_HEIGHT = "video_height"
    }
}
