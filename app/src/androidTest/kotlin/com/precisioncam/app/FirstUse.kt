package com.precisioncam.app

import android.content.Context
import androidx.core.content.edit
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.Description
import org.junit.runner.notification.RunListener

/** The app asks for the microphone at the first film. The tests are not a first use, and the system's dialog would cover what they look at. */
class FirstUse : RunListener() {
    override fun testRunStarted(description: Description?) = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("video", Context.MODE_PRIVATE).edit(commit = true) { putBoolean("audio_asked", true) }
}
