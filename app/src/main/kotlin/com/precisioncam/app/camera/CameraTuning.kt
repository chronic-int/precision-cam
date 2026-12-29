package com.precisioncam.app.camera

import com.precisioncam.core.camera.CameraMode

// The numbers and names that the camera works with.

internal const val MAKER_MODES = "maker_modes"
/** The longest series. The files go to the gallery one by one, so this bounds time and room, not memory. */ internal const val MOST_SERIES = 20
/** Video modes that share one session and differ only in what may be set by hand. */
internal val LIVE_VIDEO = setOf(CameraMode.VIDEO, CameraMode.PRO_VIDEO)
internal const val MIRROR_SELFIES = "mirror_selfies"
internal const val VOLUME_KEYS = "volume_keys"; internal const val KEEP_SETUP = "keep_setup"; internal const val KEPT_TIMER = "kept_timer"; internal const val KEPT_FLASH = "kept_flash"; internal const val KEPT_MODE = "kept_mode"
/** Modes that open on every phone without another lens or a large picture, so that a start never ends in an error. */
internal val STARTABLE = setOf(CameraMode.PHOTO, CameraMode.PORTRAIT, CameraMode.NIGHT, CameraMode.DOCUMENT, CameraMode.PRO_PHOTO, CameraMode.VIDEO, CameraMode.PRO_VIDEO, CameraMode.TIME_LAPSE)
/** A photo that a broken camera lost is taken again within these milliseconds or not at all. */ internal const val AGAIN_WITHIN = 5_000L
/** Milliseconds the white screen needs to be seen, the longest wait for the exposure to follow it, and the longest it may stay. */ internal const val SCREEN_LIT = 260L; internal const val SCREEN_SETTLES = 1_100L; internal const val SCREEN_LONGEST = 6_000L
/** ISO times seconds: about ISO 500 at 1/25 s, which is a lamp in the evening. */ internal const val DIM_LIGHT = 20.0
internal const val PROFILE = "profile"; internal const val START_PROFILE = "start_profile"; internal const val MEASURED_ENGINE = "measured_engine_ms"
internal const val KEEP_ORIGINALS = "keep_originals"
internal const val APERTURE = "aperture"
internal const val FORMAT = "photo_format"
internal const val ENGINE_SPEED = "nanos_per_pixel_frame"
/** The most that the engine enlarges by itself. */
internal const val MOST_ZOOM = 8f
/** Pixels kept around the zoomed part, so that a moving hand does not leave it. */
internal const val SURROUNDINGS = 64
/** Finished photos taken for one merged picture. */
internal const val MOST_STILLS = 6
/** Nobody holds a phone still for long: after this time a live burst ends as soon as it has [LEAST_STILLS] photos. */
internal const val STILLS_MILLIS = 1_500L
/** A picture larger than its photos lives from their number, so it may take a little longer. */
internal const val LARGER_MILLIS = 2_200L
internal const val LEAST_STILLS = 3
/** Photos for a scene that is too bright for one of them, when nobody asked for the most. */
internal const val BRIGHT_STILLS = 3
/** The most that the ordinary profile takes, how long it may hold the phone still for them, and how long it may work on them afterwards. */ internal const val ADAPTIVE_STILLS = 4; internal const val BRIEF_MILLIS = 900L; internal const val ADAPTIVE_MILLIS = 6_000L
/** Part of the viewfinder that has to be burnt out before a darker photo is worth its time. */
internal const val BURNT = 0.035
/** From here on it is worth it even to somebody who wants a single quick photo. */
internal const val MUCH_BURNT = 0.06
/** Light of that darker photo. */
internal const val DARKER = 0.22
/** Modes in which the app shortens the exposure for movement. */
internal val FROZEN = setOf(CameraMode.PHOTO, CameraMode.PORTRAIT)
/** Modes whose viewfinder shows the light of the finished photo. */
internal val EVENED = setOf(CameraMode.PHOTO, CameraMode.PORTRAIT, CameraMode.HIGH_RESOLUTION)
/** Bursts that may wait for their processing. Their photos are files, so they cost room and not memory. */
internal const val MOST_WAITING = 3
/** Modes whose light and focus the app leaves alone: the photographer decides, or the parts have to match. */
internal val UNWATCHED = setOf(CameraMode.PRO_PHOTO, CameraMode.PRO_VIDEO, CameraMode.RAW_DNG, CameraMode.DOCUMENT, CameraMode.PANORAMA)
internal const val RESOLUTION = "megapixels_camera_"
internal const val WITHDRAWN = "refused_sizes_"
// Renamed in 0.3.1: before it, a single slow opening could keep a phone at smaller photos, so every phone is asked once more.
internal const val LIVE_LIMIT = "live_sizes_asked_camera_"
/** How long a session may take before its speed is judged. */ internal const val PACE_SETTLES = 3_000L
internal const val SILENT_RUNS = "silent_runs_camera_"
/** How long a touched point keeps focus and light before the phone takes over again. */
internal const val TOUCH_SECONDS = 8L
