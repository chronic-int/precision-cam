package com.precisioncam.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.precisioncam.app.media.Leftovers
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LeftoversTest {
    @Test fun onlyForgottenWorkOfAnEarlierProcessIsRemoved() {
        val place = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "leftovers-test"); place.deleteRecursively(); assertTrue(place.mkdirs())
        try {
            val now = System.currentTimeMillis(); fun file(name: String, age: Long) = File(place, name).apply { writeText("x"); assertTrue(setLastModified(now - age)) }
            val old = file("still123.jpg", 60_000); val film = File(place, "film-abc").apply { mkdirs(); File(this, "part").writeText("x"); assertTrue(setLastModified(now - 60_000)) }
            val fresh = file("still456.jpg", 0); val foreign = file("notes.txt", 60_000)
            assertEquals(2, Leftovers.clear(place, now - 20_000))
            assertFalse(old.exists()); assertFalse(film.exists()); assertTrue(fresh.exists()); assertTrue(foreign.exists())
        } finally { place.deleteRecursively() }
    }
}
