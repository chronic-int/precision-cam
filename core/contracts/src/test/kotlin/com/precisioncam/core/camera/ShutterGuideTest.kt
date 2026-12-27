package com.precisioncam.core.camera

import com.precisioncam.core.device.ManualExposure
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

class ShutterGuideTest {
    private val side = SpeedMeter.SIDE
    /** A garden with somebody of the given size running through it. */
    private fun view(camera: Double, runner: Double?, seed: Int): IntArray { val random = Random(seed)
        // Grass, bricks and clothes never repeat exactly, unlike a formula.
        fun texture(x: Double, y: Double, k: Double): Double { val i = kotlin.math.floor(x / 3).toInt(); val j = kotlin.math.floor(y / 3).toInt(); val tx = x / 3 - i; val ty = y / 3 - j
            fun at(a: Int, b: Int) = Random(a * 7919 + b * 104729 + (k * 31).toInt()).nextDouble(-75.0, 75.0)
            return (at(i, j) * (1 - tx) + at(i + 1, j) * tx) * (1 - ty) + (at(i, j + 1) * (1 - tx) + at(i + 1, j + 1) * tx) * ty }
        return IntArray(side * side) { i -> val x = i % side; val y = i / side
            val body = runner != null && x - runner in 30.0..64.0 && y in 30..110
            (120 + (if (body) texture(x - runner, y.toDouble(), 2.0) else texture(x - camera, y.toDouble(), 0.0)) + random.nextDouble(-4.0, 4.0)).toInt().coerceIn(0, 255) } }
    @Test fun theSpeedOfARunnerIsSeenBeforeAStillGround() {
        val still = SpeedMeter.read(view(0.0, null, 1), view(0.0, null, 2), 0.05)!!; assertTrue("$still", still.fastest < ShutterGuide.FAST)
        val runner = SpeedMeter.read(view(0.0, 0.0, 1), view(0.0, 6.0, 2), 0.05)!!; assertTrue("$runner", runner.camera < 0.05 && abs(runner.subject - 6.0 / side / 0.05) < 0.25)
        val pan = SpeedMeter.read(view(0.0, null, 1), view(5.0, null, 2), 0.05)!!; assertEquals(5.0 / side / 0.05, pan.camera, 0.2)
        assertNull("An even wall says nothing", SpeedMeter.read(IntArray(side * side) { 100 }, IntArray(side * side) { 100 }, 0.05)); assertNull(SpeedMeter.read(view(0.0, null, 1), view(0.0, null, 1), 0.9))
        val lamp = SpeedMeter.read(view(0.0, null, 1), view(0.0, null, 1).map { (it * 0.93).toInt() }.toIntArray(), 0.05)!!; assertTrue("Flicker is not movement: $lamp", lamp.fastest < ShutterGuide.FAST)
    }
    private val range = ManualExposure(100, 3200, 60_000, 400_000_000); private val run = SceneSpeed(0.02, 0.8)
    @Test fun aRunnerIsFrozenAndTheLightStays() {
        val guide = ShutterGuide(); val shade = ShutterGuide.Exposure(50, 4_000_000); assertTrue(guide.next(run, shade, 110, ManualExposure(50, 3200, 60_000, 400_000_000), 1_000)); val frozen = guide.exposure!!
        assertTrue("$frozen", frozen.nanos <= 1_600_000 && frozen.light >= shade.light * 0.95)
        assertFalse(guide.next(run, frozen, 80, range, 1_100))
        var now = 1_100L; while (guide.exposure != null && now < 6_000) { now += 330; guide.next(SceneSpeed(0.0, 0.01), guide.exposure, 80, range, now) }
        assertNull("The phone gets its exposure back", guide.exposure); assertTrue(now < 3_500)
    }
    @Test fun daylightAndStillScenesAreThePhonesOwn() {
        assertFalse(ShutterGuide().next(run, ShutterGuide.Exposure(100, 1_000_000), 110, range, 1_000)); assertFalse(ShutterGuide().next(SceneSpeed(0.03, 0.05), ShutterGuide.Exposure(400, 30_000_000), 110, range, 1_000))
        val slow = ShutterGuide(); assertTrue(slow.next(SceneSpeed(0.1, 0.11), ShutterGuide.Exposure(400, 33_000_000), 110, range, 1_000)); assertEquals("Whole periods of a lamp", 10_000_000L, slow.exposure!!.nanos)
    }
    /** The coloured bands of a tenth phone test: 1/802 s under a lamp. */
    @Test fun underALampNoExposureIsShorterThanItsPulse() {
        val random = Random(5)
        for ((mains, pulse) in listOf(50 to 10_000_000.0, 60 to 8_333_333.0, null to 10_000_000.0)) repeat(400) {
            val guide = ShutterGuide(LampLight(mains)); val own = ShutterGuide.Exposure(random.nextInt(100, 3200), random.nextLong(12_600_000, 60_000_000)); val fast = SceneSpeed(0.1, random.nextDouble(0.1, 6.0))
            if (guide.next(fast, own, 110, range, 1_000)) { val e = guide.exposure!!; val pulses = e.nanos / pulse; assertTrue("$mains $own $e", pulses > 0.99 && abs(pulses - Math.round(pulses)) < 0.01); assertTrue("$own $e", e.light >= own.light * 0.38 && e.light <= own.light * 1.5) }
        }
        val lit = ShutterGuide(LampLight(50)); assertFalse("One pulse is already the shortest", lit.next(run, ShutterGuide.Exposure(800, 10_000_000), 110, range, 1_000))
        assertFalse(ShutterGuide(LampLight(50)).hurry(run, 10_000_000, 1_000, 8e9)); assertTrue(ShutterGuide(LampLight(50)).hurry(run, 30_000_000, 1_000, 8e9))
    }
    @Test fun aPhoneThatSeesLampsIsBelieved() {
        val lamps = LampLight(50); lamps.seen(0); assertEquals("Always none says nothing", 10_000_000L, lamps.shortest(8e9)); assertNull("The sky", lamps.shortest(0.05e9))
        lamps.seen(60); assertEquals(8_333_333L, lamps.shortest(0.05e9)); lamps.seen(0); assertNull("It would have said so", lamps.shortest(8e9)); lamps.seen(null); assertNull(lamps.shortest(8e9))
        assertEquals(50, LampLight.mains("MZ")); assertEquals(60, LampLight.mains("br")); assertNull(LampLight.mains("jp")); assertNull(LampLight.mains("")); assertNull(LampLight.mains(null))
    }
    /** While the app holds the exposure it has to follow the light itself, for example out of a door. */
    @Test fun theLightIsFollowedMeanwhile() {
        val guide = ShutterGuide(); var sun = 1.0; fun shown(e: ShutterGuide.Exposure) = (110 * (e.light * sun / 8e9).pow(1 / 2.2)).toInt().coerceIn(1, 255)
        var now = 1_000L; val start = ShutterGuide.Exposure(400, 20_000_000); guide.next(run, start, 110, range, now); sun = 6.0; var changes = 0
        repeat(30) { now += 330; if (guide.next(run, guide.exposure, shown(guide.exposure!!), range, now)) changes++ }
        assertTrue("${shown(guide.exposure!!)} after $changes changes", shown(guide.exposure!!) in 78..140 && changes < 12)
    }
    @Test fun whateverIsAskedLiesWithinTheRange() { val random = Random(7); repeat(3_000) { val narrow = ManualExposure(100, 100 + random.nextInt(6_000), 10_000L + random.nextInt(1_000_000), 20_000_000L + random.nextInt(500_000_000))
        val e = ShutterGuide.share(random.nextDouble(1e6, 1e12), random.nextLong(500_000, 20_000_000), narrow); assertTrue(e.iso in narrow.minIso..narrow.maxIso && e.nanos in narrow.minExposureNanos..narrow.maxExposureNanos) } }

