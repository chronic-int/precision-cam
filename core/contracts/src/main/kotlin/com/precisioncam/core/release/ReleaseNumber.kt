package com.precisioncam.core.release

/** The number of a published version, such as 0.7.0. */
data class ReleaseNumber(val major: Int, val minor: Int, val patch: Int) : Comparable<ReleaseNumber> {
    override fun compareTo(other: ReleaseNumber): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
    override fun toString() = "$major.$minor.$patch"
    companion object {
        private val PUBLISHED = Regex("""(\d{1,4})\.(\d{1,4})\.(\d{1,4})""")
        fun of(text: String?): ReleaseNumber? = text?.let(PUBLISHED::matchEntire)?.destructured?.let { (a, b, c) -> ReleaseNumber(a.toInt(), b.toInt(), c.toInt()) }
        /** What is installed. Builds made while developing carry other marks; they belong to nobody who waits for a version. */
        fun installed(versionName: String): ReleaseNumber? = of(versionName.removeSuffix("-lab-dev"))
    }
}

/** When the site is asked again. */
object ReleaseClock {
    const val EVERY_MILLIS = 24 * 3_600_000L
    /** A clock that was set back must not silence the question for years. */
    fun due(last: Long, now: Long, every: Long = EVERY_MILLIS): Boolean = last <= 0 || now < last || now - last >= every
}
