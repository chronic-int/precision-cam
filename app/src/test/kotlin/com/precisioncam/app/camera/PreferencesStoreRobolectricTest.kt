package com.precisioncam.app.camera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.precisioncam.app.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PreferencesStoreRobolectricTest {

    @Test
    fun `app name string resource matches Precision Cam`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Precision Cam", context.getString(R.string.app_name))
    }

    @Test
    fun `preferences store persists and restores all fields cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PreferencesStore(context)

        val defaults = store.load()
        assertEquals(GridOverlayMode.THIRDS, defaults.gridMode)
        assertEquals(AspectRatioOption.RATIO_4_3, defaults.aspectRatio)
        assertEquals(1080, defaults.preferredVideoHeight)

        val custom = UserPreferences(
            gridMode = GridOverlayMode.CROSSHAIR,
            spiritLevelEnabled = false,
            histogramEnabled = true,
            saveMirroredSelfies = true,
            hapticsEnabled = false,
            aspectRatio = AspectRatioOption.RATIO_16_9,
            preferredVideoHeight = 2160,
        )
        store.save(custom)

        assertEquals(custom, store.load())
    }
}
