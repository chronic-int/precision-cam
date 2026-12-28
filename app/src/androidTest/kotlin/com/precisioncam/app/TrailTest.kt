package com.precisioncam.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.feedback.Trail
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** What the app remembers about its own failures: a place and a kind, and never what a message says. */
@RunWith(AndroidJUnit4::class)
class TrailTest {
    @Test fun aFailureLeavesItsPlaceAndKindButNotItsWords() {
        Trail.start(InstrumentationRegistry.getInstrumentation().targetContext); Trail.forget()
        try {
            repeat(3) { Trail.note("STORE", IllegalStateException("content://media/private/holiday|7", java.io.IOException("/sdcard/secret name.jpg"))) }
            Trail.note("CAMERA_LOST", detail = "BINDING 4")
            val report = Trail.report(); assertEquals("The same thing is counted, not repeated", 2, report.length())
            val first = report.getJSONObject(0); assertEquals("STORE", first.getString("place")); assertEquals("IOException", first.getString("error")); assertEquals(3, first.getInt("times")); assertTrue(first.getString("at"), first.getString("at").startsWith("TrailTest.kt:"))
            assertEquals("BINDING 4", report.getJSONObject(1).getString("detail"))
            assertFalse(report.toString().contains("secret")); assertFalse(report.toString().contains("holiday"))
            repeat(60) { Trail.note("PLACE_$it") }; assertEquals("Old entries make room", 40, Trail.report().length())
        } finally { Trail.forget() }
        assertEquals(0, Trail.report().length())
    }
}
