package com.precisioncam.app

import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.media.Decoders
import com.precisioncam.app.media.FrameReader
import com.precisioncam.app.media.VideoGl
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** A phone whose own decoder breaks still gets its improved video. */
@RunWith(AndroidJUnit4::class)
class DecodersTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation(); private val context = instrumentation.targetContext
    @After fun forget() = Decoders.forget()
    @Test fun afterADecoderBrokeAnotherOneReadsEveryPicture() {
        assumeTrue("Videos are improved from Android 10 on", android.os.Build.VERSION.SDK_INT >= 29); Decoders.forget()
        val file = File.createTempFile("clip", ".mp4", context.cacheDir)
        try {
            instrumentation.context.assets.open("authored-gray-control.mp4").use { from -> file.outputStream().use { from.copyTo(it) } }
            var name = ""
            fun pictures() = VideoGl(null).use { gl -> FrameReader(context, file.toUri(), gl.input, false).use { reader -> name = reader.decoder; var count = 0; while (reader.next() != null) { gl.receive(); count++ }; count } }
            // An emulator's own decoder may really be broken. Then it is already known.
            val usual = runCatching { pictures() }.getOrNull(); val first = name; if (usual != null) Decoders.avoid(first)
            val other = pictures(); assertTrue("$other pictures", other > 0); if (usual != null) assertEquals("Every picture", usual, other)
            assumeTrue("This phone has only one decoder", name != first || usual != null); if (usual == null) assertNotEquals("The broken one is not asked again", first, name)
        } finally { file.delete() }
    }
}
