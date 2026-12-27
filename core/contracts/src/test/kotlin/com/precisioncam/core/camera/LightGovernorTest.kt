package com.precisioncam.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class LightGovernorTest {
    private val reach = LightGovernor.Reach(-12, 12, 1 / 6.0, LightGovernor.VIDEO)
    private fun seen(face: Int?, clipped: Double = 0.15, centre: Int = 100) = SceneReading(face, 110, centre, clipped, 0.6, 2.0)
    /** A phone whose picture follows the compensation in its own time. Levels are gamma coded, so a stop is not a doubling. */
    private class Phone { var shown = 0.0; fun level(base: Double, wanted: Double): Int { shown += (wanted - shown) * 0.7; return (base * 2.0.pow(shown / 2.2 * 1.6)).coerceIn(0.0, 255.0).toInt() } }
    @Test fun aSilhouetteBecomesVisibleAndTheHelpGoesAwayAgain() {
        val governor = LightGovernor(); val phone = Phone(); var now = 0L; var level = 0
        repeat(25) { now += 330; level = phone.level(38.0, governor.index * reach.step); governor.next(seen(level), reach, now) }
        assertTrue("$level at ${governor.index}", level in LightGovernor.DARK..LightGovernor.BRIGHT); assertTrue(governor.index > 0)
        repeat(25) { now += 330; level = phone.level(100.0, governor.index * reach.step); governor.next(seen(level), reach, now) }
        assertTrue("Left at ${governor.index}", governor.index * reach.step < 0.35); assertTrue(level < 125)
    }
    @Test fun theLightGlidesWhileAVideoIsRecorded() {
        for (step in listOf(1 / 6.0, 1 / 3.0, 0.5)) { val slow = LightGovernor.Reach(-(2 / step).toInt(), (2 / step).toInt(), step, LightGovernor.VIDEO, pace = LightGovernor.RECORDING_PACE)
            val governor = LightGovernor(); val phone = Phone(); var now = 0L; var level = 0; var last = 0
            fun live(base: Double, times: Int) = repeat(times) { now += 400; level = phone.level(base, governor.index * step); governor.next(seen(level), slow, now); assertTrue("$step", abs(governor.index - last) * step <= maxOf(step, 0.35)); last = governor.index }
            live(30.0, 30); assertTrue("$level", level in LightGovernor.DARK..LightGovernor.BRIGHT); live(110.0, 30); assertTrue("Left at ${governor.index}", governor.index * step < 0.6) }
    }
    @Test fun itSettlesInsteadOfSwinging() {
        for (step in listOf(1 / 6.0, 1 / 3.0, 0.5)) for (base in listOf(12.0, 25.0, 50.0, 80.0, 130.0, 230.0)) {
            val coarse = LightGovernor.Reach(-(2 / step).toInt(), (2 / step).toInt(), step, 2.0); val governor = LightGovernor(); val phone = Phone(); var now = 0L; val changes = mutableListOf<Int>()
            repeat(90) { i -> now += 330; val noise = (sin(i * 1.7) * 3).toInt(); if (governor.next(seen(phone.level(base, governor.index * step) + noise), coarse, now) && i > 45) changes += i }
            assertTrue("Step $step, face $base changes at $changes", changes.size <= 1)
        }
    }
    /** A window behind a person: every step that helps the face also burns more of the wall and the shirt. */
    private fun beforeAWindow(reach: LightGovernor.Reach, base: Double): Triple<Double, Int, Double> {
        val governor = LightGovernor(); val phone = Phone(); var now = 0L; var late = 0; var level = 0; var burnt = 0.0
        repeat(60) { i -> now += 330; level = phone.level(base, governor.index * reach.step); burnt = 0.10 + 0.16 * phone.shown.coerceAtLeast(0.0); if (governor.next(seen(level, burnt), reach, now) && i > 30) late++ }
        assertTrue("Still swinging: $late", late <= 1); return Triple(governor.index * reach.step, level, burnt)
    }
    @Test fun aFaceIsOpenedOnlyAsFarAsThePictureBearsIt() {
        val photo = LightGovernor.Reach(-12, 12, 1 / 6.0, LightGovernor.PHOTO, LightGovernor.PHOTO_TARGET)
        val (stops, _, burnt) = beforeAWindow(photo, 40.0); assertTrue("$stops stops, $burnt burnt", stops in 0.3..0.81 && burnt < 0.24)
        val (more, level, _) = beforeAWindow(reach, 40.0); assertTrue("A video cannot be opened as far afterwards: $more, face $level", more >= stops && level >= 50)
        val calm = LightGovernor(); var now = 0L; repeat(10) { now += 500; assertFalse("A face that is bright enough stays as it is", calm.next(seen(62, 0.24), photo, now)) }
    }
    @Test fun nothingLeavesTheAllowedRange() {
        val governor = LightGovernor(); val random = Random(4); var now = 0L; val narrow = LightGovernor.Reach(-2, 2, 0.5, 1.4)
        repeat(4_000) { now += 330; governor.next(SceneReading(if (random.nextBoolean()) random.nextInt(256) else null, random.nextInt(256), random.nextInt(256), random.nextDouble(), random.nextDouble(), 1.0), narrow, now); assertTrue(governor.index in -2..2) }
    }
    @Test fun anEmptySceneGetsItsOwnLightBack() {
        val governor = LightGovernor(); var now = 0L; repeat(5) { now += 500; governor.next(seen(20), reach, now) }; val helped = governor.index; assertTrue(helped > 3)
        now += 500; assertFalse("A person may only have turned away for a moment", governor.next(seen(null, 0.0), reach, now))
        repeat(20) { now += 500; governor.next(seen(null, 0.0), reach, now) }; assertEquals(0, governor.index)
        repeat(20) { now += 500; assertFalse("An ordinary scene is the phone's own", governor.next(seen(null, 0.05), reach, now)) }
    }
    @Test fun changesAreNeverFasterThanThePhoneCanShow() {
        val governor = LightGovernor(); assertTrue(governor.next(seen(20), reach, 10_000)); assertFalse(governor.next(seen(20), reach, 10_200)); assertTrue(governor.next(seen(20), reach, 10_400))
    }

    private fun view(crisp: Double, change: Double = 2.0) = SceneReading(null, 100, 100, 0.0, crisp, change)
    @Test fun aLensThatStaysWrongSearchesOnce() {
        val watch = FocusWatch(); var now = 0L; var searches = 0
        repeat(6) { now += 330; watch.next(view(0.3, 30.0), FocusPhase.SETTLED, true, now) }
        repeat(60) { now += 330; if (watch.next(view(0.3), FocusPhase.SETTLED, true, now)) searches++ }
        assertEquals("A view without detail must not make the lens hunt", 1, searches)
    }
    @Test fun aSharpOrMovingPictureIsLeftAlone() {
        val watch = FocusWatch(); var now = 0L
        repeat(60) { now += 330; assertFalse(watch.next(view(0.62), FocusPhase.SETTLED, true, now)) }
        repeat(60) { now += 330; assertFalse(watch.next(view(0.2, 25.0), FocusPhase.MISSED, true, now)) }
    }
    @Test fun aMissedFocusAndASuddenBlurAreNoticed() {
        val missed = FocusWatch(); var now = 0L; assertTrue((0 until 10).any { now += 330; missed.next(view(0.45), FocusPhase.MISSED, true, now) })
        val blurred = FocusWatch(); now = 0; repeat(10) { now += 330; blurred.next(view(0.66), FocusPhase.SETTLED, true, now) }
        assertTrue((0 until 10).any { now += 330; blurred.next(view(0.36), FocusPhase.SETTLED, true, now) })
    }

    @Test fun theMeterTellsBlurFromSharpness() {
        val side = 256; fun grey(v: Int) = (255 shl 24) or (v * 0x010101)
        val sharp = IntArray(side * side) { val x = it % side; val y = it / side; grey(if ((x / 16 + y / 16) % 2 == 0) 40 else 210) }
        fun soft(radius: Int) = IntArray(side * side) { val x = it % side; val y = it / side; var sum = 0; for (d in -radius..radius) sum += sharp[y * side + (x + d).coerceIn(0, side - 1)] and 255; grey(sum / (2 * radius + 1)) }
        val meter = SceneMeter(side); val a = meter.read(sharp, null); val b = meter.read(soft(5), null)
        assertTrue("${a.crisp} ${b.crisp}", a.crisp > 0.9 && b.crisp < FocusWatch.SOFT); assertEquals(1.0, SceneMeter(side).read(IntArray(side * side) { grey(90) }, null).crisp, 0.0)
        assertEquals(0.0, meter.read(soft(5), null).change, 0.01); assertTrue(meter.read(sharp, null).change > 5); assertTrue(abs(a.middle - 125) <= 86)
    }
}
