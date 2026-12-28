package com.precisioncam.core.processing

/**
 * A style as the viewfinder can show it while the camera runs: four rows of five numbers that turn one colour into another, which every
 * phone's screen does without effort. The engine works on light and colour by their surroundings, so this is close to it and not the same.
 */
object StyleFilter {
    /** Styles that can be chosen before the shutter is pressed. What the others do cannot be shown honestly in a live picture. */
    val LIVE = listOf(PhotoStyle.ORIGINAL, PhotoStyle.VIVID, PhotoStyle.WARM, PhotoStyle.COOL, PhotoStyle.MONO)
    private const val RED = 0.299f; private const val GREEN = 0.587f; private const val BLUE = 0.114f
    /** Null where nothing changes. */
    fun matrix(look: PhotoLook): FloatArray? {
        // Vibrance spares grey, skin and what is strong already; over a whole picture about six tenths of it are left. Every look has the natural share.
        val colour = ((1 + look.saturation) * (1 + (look.vibrance - PhotoLook.AUTOMATIC.vibrance).coerceAtLeast(0f) * 0.6f)).coerceIn(0f, 2f)
        val contrast = 1 + look.contrast * 0.36f + (look.clarity - PhotoLook.AUTOMATIC.clarity).coerceIn(0f, 1f) * 0.12f
        val blue = -look.warmth * 26 - look.tint * 7; val red = look.warmth * 22 + look.tint * 16; val keeps = if (look.saturation == -1f) 0f else 1f
        val shift = floatArrayOf(1.402f * red * keeps, (-0.344f * blue - 0.714f * red) * keeps, 1.772f * blue * keeps); val middle = 128 * (1 - contrast)
        if (colour == 1f && contrast == 1f && shift.all { it == 0f }) return null
        return FloatArray(20) { i -> val row = i / 5; when (val column = i % 5) {
            4 -> if (row == 3) 0f else shift[row] + middle
            3 -> if (row == 3) 1f else 0f
            else -> if (row == 3) 0f else { val share = when (column) { 0 -> RED; 1 -> GREEN; else -> BLUE }; contrast * (share * (1 - colour) + if (row == column) colour else 0f) }
        } }
    }
}
/** This look with the colours and the contrast of a style. Noise, detail and the correction of light stay what the scene asks for. */
fun PhotoLook.styled(style: PhotoStyle): PhotoLook = if (style == PhotoStyle.ORIGINAL || style == PhotoStyle.AUTO) this else style.look.let { copy(clarity = it.clarity, vibrance = it.vibrance, contrast = it.contrast, highlights = it.highlights,
    shadows = it.shadows, warmth = it.warmth, tint = it.tint, saturation = it.saturation, vignette = it.vignette) }