    private fun seen(change: Double = 2.0, crisp: Double = 0.7) = SceneReading(null, 100, 100, 0.0, crisp, change, 0.9)
    @Test fun aLandscapeIsSharpAsAWholeUntilTheCameraTurns() {
        val far = DistantFocus(); var now = 0L; fun step(reading: SceneReading, distance: Float?, person: Boolean = false, hyper: Float? = 0.3f): Boolean { now += 330; return far.next(reading, FocusPhase.FOCUSED, distance, hyper, person, now) }
        repeat(10) { assertFalse("Close things keep the phone's focus", step(seen(), 1.5f)) }; repeat(10) { assertFalse("Nothing without the lens's own data", step(seen(), 0.1f, hyper = null)) }
        assertTrue((0 until 8).any { step(seen(), 0.1f) }); assertEquals(0.3f, far.diopters!!, 0f)
        repeat(30) { assertFalse("It stays there", step(seen(5.0), 0.3f)) }
        assertTrue("Turned to something else", step(seen(40.0), 0.3f)); assertNull(far.diopters)
        repeat(12) { step(seen(), 0.1f) }; assertNotNull(far.diopters); assertTrue("Somebody comes in", step(seen(), 0.3f, person = true)); assertNull(far.diopters)
    }
    @Test fun aPhoneThatKeepsItsExposureIsOnlyAskedToHurry() {
        val guide = ShutterGuide(); val fast = SceneSpeed(0.1, 0.8); val calm = SceneSpeed(0.02, 0.02)
        assertFalse(guide.hurry(calm, 33_000_000, 100)); assertTrue(guide.hurry(fast, 33_000_000, 400)); assertTrue(guide.hurrying); assertFalse(guide.hurry(calm, 16_000_000, 900)); assertFalse("A blurred look changes nothing", guide.hurry(null, null, 1_200))
        assertTrue(guide.hurry(calm, 16_000_000, 2_500)); assertFalse(guide.hurrying)
        assertFalse("Sunlight is short enough", guide.hurry(fast, 400_000, 3_000)); assertTrue("Without its own times it is asked all the same", guide.hurry(fast, null, 3_400))
    }
    @Test fun aViewFullOfThingsIsFocusedAsAWhole() {
        val scene = WideScene(); var now = 0L; fun step(spread: Double, person: Boolean = false, change: Double = 1.0): Boolean { now += 330; return scene.next(SceneReading(null, 110, 110, 0.0, 9.0, change, spread), person, now) }
        repeat(10) { assertFalse("One thing before a wall", step(0.3)) }; assertTrue((0 until 5).any { step(0.8) }); assertTrue(scene.wide)
        repeat(20) { assertFalse("No wavering near the limit", step(0.5)) }; assertTrue((0 until 5).any { step(0.8, person = true) }); assertFalse(scene.wide)
        repeat(10) { assertFalse("Not while the phone still turns", step(0.8, change = 60.0)) }
    }
    @Test fun darkCornersOfTheViewfinderAreOpenedSlowlyAndEvenly() {
        val n = 256; val pixels = IntArray(n * n) { if (it % n < n / 2) 0xff282828.toInt() else 0xfff0f0f0.toInt() }; val balance = ViewfinderBalance(); val gains = balance.next(pixels, n); val s = ViewfinderBalance.SIDE
        assertTrue("${gains[s * 8 + 2]}", gains[s * 8 + 2] in 1.3f..1 + ViewfinderBalance.MOST); assertTrue(gains[s * 8 + 13] in 0.88f..1f)
        for (x in 1 until s) assertTrue("No step", abs(gains[s * 8 + x] - gains[s * 8 + x - 1]) < 0.4f)
        val night = ViewfinderBalance().next(IntArray(n * n) { 0xff141414.toInt() }, n).max(); assertTrue("Night stays night: $night", night < 1.25f)
        val next = balance.next(IntArray(n * n) { 0xff808080.toInt() }, n); assertTrue("No jump", abs(next[s * 8 + 2] - gains[s * 8 + 2]) < 0.25f)
    }
}
