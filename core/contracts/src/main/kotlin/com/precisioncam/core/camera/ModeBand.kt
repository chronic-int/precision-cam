package com.precisioncam.core.camera

/** The modes below the viewfinder. Their owner decides which ones stand there and in what order; Photo and Video never go, because everything else starts from them. */
object ModeBand {
    val USUAL = listOf(CameraMode.NIGHT, CameraMode.PORTRAIT, CameraMode.PHOTO, CameraMode.VIDEO, CameraMode.PRO_PHOTO)
    val FIXED = setOf(CameraMode.PHOTO, CameraMode.VIDEO)
    /** What was kept on disk, as far as it still makes sense. */
    fun of(names: List<String>): List<CameraMode> { val known = names.mapNotNull { name -> CameraMode.entries.firstOrNull { it.name == name } }.distinct()
        return if (known.isEmpty()) USUAL else known + FIXED.filter { it !in known } }
    /** A mode that is in use without having a place of its own stands before Video for that time, so that both fixed ones stay one touch away. */
    fun shown(band: List<CameraMode>, now: CameraMode): List<CameraMode> = if (now in band) band else band.toMutableList().apply { add(indexOf(CameraMode.VIDEO).coerceAtLeast(0), now) }
    fun with(band: List<CameraMode>, mode: CameraMode, wanted: Boolean): List<CameraMode> = if (wanted) { if (mode in band) band else band + mode } else if (mode in FIXED) band else band - mode
    /** One place to the left or to the right. */
    fun moved(band: List<CameraMode>, mode: CameraMode, by: Int): List<CameraMode> { val from = band.indexOf(mode); val to = from + by; if (from < 0 || to !in band.indices) return band
        return band.toMutableList().apply { add(to, removeAt(from)) } }
}
