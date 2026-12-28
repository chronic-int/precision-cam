package com.precisioncam.core.processing

/**
 * What the finishing engine does to one photo. 1 is the engine's own measured amount for the automatic steps and
 * 0 switches a step off; the manual steps run from -1 to 1 with 0 as "leave it".
 */
data class PhotoLook(
    /** Automatic. */ val denoise: Float = 1f, val detail: Float = 1f, val light: Float = 1f, val whiteBalance: Float = 1f,
    /** Contrast of medium-sized structures, apart from the picture's overall contrast. */ val clarity: Float = 0.25f,
    /** Colour that spares skin and what is already strong. */ val vibrance: Float = 0.2f,
    /** Manual. */ val exposure: Float = 0f, val contrast: Float = 0f, val highlights: Float = 0f, val shadows: Float = 0f,
    val warmth: Float = 0f, val tint: Float = 0f, val saturation: Float = 0f, val vignette: Float = 0f,
) {
    init {
        require(listOf(denoise, detail, light, whiteBalance).all { it in 0f..3f })
        require(listOf(clarity, vibrance, exposure, contrast, highlights, shadows, warmth, tint, saturation, vignette).all { it in -1f..1f })
    }
    /** All values in the order of the constructor, for keeping a look on disk. */
    fun values() = floatArrayOf(denoise, detail, light, whiteBalance, clarity, vibrance, exposure, contrast, highlights, shadows, warmth, tint, saturation, vignette)
    companion object {
        fun of(v: FloatArray): PhotoLook { require(v.size == 14); return PhotoLook(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12], v[13]) }
        /** Ordinary single photo: the phone already finished it once, so every step is moderate. */
        val AUTOMATIC = PhotoLook()
        /** Nothing at all: a merged picture that something else still finishes. */
        val PLAIN = PhotoLook(denoise = 0f, detail = 0f, light = 0f, whiteBalance = 0f, clarity = 0f, vibrance = 0f)
        /** Merged burst: little noise is left, so real detail can be brought out further. */
        val MERGED = PhotoLook(denoise = 0.8f, detail = 1.35f, light = 1.15f, clarity = 0.32f, vibrance = 0.22f)
        /** Dark scene from many frames. It must stay a night, with open shadows and quiet colour noise. */
        val NIGHT = PhotoLook(denoise = 1.35f, detail = 1.1f, light = 1.7f, clarity = 0.2f, vibrance = 0.25f)
        /** Faces: gentle on skin texture, no added structure. */
        val PORTRAIT = PhotoLook(denoise = 1.15f, detail = 0.7f, light = 1f, clarity = 0f, vibrance = 0.12f)
        /** Larger sensor modes carry finer, noisier pixels. */
        val FULL_SENSOR = PhotoLook(denoise = 1.2f, detail = 1.2f)
        /** Manual exposure is a decision of the photographer: only noise and detail are touched. */
        val PRO = PhotoLook(light = 0f, whiteBalance = 0f, clarity = 0.1f, vibrance = 0f)
        /** Frames of a video, already averaged where they overlap and sharpened by the phone. */
        val PANORAMA = PhotoLook(denoise = 1f, detail = 0.7f, light = 0.8f, clarity = 0.2f, vibrance = 0.15f)
        /** Writing on evened paper: crisp edges and quiet paper, with nothing left for light or colour to do. */
        val DOCUMENT = PhotoLook(denoise = 1.3f, detail = 1.6f, light = 0f, whiteBalance = 0f, clarity = 0.15f, vibrance = 0f)
        /** Close subjects: fine structure is the point of the picture. */
        val MACRO = PhotoLook(denoise = 0.9f, detail = 1.5f, light = 1.05f, clarity = 0.4f, vibrance = 0.3f)
        /** Starting point of the editor: the picture exactly as it is. */
        val NONE = PhotoLook(0f, 0f, 0f, 0f, 0f, 0f)
    }
}

/** Named starting points of the gallery editor. */
enum class PhotoStyle(val look: PhotoLook) {
    ORIGINAL(PhotoLook.NONE),
    AUTO(PhotoLook.AUTOMATIC),
    VIVID(PhotoLook(clarity = 0.4f, vibrance = 0.65f, contrast = 0.2f)),
    WARM(PhotoLook(clarity = 0.2f, vibrance = 0.3f, warmth = 0.35f)),
    COOL(PhotoLook(clarity = 0.25f, vibrance = 0.15f, warmth = -0.35f)),
    SOFT(PhotoLook(detail = 0.5f, clarity = -0.35f, contrast = -0.2f, shadows = 0.25f)),
    DRAMATIC(PhotoLook(clarity = 0.8f, contrast = 0.35f, highlights = -0.5f, shadows = 0.2f, vibrance = 0f, vignette = 0.35f)),
    MONO(PhotoLook(clarity = 0.45f, vibrance = 0f, contrast = 0.2f, saturation = -1f)),
}
