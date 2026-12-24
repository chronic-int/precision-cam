package com.precisioncam.core.processing

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SmallNetworkTest {
    /** The expected plane comes from the reference runtime with the original file and the same input. */
    @Test fun theOutlineEqualsTheReferenceRuntime() {
        val input = FloatArray(256 * 256 * 3)
        for (y in 0 until 256) for (x in 0 until 256) { val at = (y * 256 + x) * 3
            input[at] = ((x * 3 + y) % 256) / 255f; input[at + 1] = Math.floor((x * y / 64.0) % 256).toFloat() / 255f; input[at + 2] = if (abs(x - 128) + abs(y - 100) < 90) 178 / 255f else 0f }
        val network = SmallNetwork.person(); val started = System.nanoTime(); val plane = network.run(input)
        println("speed outline ${(System.nanoTime() - started) / 1_000_000} ms")
        val expected = checkNotNull(javaClass.getResourceAsStream("/person-outline.golden")).readBytes()
        var worst = 0; for (y in 0 until 64) for (x in 0 until 64) worst = maxOf(worst, abs((expected[y * 64 + x].toInt() and 255) - Math.round(plane[y * 4 * 256 + x * 4] * 255)))
        assertTrue("Largest difference $worst of 255", worst <= 2)
    }
}
